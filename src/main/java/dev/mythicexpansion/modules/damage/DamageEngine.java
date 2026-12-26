package dev.mythicexpansion.modules.damage;

import dev.mythicexpansion.core.config.PluginConfig;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

/**
 * Core elemental damage calculator and safe Bukkit/Paper damage applier.
 * Supports custom elements, resistances, immunities, absorption, critical hits,
 * timed/charge-based dynamic {@code mxOnDamaged} auras, damage source tracking,
 * and recursive event loop protection.
 */
public final class DamageEngine {

    /**
     * Dynamic temporary or charge-limited damage modifier aura applied by {@code mxOnDamaged}.
     */
    public static final class TimedDamageAura {
        private final String auraId;
        private final DamageModifierProfile profile;
        private final long expiresAtMillis; // <= 0 means no time limit
        private int remainingCharges;       // <= 0 means unlimited
        private final boolean cancelDamage;
        private final String onDamagedSkill;
        private final double maxBlockDamage; // <= 0 means block any incoming amount when cancelDamage=true
        private final boolean consumeChargeOnPassThrough;

        public TimedDamageAura(
                String auraId,
                DamageModifierProfile profile,
                long expiresAtMillis,
                int maxCharges,
                boolean cancelDamage,
                String onDamagedSkill
        ) {
            this(auraId, profile, expiresAtMillis, maxCharges, cancelDamage, onDamagedSkill, 0.0, true);
        }

        public TimedDamageAura(
                String auraId,
                DamageModifierProfile profile,
                long expiresAtMillis,
                int maxCharges,
                boolean cancelDamage,
                String onDamagedSkill,
                double maxBlockDamage,
                boolean consumeChargeOnPassThrough
        ) {
            this.auraId = (auraId == null || auraId.isBlank()) ? "default" : auraId.trim().toLowerCase(Locale.ROOT);
            this.profile = profile != null ? profile : DamageModifierProfile.neutral();
            this.expiresAtMillis = expiresAtMillis;
            this.remainingCharges = maxCharges;
            this.cancelDamage = cancelDamage;
            this.onDamagedSkill = onDamagedSkill == null ? "" : onDamagedSkill.trim();
            this.maxBlockDamage = Double.isFinite(maxBlockDamage) ? Math.max(0.0, maxBlockDamage) : 0.0;
            this.consumeChargeOnPassThrough = consumeChargeOnPassThrough;
        }

        public String auraId() { return auraId; }
        public DamageModifierProfile profile() { return profile; }
        public long expiresAtMillis() { return expiresAtMillis; }
        public int remainingCharges() { return remainingCharges; }
        public boolean cancelDamage() { return cancelDamage; }
        public String onDamagedSkill() { return onDamagedSkill; }
        public double maxBlockDamage() { return maxBlockDamage; }
        public boolean consumeChargeOnPassThrough() { return consumeChargeOnPassThrough; }

        public boolean shouldBlock(double incomingDamage) {
            if (!cancelDamage) return false;
            return maxBlockDamage <= 0.0 || incomingDamage <= maxBlockDamage + 1e-9;
        }

        public boolean isExpired(long nowMillis) {
            return expiresAtMillis > 0L && nowMillis >= expiresAtMillis;
        }

        synchronized boolean consumeCharge() {
            if (remainingCharges <= 0) {
                return false; // unlimited
            }
            remainingCharges--;
            return remainingCharges <= 0; // depleted
        }
    }

    public record AuraHitEffect(boolean cancelDamage, List<String> triggeredSkills) {}
    public record ShieldOutcome(boolean blocked, List<String> triggeredSkills, int chargesConsumed) {}

    private static final int MAX_AUDIT_ENTRIES_PER_VICTIM = 32;
    private static final int MAX_TOTAL_AUDIT_ENTRIES = 4096;

    private final DamageEventGuard guard = new DamageEventGuard();
    private final LongSupplier clockMillis;
    private final Object auditLock = new Object();
    private final Map<String, DamageModifierProfile> mobProfiles = new ConcurrentHashMap<>();
    private final Map<UUID, DamageModifierProfile> entityProfiles = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, TimedDamageAura>> entityAuras = new ConcurrentHashMap<>();
    private final Map<UUID, DamageCalculationResult> lastDamageByVictim = new ConcurrentHashMap<>();
    private final java.util.LinkedHashMap<String, DamageAuditEntry> auditByCastId = new java.util.LinkedHashMap<>();
    private final Map<UUID, java.util.Deque<DamageAuditEntry>> auditsByVictim = new java.util.HashMap<>();
    private volatile DamageModifierProfile defaultProfile = DamageModifierProfile.neutral();
    private volatile boolean preventRecursiveEvents = true;
    private volatile double defaultCritMultiplier = 1.5;

    public DamageEngine(PluginConfig config) {
        this(config, System::currentTimeMillis);
    }

    public DamageEngine(PluginConfig config, LongSupplier clockMillis) {
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
        reload(config);
    }

    public void reload(PluginConfig config) {
        this.preventRecursiveEvents = config.isPreventRecursiveDamageEvents();
        this.defaultCritMultiplier = config.getCriticalDefaultMultiplier();
        this.defaultProfile = new DamageModifierProfile(config.getDefaultResistances(), java.util.Set.of(), Map.of());
        this.mobProfiles.clear();
        config.getMobDamageProfiles().forEach((mobType, prof) ->
                this.mobProfiles.put(mobType, new DamageModifierProfile(
                        prof.resistances(), prof.immunities(), prof.absorption()
                ))
        );
    }

    public void setEntityProfile(UUID entityId, DamageModifierProfile profile) {
        if (entityId == null) return;
        if (profile == null) entityProfiles.remove(entityId);
        else entityProfiles.put(entityId, profile);
    }

    /**
     * Applies or replaces a named timed/charge-based damage modifier aura on an entity.
     */
    public void applyTimedAura(UUID entityId, TimedDamageAura aura) {
        if (entityId == null || aura == null) return;
        entityAuras.computeIfAbsent(entityId, k -> new ConcurrentHashMap<>()).put(aura.auraId(), aura);
    }

    public void removeAura(UUID entityId, String auraId) {
        if (entityId == null || auraId == null || auraId.isBlank()) return;
        Map<String, TimedDamageAura> map = entityAuras.get(entityId);
        if (map != null) {
            map.remove(auraId.trim().toLowerCase(Locale.ROOT));
            if (map.isEmpty()) {
                entityAuras.remove(entityId);
            }
        }
    }

    public void clearAuras(UUID entityId) {
        if (entityId != null) {
            entityAuras.remove(entityId);
        }
    }

    public List<TimedDamageAura> getActiveAuras(UUID entityId) {
        if (entityId == null) return List.of();
        Map<String, TimedDamageAura> map = entityAuras.get(entityId);
        if (map == null || map.isEmpty()) return List.of();
        long now = clockMillis.getAsLong();
        List<TimedDamageAura> active = new ArrayList<>();
        Iterator<Map.Entry<String, TimedDamageAura>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            TimedDamageAura aura = it.next().getValue();
            if (aura.isExpired(now)) {
                it.remove();
            } else {
                active.add(aura);
            }
        }
        if (map.isEmpty()) {
            entityAuras.remove(entityId);
        }
        return active;
    }

    public int totalActiveAuraCount() {
        long now = clockMillis.getAsLong();
        int count = 0;
        for (Map<String, TimedDamageAura> map : entityAuras.values()) {
            for (TimedDamageAura aura : map.values()) {
                if (!aura.isExpired(now)) count++;
            }
        }
        return count;
    }

    public void clearEntity(UUID entityId) {
        if (entityId != null) {
            entityProfiles.remove(entityId);
            entityAuras.remove(entityId);
            lastDamageByVictim.remove(entityId);
            synchronized (auditLock) {
                java.util.Deque<DamageAuditEntry> deque = auditsByVictim.remove(entityId);
                if (deque != null) {
                    for (DamageAuditEntry entry : deque) {
                        if (entry.castId() != null) {
                            auditByCastId.remove(entry.castId(), entry);
                        }
                    }
                }
            }
        }
    }

    public void clearAllRuntimeState() {
        entityProfiles.clear();
        entityAuras.clear();
        lastDamageByVictim.clear();
        synchronized (auditLock) {
            auditByCastId.clear();
            auditsByVictim.clear();
        }
    }

    public long currentTimeMillis() {
        return clockMillis.getAsLong();
    }

    public DamageModifierProfile resolveProfile(UUID victimId, String mythicMobType) {
        DamageModifierProfile base = defaultProfile;
        if (mythicMobType != null) {
            DamageModifierProfile mobProf = mobProfiles.get(mythicMobType);
            if (mobProf != null) {
                base = mobProf;
            }
        }
        if (victimId != null) {
            DamageModifierProfile entityProf = entityProfiles.get(victimId);
            if (entityProf != null) {
                base = DamageModifierProfile.merge(base, entityProf);
            }
            for (TimedDamageAura aura : getActiveAuras(victimId)) {
                base = DamageModifierProfile.merge(base, aura.profile());
            }
        }
        return base;
    }

    /**
     * Evaluates active auras on a victim when hit, consuming charges and returning
     * whether damage should be cancelled and any reactive {@code onDamagedSkill} callbacks.
     */
    public AuraHitEffect consumeHitAuras(UUID victimId) {
        ShieldOutcome out = evaluateAndConsumeShields(victimId, 0.0);
        return new AuraHitEffect(out.blocked(), out.triggeredSkills());
    }

    /**
     * Decoupled shield evaluation: tests each shield's {@code maxBlockDamage} threshold independently
     * from charge consumption ({@code consumeChargeOnPassThrough}).
     */
    public ShieldOutcome evaluateAndConsumeShields(UUID victimId, double incomingDamage) {
        if (victimId == null) {
            return new ShieldOutcome(false, List.of(), 0);
        }
        Map<String, TimedDamageAura> map = entityAuras.get(victimId);
        if (map == null || map.isEmpty()) {
            return new ShieldOutcome(false, List.of(), 0);
        }
        long now = clockMillis.getAsLong();
        boolean blocked = false;
        int chargesConsumed = 0;
        List<String> skills = new ArrayList<>();
        Iterator<Map.Entry<String, TimedDamageAura>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            TimedDamageAura aura = it.next().getValue();
            if (aura.isExpired(now)) {
                it.remove();
                continue;
            }
            boolean auraBlocked = aura.shouldBlock(incomingDamage);
            if (auraBlocked) {
                blocked = true;
            }
            if (!aura.onDamagedSkill().isBlank()) {
                skills.add(aura.onDamagedSkill());
            }
            if (auraBlocked || aura.consumeChargeOnPassThrough()) {
                int before = aura.remainingCharges();
                boolean depleted = aura.consumeCharge();
                if (before > 0) {
                    chargesConsumed++;
                }
                if (depleted) {
                    it.remove();
                }
            }
        }
        if (map.isEmpty()) {
            entityAuras.remove(victimId);
        }
        return new ShieldOutcome(blocked, List.copyOf(skills), chargesConsumed);
    }

    public void recordAudit(DamageAuditEntry entry) {
        if (entry == null) return;
        synchronized (auditLock) {
            if (entry.victimId() != null) {
                var deque = auditsByVictim.computeIfAbsent(entry.victimId(), k -> new java.util.ArrayDeque<>());
                deque.addFirst(entry);
                while (deque.size() > MAX_AUDIT_ENTRIES_PER_VICTIM) {
                    DamageAuditEntry evicted = deque.pollLast();
                    if (evicted != null && evicted.castId() != null) {
                        auditByCastId.remove(evicted.castId(), evicted);
                    }
                }
            }
            if (entry.castId() != null && !entry.castId().isBlank()) {
                DamageAuditEntry replaced = auditByCastId.remove(entry.castId());
                if (replaced != null && replaced.victimId() != null) {
                    var oldDeque = auditsByVictim.get(replaced.victimId());
                    if (oldDeque != null) {
                        oldDeque.remove(replaced);
                        if (oldDeque.isEmpty()) {
                            auditsByVictim.remove(replaced.victimId());
                        }
                    }
                }
                auditByCastId.put(entry.castId(), entry);
                while (auditByCastId.size() > MAX_TOTAL_AUDIT_ENTRIES) {
                    var it = auditByCastId.entrySet().iterator();
                    if (!it.hasNext()) break;
                    DamageAuditEntry eldest = it.next().getValue();
                    it.remove();
                    if (eldest != null && eldest.victimId() != null) {
                        var oldDeque = auditsByVictim.get(eldest.victimId());
                        if (oldDeque != null) {
                            oldDeque.remove(eldest);
                            if (oldDeque.isEmpty()) {
                                auditsByVictim.remove(eldest.victimId());
                            }
                        }
                    }
                }
            }
        }
    }

    public Optional<DamageAuditEntry> getAuditByCastId(String castId) {
        if (castId == null) return Optional.empty();
        synchronized (auditLock) {
            return Optional.ofNullable(auditByCastId.get(castId));
        }
    }

    public List<DamageAuditEntry> getRecentAudits(UUID victimId) {
        if (victimId == null) return List.of();
        synchronized (auditLock) {
            var deque = auditsByVictim.get(victimId);
            return deque == null ? List.of() : List.copyOf(deque);
        }
    }

    public DamageCalculationResult calculate(
            DamageCalculationRequest request,
            DamageModifierProfile profile,
            DoubleSupplier randomRoll
    ) {
        DamageElement element = request.element() != null ? request.element() : DamageElement.PHYSICAL;
        double base = Math.max(0.0, request.baseAmount()) * Math.max(0.0, request.multiplier());
        DamageModifierProfile effectiveProfile = profile != null ? profile : defaultProfile;

        if (effectiveProfile.isImmune(element)) {
            return new DamageCalculationResult(
                    base, 0.0, 0.0, false, true, element,
                    request.attackerId(), request.victimId(), request.sourceTag(),
                    Map.of(), request.tags()
            );
        }

        // Ordered modifier pipeline (Section 3.6):
        // 1. Flat ADD rules -> 2. MULTIPLY rules -> 3. Resistance -> 4. Crit -> 5. SET overrides -> 6. Absorption -> 7. MIN/MAX clamps
        double scaled = base;
        List<DamageModifierProfile.ModifierRule> rules = effectiveProfile.rules();
        for (DamageModifierProfile.ModifierRule rule : rules) {
            if (rule.operation() == DamageModifierProfile.ModifierOperation.ADD && rule.matches(element)) {
                scaled = Math.max(0.0, scaled + rule.value());
            }
        }
        for (DamageModifierProfile.ModifierRule rule : rules) {
            if (rule.operation() == DamageModifierProfile.ModifierOperation.MULTIPLY && rule.matches(element)) {
                scaled = Math.max(0.0, scaled * Math.max(0.0, rule.value()));
            }
        }

        double resMult = effectiveProfile.resistanceMultiplier(element);
        scaled *= resMult;

        double critChance = Math.max(0.0, Math.min(1.0, request.critChance()));
        boolean crit = critChance > 0.0 && randomRoll.getAsDouble() < critChance;
        if (crit) {
            double critMult = request.critMultiplier() > 0.0 ? request.critMultiplier() : defaultCritMultiplier;
            scaled *= critMult;
        }

        for (DamageModifierProfile.ModifierRule rule : rules) {
            if (rule.operation() == DamageModifierProfile.ModifierOperation.SET && rule.matches(element)) {
                scaled = Math.max(0.0, rule.value());
            }
        }

        double flatAbsorb = effectiveProfile.flatAbsorption(element);
        double absorbed = Math.min(scaled, flatAbsorb);
        double finalDamage = Math.max(0.0, scaled - absorbed);

        for (DamageModifierProfile.ModifierRule rule : rules) {
            if (!rule.matches(element)) continue;
            if (rule.operation() == DamageModifierProfile.ModifierOperation.MIN) {
                finalDamage = Math.max(finalDamage, Math.max(0.0, rule.value()));
            } else if (rule.operation() == DamageModifierProfile.ModifierOperation.MAX) {
                finalDamage = Math.min(finalDamage, Math.max(0.0, rule.value()));
            }
        }

        Map<DamageElement, Double> bonusBreakdown = new LinkedHashMap<>();
        if (!request.bonusDamage().isEmpty()) {
            for (Map.Entry<DamageElement, Double> entry : request.bonusDamage().entrySet()) {
                DamageElement bonusElem = entry.getKey();
                double bonusRaw = entry.getValue() == null ? 0.0 : entry.getValue();
                if (bonusElem == null || bonusRaw <= 0.0 || effectiveProfile.isImmune(bonusElem)) {
                    continue;
                }
                double bonusMod = Math.max(0.0, request.bonusDamageModifiers().getOrDefault(bonusElem, 1.0));
                double bonusRes = effectiveProfile.resistanceMultiplier(bonusElem);
                double bonusFinal = Math.max(0.0, bonusRaw * bonusMod * bonusRes);
                if (bonusFinal > 0.0) {
                    bonusBreakdown.merge(bonusElem, bonusFinal, Double::sum);
                    finalDamage += bonusFinal;
                }
            }
        }

        return new DamageCalculationResult(
                base, finalDamage, absorbed, crit, false, element,
                request.attackerId(), request.victimId(), request.sourceTag(),
                bonusBreakdown, request.tags()
        );
    }

    /**
     * Safely applies calculated damage to a Bukkit {@link LivingEntity} with recursive loop protection.
     */
    public DamageCalculationResult applyDamage(
            Entity attacker,
            LivingEntity victim,
            DamageCalculationRequest request,
            String victimMythicType
    ) {
        return applyDamage(attacker, victim, request, victimMythicType, null);
    }

    /**
     * Safely applies calculated damage to a Bukkit {@link LivingEntity} with recursive loop protection
     * and optional callback for reactive {@code mxOnDamaged} skills.
     */
    public DamageCalculationResult applyDamage(
            Entity attacker,
            LivingEntity victim,
            DamageCalculationRequest request,
            String victimMythicType,
            java.util.function.Consumer<List<String>> onAuraSkills
    ) {
        if (victim == null || !victim.isValid() || victim.isDead()) {
            return new DamageCalculationResult(
                    request.baseAmount(), 0.0, 0.0, false, false,
                    request.element(), request.attackerId(), request.victimId(), request.sourceTag()
            );
        }

        if (preventRecursiveEvents && guard.isGuarded(victim.getUniqueId())) {
            return new DamageCalculationResult(
                    request.baseAmount(), 0.0, 0.0, false, false,
                    request.element(), request.attackerId(), request.victimId(), request.sourceTag()
            );
        }

        DamageModifierProfile profile = resolveProfile(victim.getUniqueId(), victimMythicType);
        DamageCalculationResult result = calculate(request, profile, Math::random);
        ShieldOutcome shield = evaluateAndConsumeShields(victim.getUniqueId(), result.finalDamage());
        if (shield.blocked()) {
            DamageCalculationResult cancelled = new DamageCalculationResult(
                    request.baseAmount(), 0.0, result.absorbedAmount(), false, true,
                    request.element(), request.attackerId(), request.victimId(), request.sourceTag(),
                    Map.of(), request.tags()
            );
            lastDamageByVictim.put(victim.getUniqueId(), cancelled);
            recordAudit(new DamageAuditEntry(
                    request.castId(), clockMillis.getAsLong(), request.attackerId(), victim.getUniqueId(),
                    request.sourceTag(), request.element(), result.finalDamage(), true,
                    result.absorbedAmount(), 0.0, shield.chargesConsumed()
            ));
            if (onAuraSkills != null && !shield.triggeredSkills().isEmpty()) {
                guard.runGuarded(victim.getUniqueId(), () -> onAuraSkills.accept(shield.triggeredSkills()));
            }
            return cancelled;
        }

        lastDamageByVictim.put(victim.getUniqueId(), result);

        if (result.immune() || result.finalDamage() <= 0.0) {
            recordAudit(new DamageAuditEntry(
                    request.castId(), clockMillis.getAsLong(), request.attackerId(), victim.getUniqueId(),
                    request.sourceTag(), request.element(), result.finalDamage(), result.immune(),
                    result.absorbedAmount(), 0.0, shield.chargesConsumed()
            ));
            if (onAuraSkills != null && !shield.triggeredSkills().isEmpty()) {
                guard.runGuarded(victim.getUniqueId(), () -> onAuraSkills.accept(shield.triggeredSkills()));
            }
            return result;
        }

        double healthBefore = victim.getHealth();
        guard.runGuarded(victim.getUniqueId(), () -> {
            Vector savedVelocity = request.preventKnockback() ? victim.getVelocity().clone() : null;
            if (request.preventImmunity()) {
                victim.setNoDamageTicks(0);
            }
            if (request.ignoreArmor()) {
                double nextHealth = Math.max(0.0, victim.getHealth() - result.finalDamage());
                if (nextHealth <= 0.0) {
                    victim.damage(result.finalDamage() * 4.0 + 100.0, attacker);
                } else {
                    victim.setHealth(nextHealth);
                    victim.playHurtAnimation(0f);
                }
            } else {
                victim.damage(result.finalDamage(), attacker);
            }
            if (savedVelocity != null && victim.isValid()) {
                victim.setVelocity(savedVelocity);
            }
            if (onAuraSkills != null && !shield.triggeredSkills().isEmpty()) {
                onAuraSkills.accept(shield.triggeredSkills());
            }
        });
        double actualLost = Math.max(0.0, healthBefore - victim.getHealth());
        recordAudit(new DamageAuditEntry(
                request.castId(), clockMillis.getAsLong(), request.attackerId(), victim.getUniqueId(),
                request.sourceTag(), request.element(), result.finalDamage(), false,
                result.absorbedAmount(), actualLost, shield.chargesConsumed()
        ));

        return result;
    }

    public DamageEventGuard getGuard() {
        return guard;
    }

    public Optional<DamageCalculationResult> getLastDamage(UUID victimId) {
        return victimId == null ? Optional.empty() : Optional.ofNullable(lastDamageByVictim.get(victimId));
    }

    public boolean lastDamageHasTag(UUID victimId, String tag) {
        if (victimId == null || tag == null || tag.isBlank()) {
            return false;
        }
        DamageCalculationResult res = lastDamageByVictim.get(victimId);
        return res != null && res.tags().contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    public java.util.Set<String> getLastDamageTags(UUID victimId) {
        if (victimId == null) {
            return java.util.Set.of();
        }
        DamageCalculationResult res = lastDamageByVictim.get(victimId);
        return res != null ? res.tags() : java.util.Set.of();
    }

    public double getDefaultCritMultiplier() {
        return defaultCritMultiplier;
    }
}
