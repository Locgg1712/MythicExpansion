package dev.mythicexpansion.modules.aura;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attributable;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Terminable Aura / Channel / Buff engine reproducing MythicMobs Premium {@code TerminableMechanic}
 * semantics ({@code duration}, {@code interval}, {@code maxStacks}, {@code charges},
 * {@code onStartSkill}, {@code onTickSkill}, {@code onEndSkill}, {@code terminateConditions},
 * {@code onTerminateSkill}, {@code cancelOnDeath}, {@code cancelOnDamage}, {@code cancelOnMove}).
 */
public final class AuraEngine {

    public record AuraConfig(
            String name,
            int durationTicks,
            int intervalTicks,
            int maxStacks,
            int charges,
            String onStartSkill,
            String onTickSkill,
            String onEndSkill,
            String terminateConditionsRaw,
            String onTerminateSkill,
            boolean cancelOnDeath,
            boolean cancelOnDamage,
            boolean cancelOnMove,
            String onAttackSkill,
            String onShootSkill,
            String onDeathSkill,
            boolean reboundProjectiles,
            boolean deep,
            java.util.Set<String> components,
            Map<String, Double> statModifiers,
            String parentAura,
            String onBlockBreakSkill,
            String onBlockPlaceSkill,
            String onInteractSkill,
            String onLeftClickSkill,
            String onChatSkill,
            String onPlayerInputSkill,
            String onDamagedSkill,
            double absorbAmount,
            boolean triggerOnAbsorbed
    ) {
        public AuraConfig {
            name = (name == null || name.isBlank()) ? "mx_aura" : name.trim().toLowerCase(Locale.ROOT);
            durationTicks = Math.max(1, durationTicks);
            intervalTicks = Math.max(1, intervalTicks);
            maxStacks = Math.max(1, maxStacks);
            charges = Math.max(0, charges);
            onStartSkill = onStartSkill == null ? "" : onStartSkill.trim();
            onTickSkill = onTickSkill == null ? "" : onTickSkill.trim();
            onEndSkill = onEndSkill == null ? "" : onEndSkill.trim();
            terminateConditionsRaw = terminateConditionsRaw == null ? "" : terminateConditionsRaw.trim();
            onTerminateSkill = onTerminateSkill == null ? "" : onTerminateSkill.trim();
            onAttackSkill = onAttackSkill == null ? "" : onAttackSkill.trim();
            onShootSkill = onShootSkill == null ? "" : onShootSkill.trim();
            onDeathSkill = onDeathSkill == null ? "" : onDeathSkill.trim();
            components = components == null ? java.util.Set.of() : java.util.Set.copyOf(components);
            statModifiers = statModifiers == null ? Map.of() : Map.copyOf(statModifiers);
            parentAura = parentAura == null ? "" : parentAura.trim().toLowerCase(Locale.ROOT);
            onBlockBreakSkill = onBlockBreakSkill == null ? "" : onBlockBreakSkill.trim();
            onBlockPlaceSkill = onBlockPlaceSkill == null ? "" : onBlockPlaceSkill.trim();
            onInteractSkill = onInteractSkill == null ? "" : onInteractSkill.trim();
            onLeftClickSkill = onLeftClickSkill == null ? "" : onLeftClickSkill.trim();
            onChatSkill = onChatSkill == null ? "" : onChatSkill.trim();
            onPlayerInputSkill = onPlayerInputSkill == null ? "" : onPlayerInputSkill.trim();
            onDamagedSkill = onDamagedSkill == null ? "" : onDamagedSkill.trim();
            absorbAmount = Double.isFinite(absorbAmount) ? Math.max(0.0, absorbAmount) : 0.0;
        }

        public AuraConfig(
                String name, int durationTicks, int intervalTicks, int maxStacks, int charges,
                String onStartSkill, String onTickSkill, String onEndSkill,
                String terminateConditionsRaw, String onTerminateSkill,
                boolean cancelOnDeath, boolean cancelOnDamage, boolean cancelOnMove,
                String onAttackSkill, String onShootSkill, String onDeathSkill, boolean reboundProjectiles,
                boolean deep, java.util.Set<String> components, Map<String, Double> statModifiers,
                String parentAura, String onBlockBreakSkill, String onBlockPlaceSkill,
                String onInteractSkill, String onLeftClickSkill, String onChatSkill, String onPlayerInputSkill,
                String onDamagedSkill, double absorbAmount
        ) {
            this(name, durationTicks, intervalTicks, maxStacks, charges,
                    onStartSkill, onTickSkill, onEndSkill, terminateConditionsRaw, onTerminateSkill,
                    cancelOnDeath, cancelOnDamage, cancelOnMove,
                    onAttackSkill, onShootSkill, onDeathSkill, reboundProjectiles,
                    deep, components, statModifiers, parentAura,
                    onBlockBreakSkill, onBlockPlaceSkill, onInteractSkill, onLeftClickSkill,
                    onChatSkill, onPlayerInputSkill, onDamagedSkill, absorbAmount, true);
        }

        public AuraConfig(
                String name, int durationTicks, int intervalTicks, int maxStacks, int charges,
                String onStartSkill, String onTickSkill, String onEndSkill,
                String terminateConditionsRaw, String onTerminateSkill,
                boolean cancelOnDeath, boolean cancelOnDamage, boolean cancelOnMove,
                String onAttackSkill, String onShootSkill, String onDeathSkill, boolean reboundProjectiles,
                boolean deep, java.util.Set<String> components, Map<String, Double> statModifiers,
                String parentAura, String onBlockBreakSkill, String onBlockPlaceSkill,
                String onInteractSkill, String onLeftClickSkill, String onChatSkill, String onPlayerInputSkill
        ) {
            this(name, durationTicks, intervalTicks, maxStacks, charges,
                    onStartSkill, onTickSkill, onEndSkill, terminateConditionsRaw, onTerminateSkill,
                    cancelOnDeath, cancelOnDamage, cancelOnMove,
                    onAttackSkill, onShootSkill, onDeathSkill, reboundProjectiles,
                    deep, components, statModifiers, parentAura,
                    onBlockBreakSkill, onBlockPlaceSkill, onInteractSkill, onLeftClickSkill,
                    onChatSkill, onPlayerInputSkill, "", 0.0, true);
        }

        public AuraConfig(
                String name,
                int durationTicks,
                int intervalTicks,
                int maxStacks,
                int charges,
                String onStartSkill,
                String onTickSkill,
                String onEndSkill,
                String terminateConditionsRaw,
                String onTerminateSkill,
                boolean cancelOnDeath,
                boolean cancelOnDamage,
                boolean cancelOnMove,
                String onAttackSkill,
                String onShootSkill,
                String onDeathSkill,
                boolean reboundProjectiles
        ) {
            this(name, durationTicks, intervalTicks, maxStacks, charges,
                    onStartSkill, onTickSkill, onEndSkill, terminateConditionsRaw, onTerminateSkill,
                    cancelOnDeath, cancelOnDamage, cancelOnMove,
                    onAttackSkill, onShootSkill, onDeathSkill, reboundProjectiles,
                    false, java.util.Set.of(), Map.of(), "", "", "", "", "", "", "");
        }

        public AuraConfig(
                String name,
                int durationTicks,
                int intervalTicks,
                int maxStacks,
                int charges,
                String onStartSkill,
                String onTickSkill,
                String onEndSkill,
                String terminateConditionsRaw,
                String onTerminateSkill,
                boolean cancelOnDeath,
                boolean cancelOnDamage,
                boolean cancelOnMove
        ) {
            this(name, durationTicks, intervalTicks, maxStacks, charges,
                    onStartSkill, onTickSkill, onEndSkill, terminateConditionsRaw, onTerminateSkill,
                    cancelOnDeath, cancelOnDamage, cancelOnMove,
                    "", "", "", false);
        }
    }

    public enum TickOutcome {
        CONTINUE,
        EXPIRED,
        TERMINATED,
        CHARGES_DEPLETED
    }

    public static final class ActiveAura {
        public final UUID targetId;
        public final AuraConfig config;
        public final SkillMetadata originMeta;
        public final ConditionExpressionParser.ConditionNode terminateNode;
        public long expiresAtMillis;
        public int remainingCharges;
        public int stacks;
        public int elapsedTicks;
        public Location startLocation;
        public Boolean previousGlow;
        public Boolean previousAllowFlight;
        public Boolean previousInvisible;
        public double remainingAbsorb;
        public final List<AttributeModifierRecord> appliedModifiers = new ArrayList<>();
        public World ticketWorld;
        public int ticketChunkX;
        public int ticketChunkZ;
        public boolean hasChunkTicket;

        ActiveAura(UUID targetId, AuraConfig config, SkillMetadata originMeta,
                   ConditionExpressionParser.ConditionNode terminateNode, long nowMillis, Location startLocation) {
            this.targetId = targetId;
            this.config = config;
            this.originMeta = originMeta;
            this.terminateNode = terminateNode;
            this.expiresAtMillis = nowMillis + config.durationTicks() * 50L;
            this.remainingCharges = config.charges();
            this.remainingAbsorb = config.absorbAmount();
            this.stacks = 1;
            this.elapsedTicks = 0;
            this.startLocation = startLocation != null ? startLocation.clone() : null;
        }
    }

    public record AttributeModifierRecord(Attribute attribute, NamespacedKey key) {}

    public record DamageOutcome(
            double originalDamage,
            double remainingDamage,
            double absorbedDamage,
            boolean fullyAbsorbed,
            boolean cancelled,
            List<String> triggeredSkills
    ) {}

    private final Plugin plugin;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private final LongSupplier clockMillis;
    private final Map<UUID, Map<String, ActiveAura>> activeByEntity = new ConcurrentHashMap<>();
    private final Set<UUID> stunnedEntities = ConcurrentHashMap.newKeySet();
    private final Set<UUID> invulnerableEntities = ConcurrentHashMap.newKeySet();
    private final Set<UUID> silencedEntities = ConcurrentHashMap.newKeySet();
    private final Set<UUID> damagedHookInProgress = ConcurrentHashMap.newKeySet();
    private SchedulerAdapter schedulerAdapter;
    private SchedulerAdapter.CancellableTask tickTask;
    private dev.mythicexpansion.core.perf.EngineProfiler profiler;

    public AuraEngine(
            Plugin plugin,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService
    ) {
        this(plugin, conditionEvaluator, skillService, System::currentTimeMillis);
    }

    public AuraEngine(
            Plugin plugin,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService,
            LongSupplier clockMillis
    ) {
        this.plugin = plugin;
        this.conditionEvaluator = conditionEvaluator;
        this.skillService = skillService;
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
        this.schedulerAdapter = new SchedulerAdapter();
    }

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) {
            this.schedulerAdapter = schedulerAdapter;
        }
    }

    public void setProfiler(dev.mythicexpansion.core.perf.EngineProfiler profiler) {
        this.profiler = profiler;
    }

    public boolean isStunned(UUID entityId) {
        return entityId != null && stunnedEntities.contains(entityId);
    }

    public boolean isInvulnerable(UUID entityId) {
        return entityId != null && invulnerableEntities.contains(entityId);
    }

    public boolean isSilenced(UUID entityId) {
        return entityId != null && silencedEntities.contains(entityId);
    }

    /**
     * Pure testable helper computing a flee velocity pointing away from a threat location.
     */
    public static Vector computeFearVelocity(Location entityLoc, Location threatLoc, double speed) {
        if (entityLoc == null || threatLoc == null) {
            return new Vector(0, 0, 0);
        }
        double dx = entityLoc.getX() - threatLoc.getX();
        double dz = entityLoc.getZ() - threatLoc.getZ();
        double len = Math.hypot(dx, dz);
        double effectiveSpeed = Double.isFinite(speed) && speed > 0 ? speed : 0.35;
        if (len < 1e-4) {
            return new Vector(effectiveSpeed, 0.08, 0);
        }
        return new Vector((dx / len) * effectiveSpeed, 0.08, (dz / len) * effectiveSpeed);
    }

    /**
     * Pure testable tick evaluation helper.
     */
    public static TickOutcome evaluateTick(ActiveAura aura, long nowMillis, boolean terminateMatched) {
        if (aura == null) {
            return TickOutcome.TERMINATED;
        }
        if (terminateMatched) {
            return TickOutcome.TERMINATED;
        }
        if (aura.config.charges() > 0 && aura.remainingCharges <= 0) {
            return TickOutcome.CHARGES_DEPLETED;
        }
        if (nowMillis >= aura.expiresAtMillis) {
            return TickOutcome.EXPIRED;
        }
        return TickOutcome.CONTINUE;
    }

    /**
     * Applies or stacks an aura on the given entity UUID. Returns the active aura instance.
     */
    public ActiveAura applyAura(UUID targetId, AuraConfig config, SkillMetadata originMeta, Location startLocation) {
        if (targetId == null || config == null) {
            return null;
        }
        long now = clockMillis.getAsLong();
        String key = config.name();
        Map<String, ActiveAura> map = activeByEntity.computeIfAbsent(targetId, k -> new ConcurrentHashMap<>());
        ActiveAura existing = map.get(key);
        if (existing != null) {
            existing.stacks = Math.min(config.maxStacks(), existing.stacks + 1);
            existing.expiresAtMillis = now + config.durationTicks() * 50L;
            if (config.charges() > 0) {
                existing.remainingCharges = config.charges();
            }
            ensureTaskRunning();
            return existing;
        }
        ConditionExpressionParser.ConditionNode node = config.terminateConditionsRaw().isBlank()
                ? null
                : ConditionExpressionParser.parse(config.terminateConditionsRaw());
        SkillMetadata clonedMeta = originMeta != null
                ? dev.mythicexpansion.modules.skill.MetaSkillParameterService.cloneWithIsolatedMetadata(originMeta)
                : null;
        ActiveAura created = new ActiveAura(targetId, config, clonedMeta, node, now, startLocation);
        map.put(key, created);
        applyComponents(created);
        fireSkill(created, config.onStartSkill());
        ensureTaskRunning();
        return created;
    }

    public boolean hasAura(UUID entityId, String auraName) {
        return getActiveAura(entityId, auraName) != null;
    }

    public int getStacks(UUID entityId, String auraName) {
        ActiveAura aura = getActiveAura(entityId, auraName);
        return aura == null ? 0 : aura.stacks;
    }

    public double getRemainingSeconds(UUID entityId, String auraName) {
        ActiveAura aura = getActiveAura(entityId, auraName);
        if (aura == null) {
            return 0.0;
        }
        return Math.max(0.0, (aura.expiresAtMillis - clockMillis.getAsLong()) / 1000.0);
    }

    /**
     * Consumes one charge from a charge-based aura. Automatically removes it when depleted.
     */
    public boolean consumeCharge(UUID entityId, String auraName) {
        ActiveAura aura = getActiveAura(entityId, auraName);
        if (aura == null || aura.config.charges() <= 0) {
            return false;
        }
        aura.remainingCharges = Math.max(0, aura.remainingCharges - 1);
        if (aura.remainingCharges <= 0) {
            removeAura(entityId, auraName, false);
        }
        return true;
    }

    /**
     * Removes an aura immediately, invoking {@code onTerminateSkill} if terminated or {@code onEndSkill} otherwise.
     * When the aura has {@code deep=true}, recursively terminates all active child auras whose {@code parentAura}
     * matches this aura's name.
     */
    public boolean removeAura(UUID entityId, String auraName, boolean terminated) {
        return removeAuraInternal(entityId, auraName, terminated, new HashSet<>());
    }

    private boolean removeAuraInternal(UUID entityId, String auraName, boolean terminated, Set<String> visited) {
        if (entityId == null || auraName == null || auraName.isBlank()) {
            return false;
        }
        String normalized = auraName.trim().toLowerCase(Locale.ROOT);
        String visitKey = entityId + ":" + normalized;
        if (!visited.add(visitKey)) {
            return false;
        }
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null) {
            return false;
        }
        ActiveAura removed = map.remove(normalized);
        if (removed == null) {
            return false;
        }
        if (map.isEmpty()) {
            activeByEntity.remove(entityId);
        }
        revertComponents(removed);
        fireSkill(removed, terminated && !removed.config.onTerminateSkill().isBlank()
                ? removed.config.onTerminateSkill()
                : removed.config.onEndSkill());
        if (removed.config.deep()) {
            List<Map.Entry<UUID, String>> children = new ArrayList<>();
            for (Map.Entry<UUID, Map<String, ActiveAura>> outer : activeByEntity.entrySet()) {
                for (ActiveAura candidate : outer.getValue().values()) {
                    if (normalized.equals(candidate.config.parentAura())) {
                        children.add(Map.entry(outer.getKey(), candidate.config.name()));
                    }
                }
            }
            for (Map.Entry<UUID, String> child : children) {
                removeAuraInternal(child.getKey(), child.getValue(), true, visited);
            }
        }
        return true;
    }

    /**
     * Handles entity damage cancellation for auras configured with {@code cancelOnDamage=true}.
     */
    public void onEntityDamaged(UUID entityId) {
        if (entityId == null) return;
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null) return;
        List<String> toTerminate = new ArrayList<>();
        for (ActiveAura aura : map.values()) {
            if (aura.config.cancelOnDamage()) {
                toTerminate.add(aura.config.name());
            }
        }
        for (String name : toTerminate) {
            removeAura(entityId, name, true);
        }
    }

    /**
     * Handles entity movement cancellation for auras configured with {@code cancelOnMove=true}.
     */
    public void onEntityMoved(UUID entityId, Location currentLoc) {
        if (entityId == null || currentLoc == null) return;
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null) return;
        List<String> toTerminate = new ArrayList<>();
        for (ActiveAura aura : map.values()) {
            if (aura.config.cancelOnMove() && aura.startLocation != null
                    && aura.startLocation.getWorld() != null
                    && aura.startLocation.getWorld().equals(currentLoc.getWorld())
                    && aura.startLocation.distanceSquared(currentLoc) > 0.04) {
                toTerminate.add(aura.config.name());
            }
        }
        for (String name : toTerminate) {
            removeAura(entityId, name, true);
        }
    }

    /**
     * Triggers {@code onAttackSkill} for active auras on an attacker. Returns the list of triggered skill names.
     */
    public List<String> onEntityAttack(UUID attackerId, Entity victim) {
        if (attackerId == null) return List.of();
        Map<String, ActiveAura> map = activeByEntity.get(attackerId);
        if (map == null || map.isEmpty()) return List.of();
        long now = clockMillis.getAsLong();
        List<String> triggered = new ArrayList<>();
        for (ActiveAura aura : new ArrayList<>(map.values())) {
            if (now >= aura.expiresAtMillis) continue;
            if (!aura.config.onAttackSkill().isBlank()) {
                triggered.add(aura.config.onAttackSkill());
                Entity target = victim != null ? victim : safeGetEntity(attackerId);
                if (target != null) {
                    fireSkill(aura, aura.config.onAttackSkill(), target);
                }
            }
        }
        return triggered;
    }

    /**
     * Triggers {@code onShootSkill} for active auras on a projectile shooter. Returns the list of triggered skill names.
     */
    public List<String> onEntityShoot(UUID shooterId, Entity projectile) {
        if (shooterId == null) return List.of();
        Map<String, ActiveAura> map = activeByEntity.get(shooterId);
        if (map == null || map.isEmpty()) return List.of();
        long now = clockMillis.getAsLong();
        List<String> triggered = new ArrayList<>();
        for (ActiveAura aura : new ArrayList<>(map.values())) {
            if (now >= aura.expiresAtMillis) continue;
            if (!aura.config.onShootSkill().isBlank()) {
                triggered.add(aura.config.onShootSkill());
                Entity shooter = safeGetEntity(shooterId);
                if (shooter != null) {
                    fireSkill(aura, aura.config.onShootSkill(), shooter);
                }
            }
        }
        return triggered;
    }

    /**
     * Triggers {@code onDeathSkill} for active auras on a dying entity before {@link #clearEntity(UUID)}.
     */
    public List<String> onEntityDeath(UUID entityId) {
        if (entityId == null) return List.of();
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null || map.isEmpty()) return List.of();
        long now = clockMillis.getAsLong();
        List<String> triggered = new ArrayList<>();
        for (ActiveAura aura : new ArrayList<>(map.values())) {
            if (now >= aura.expiresAtMillis) continue;
            if (!aura.config.onDeathSkill().isBlank()) {
                triggered.add(aura.config.onDeathSkill());
                fireSkill(aura, aura.config.onDeathSkill());
            }
        }
        return triggered;
    }

    /**
     * Pure testable helper reversing an incoming projectile velocity for {@code ProjectileReboundAuraComponent}.
     */
    public static org.bukkit.util.Vector computeReboundVelocity(org.bukkit.util.Vector incoming) {
        if (incoming == null) {
            return new org.bukkit.util.Vector(0, 0, 0);
        }
        return incoming.clone().multiply(-1.0);
    }

    /**
     * Reflects an incoming Bukkit projectile back along its inverse vector if the victim has an active
     * rebound aura. Consumes one charge when the aura is charge-limited.
     */
    public boolean tryReboundProjectile(UUID victimId, org.bukkit.entity.Projectile projectile) {
        if (victimId == null || projectile == null) return false;
        Map<String, ActiveAura> map = activeByEntity.get(victimId);
        if (map == null || map.isEmpty()) return false;
        long now = clockMillis.getAsLong();
        for (ActiveAura aura : new ArrayList<>(map.values())) {
            if (now >= aura.expiresAtMillis || !aura.config.reboundProjectiles()) continue;
            projectile.setVelocity(computeReboundVelocity(projectile.getVelocity()));
            if (aura.config.charges() > 0) {
                consumeCharge(victimId, aura.config.name());
            }
            return true;
        }
        return false;
    }

    public boolean hasReboundAura(UUID entityId) {
        if (entityId == null) return false;
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null || map.isEmpty()) return false;
        long now = clockMillis.getAsLong();
        for (ActiveAura aura : map.values()) {
            if (now < aura.expiresAtMillis && aura.config.reboundProjectiles()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Triggers {@code onBlockBreakSkill} for active auras on a player breaking a block.
     */
    public List<String> onBlockBreak(UUID playerId) {
        return dispatchAuraHook(playerId, cfg -> cfg.onBlockBreakSkill(), Map.of());
    }

    /**
     * Triggers {@code onBlockPlaceSkill} for active auras on a player placing a block.
     */
    public List<String> onBlockPlace(UUID playerId) {
        return dispatchAuraHook(playerId, cfg -> cfg.onBlockPlaceSkill(), Map.of());
    }

    /**
     * Triggers {@code onInteractSkill} for active auras on a player interacting.
     */
    public List<String> onInteract(UUID playerId) {
        return dispatchAuraHook(playerId, cfg -> cfg.onInteractSkill(), Map.of());
    }

    /**
     * Triggers {@code onLeftClickSkill} for active auras on a player left-clicking.
     */
    public List<String> onLeftClick(UUID playerId) {
        return dispatchAuraHook(playerId, cfg -> cfg.onLeftClickSkill(), Map.of());
    }

    /**
     * Triggers {@code onChatSkill} for active auras on a player sending a chat message.
     */
    public List<String> onChat(UUID playerId, String message) {
        return dispatchAuraHook(playerId, cfg -> cfg.onChatSkill(),
                Map.of("chat_message", message == null ? "" : message));
    }

    /**
     * Triggers {@code onPlayerInputSkill} for active auras on Paper {@code PlayerInputEvent}.
     */
    public List<String> onPlayerInput(UUID playerId, String inputSummary) {
        return dispatchAuraHook(playerId, cfg -> cfg.onPlayerInputSkill(),
                Map.of("input", inputSummary == null ? "" : inputSummary));
    }

    private List<String> dispatchAuraHook(
            UUID entityId,
            java.util.function.Function<AuraConfig, String> skillExtractor,
            Map<String, String> extraParams
    ) {
        if (entityId == null) return List.of();
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null || map.isEmpty()) return List.of();
        long now = clockMillis.getAsLong();
        List<String> triggered = new ArrayList<>();
        Entity entity = safeGetEntity(entityId);
        for (ActiveAura aura : new ArrayList<>(map.values())) {
            if (now >= aura.expiresAtMillis) continue;
            String skill = skillExtractor.apply(aura.config);
            if (skill != null && !skill.isBlank()) {
                triggered.add(skill);
                if (entity != null) {
                    fireSkill(aura, skill, entity, extraParams);
                }
            }
        }
        return triggered;
    }

    /**
     * Deducts incoming damage from active {@code DAMAGE_ABSORB} shield auras. Returns remaining damage.
     */
    public double tryAbsorbDamage(UUID entityId, double incomingDamage) {
        if (entityId == null || !Double.isFinite(incomingDamage) || incomingDamage <= 0.0) {
            return Math.max(0.0, incomingDamage);
        }
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null || map.isEmpty()) {
            return incomingDamage;
        }
        long now = clockMillis.getAsLong();
        double remaining = incomingDamage;
        List<String> depleted = new ArrayList<>();
        for (ActiveAura aura : new ArrayList<>(map.values())) {
            if (remaining <= 0.0) break;
            if (now >= aura.expiresAtMillis) continue;
            if (aura.remainingAbsorb <= 0.0) continue;
            double absorbed = Math.min(aura.remainingAbsorb, remaining);
            aura.remainingAbsorb -= absorbed;
            remaining -= absorbed;
            if (aura.remainingAbsorb <= 1e-6 && aura.config.components().contains("DAMAGE_ABSORB")) {
                depleted.add(aura.config.name());
            }
        }
        for (String name : depleted) {
            removeAura(entityId, name, false);
        }
        return Math.max(0.0, remaining);
    }

    /**
     * Triggers {@code onDamagedSkill} for active auras on a damaged entity.
     */
    public List<String> onEntityDamagedSkill(UUID victimId, double damage) {
        return onEntityDamagedSkill(victimId, damage, damage, 0.0);
    }

    /**
     * Re-entrancy-guarded {@code onDamagedSkill} dispatch carrying original, remaining, and absorbed damage.
     */
    public List<String> onEntityDamagedSkill(
            UUID victimId,
            double remainingDamage,
            double originalDamage,
            double absorbedDamage
    ) {
        if (victimId == null) {
            return List.of();
        }
        Map<String, ActiveAura> map = activeByEntity.get(victimId);
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        return dispatchDamagedSnapshot(
                victimId,
                new ArrayList<>(map.values()),
                remainingDamage,
                originalDamage,
                absorbedDamage
        );
    }

    /**
     * Handles an incoming damage event end-to-end:
     * invulnerability check, pre-depletion hook snapshot, shield absorption,
     * re-entrancy-guarded {@code onDamagedSkill} dispatch respecting {@code triggerOnAbsorbed},
     * and {@code cancelOnDamage} only when HP damage penetrates shields.
     */
    public DamageOutcome handleIncomingDamage(UUID victimId, double incomingDamage) {
        double safeIncoming = Double.isFinite(incomingDamage) ? Math.max(0.0, incomingDamage) : 0.0;
        if (victimId == null) {
            return new DamageOutcome(safeIncoming, safeIncoming, 0.0, false, false, List.of());
        }
        if (isInvulnerable(victimId)) {
            return new DamageOutcome(safeIncoming, 0.0, safeIncoming, false, true, List.of());
        }
        if (safeIncoming <= 1e-6) {
            List<String> skills = onEntityDamagedSkill(victimId, 0.0, 0.0, 0.0);
            return new DamageOutcome(0.0, 0.0, 0.0, false, false, skills);
        }

        Map<String, ActiveAura> map = activeByEntity.get(victimId);
        List<ActiveAura> snapshot = (map == null || map.isEmpty()) ? List.of() : new ArrayList<>(map.values());

        double remaining = tryAbsorbDamage(victimId, safeIncoming);
        double absorbed = Math.max(0.0, safeIncoming - remaining);
        boolean fullyAbsorbed = remaining <= 1e-6 && absorbed > 1e-6;

        List<String> triggered = snapshot.isEmpty()
                ? List.of()
                : dispatchDamagedSnapshot(victimId, snapshot, remaining, safeIncoming, absorbed);

        if (remaining > 1e-6) {
            onEntityDamaged(victimId);
        }
        return new DamageOutcome(safeIncoming, remaining, absorbed, fullyAbsorbed, fullyAbsorbed, triggered);
    }

    private List<String> dispatchDamagedSnapshot(
            UUID victimId,
            List<ActiveAura> snapshot,
            double remainingDamage,
            double originalDamage,
            double absorbedDamage
    ) {
        if (!damagedHookInProgress.add(victimId)) {
            return List.of();
        }
        try {
            long now = clockMillis.getAsLong();
            boolean fullyAbsorbed = originalDamage > 1e-6 && remainingDamage <= 1e-6 && absorbedDamage > 1e-6;
            Map<String, String> params = Map.of(
                    "damage", String.valueOf(remainingDamage),
                    "raw_damage", String.valueOf(originalDamage),
                    "absorbed_damage", String.valueOf(absorbedDamage),
                    "fully_absorbed", String.valueOf(fullyAbsorbed)
            );
            List<String> triggered = new ArrayList<>();
            Entity entity = safeGetEntity(victimId);
            for (ActiveAura aura : snapshot) {
                if (now >= aura.expiresAtMillis) continue;
                String skill = aura.config.onDamagedSkill();
                if (skill == null || skill.isBlank()) continue;
                if (fullyAbsorbed && !aura.config.triggerOnAbsorbed()) continue;
                triggered.add(skill);
                if (entity != null) {
                    fireSkill(aura, skill, entity, params);
                }
            }
            return triggered;
        } finally {
            damagedHookInProgress.remove(victimId);
        }
    }

    public void clearEntity(UUID entityId) {
        if (entityId == null) return;
        Map<String, ActiveAura> map = activeByEntity.remove(entityId);
        if (map != null) {
            for (ActiveAura aura : map.values()) {
                revertComponents(aura);
                if (aura.config.cancelOnDeath()) {
                    fireSkill(aura, aura.config.onTerminateSkill().isBlank()
                            ? aura.config.onEndSkill()
                            : aura.config.onTerminateSkill());
                }
            }
        }
        stunnedEntities.remove(entityId);
        invulnerableEntities.remove(entityId);
        silencedEntities.remove(entityId);
        damagedHookInProgress.remove(entityId);
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (Map<String, ActiveAura> map : activeByEntity.values()) {
            for (ActiveAura aura : map.values()) {
                revertComponents(aura);
            }
        }
        activeByEntity.clear();
        stunnedEntities.clear();
        invulnerableEntities.clear();
        silencedEntities.clear();
        damagedHookInProgress.clear();
    }

    public int getActiveCount() {
        int total = 0;
        for (Map<String, ActiveAura> map : activeByEntity.values()) {
            total += map.size();
        }
        return total;
    }

    private ActiveAura getActiveAura(UUID entityId, String auraName) {
        if (entityId == null || auraName == null || auraName.isBlank()) {
            return null;
        }
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null) {
            return null;
        }
        ActiveAura aura = map.get(auraName.trim().toLowerCase(Locale.ROOT));
        if (aura == null) {
            return null;
        }
        if (clockMillis.getAsLong() >= aura.expiresAtMillis) {
            removeAura(entityId, auraName, false);
            return null;
        }
        return aura;
    }

    private void ensureTaskRunning() {
        if (plugin == null || !plugin.isEnabled() || tickTask != null) {
            return;
        }
        try {
            tickTask = schedulerAdapter.runGlobalRepeating(plugin, this::profiledTickAll, 1L, 1L);
        } catch (Throwable ignored) {
            // Safe when invoked in headless JUnit tests without a live Paper scheduler
        }
    }

    private void profiledTickAll() {
        long start = profiler != null ? System.nanoTime() : 0L;
        try {
            tickAll();
        } finally {
            if (profiler != null) {
                profiler.recordNanos("AuraEngine", System.nanoTime() - start);
            }
        }
    }

    private void tickAll() {
        if (activeByEntity.isEmpty()) {
            if (tickTask != null) {
                tickTask.cancel();
                tickTask = null;
            }
            return;
        }
        long now = clockMillis.getAsLong();
        Iterator<Map.Entry<UUID, Map<String, ActiveAura>>> outer = activeByEntity.entrySet().iterator();
        while (outer.hasNext()) {
            Map.Entry<UUID, Map<String, ActiveAura>> entry = outer.next();
            UUID entityId = entry.getKey();
            Entity entity = safeGetEntity(entityId);
            if (entity == null || !entity.isValid() || entity.isDead()) {
                for (ActiveAura aura : entry.getValue().values()) {
                    revertComponents(aura);
                }
                outer.remove();
                stunnedEntities.remove(entityId);
                invulnerableEntities.remove(entityId);
                silencedEntities.remove(entityId);
                continue;
            }
            Iterator<Map.Entry<String, ActiveAura>> inner = entry.getValue().entrySet().iterator();
            while (inner.hasNext()) {
                ActiveAura aura = inner.next().getValue();
                aura.elapsedTicks++;
                boolean terminateMatched = checkTerminate(aura, entity);
                TickOutcome outcome = evaluateTick(aura, now, terminateMatched);
                if (outcome != TickOutcome.CONTINUE) {
                    // Atomic CAS remove prevents double onEndSkill when an earlier sibling's
                    // onEndSkill triggers getActiveAura() lazy-expiry on this same aura.
                    if (!entry.getValue().remove(aura.config.name(), aura)) {
                        continue;
                    }
                    revertComponents(aura);
                    String endSkill = (outcome == TickOutcome.TERMINATED && !aura.config.onTerminateSkill().isBlank())
                            ? aura.config.onTerminateSkill()
                            : aura.config.onEndSkill();
                    fireSkill(aura, endSkill, entity);
                    continue;
                }
                tickComponents(aura, entity);
                if (aura.elapsedTicks % aura.config.intervalTicks() == 0) {
                    fireSkill(aura, aura.config.onTickSkill(), entity);
                }
            }
            if (entry.getValue().isEmpty()) {
                outer.remove();
            }
        }
    }

    private void applyComponents(ActiveAura aura) {
        if (aura == null || aura.config.components().isEmpty()) {
            return;
        }
        Set<String> comps = aura.config.components();
        if (comps.contains("STUN")) {
            stunnedEntities.add(aura.targetId);
        }
        if (comps.contains("INVULNERABLE")) {
            invulnerableEntities.add(aura.targetId);
        }
        if (comps.contains("SILENCE")) {
            silencedEntities.add(aura.targetId);
        }
        Entity entity = safeGetEntity(aura.targetId);
        if (entity == null) {
            return;
        }
        if (comps.contains("GLOW")) {
            aura.previousGlow = entity.isGlowing();
            entity.setGlowing(true);
        }
        if (comps.contains("INVISIBLE") && entity instanceof org.bukkit.entity.LivingEntity living) {
            aura.previousInvisible = living.isInvisible();
            living.setInvisible(true);
        }
        if (comps.contains("FLY") && entity instanceof Player player) {
            aura.previousAllowFlight = player.getAllowFlight();
            player.setAllowFlight(true);
        }
        if (comps.contains("STAT") && entity instanceof Attributable attributable && plugin != null) {
            for (Map.Entry<String, Double> stat : aura.config.statModifiers().entrySet()) {
                Attribute attr = resolveAttribute(stat.getKey());
                if (attr == null) continue;
                AttributeInstance inst = attributable.getAttribute(attr);
                if (inst == null) continue;
                String safeKey = "mx_aura_" + aura.config.name().replaceAll("[^a-z0-9_.-]", "_")
                        + "_" + stat.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
                NamespacedKey key = new NamespacedKey(plugin, safeKey);
                inst.removeModifier(key);
                inst.addTransientModifier(new AttributeModifier(key, stat.getValue(), AttributeModifier.Operation.ADD_NUMBER));
                aura.appliedModifiers.add(new AttributeModifierRecord(attr, key));
            }
        }
        if (comps.contains("CHUNK_LOAD") && plugin != null && entity.getLocation().getWorld() != null) {
            World world = entity.getLocation().getWorld();
            int cx = entity.getLocation().getBlockX() >> 4;
            int cz = entity.getLocation().getBlockZ() >> 4;
            if (world.addPluginChunkTicket(cx, cz, plugin)) {
                aura.ticketWorld = world;
                aura.ticketChunkX = cx;
                aura.ticketChunkZ = cz;
                aura.hasChunkTicket = true;
            }
        }
    }

    private void tickComponents(ActiveAura aura, Entity entity) {
        Set<String> comps = aura.config.components();
        if (comps.isEmpty()) {
            return;
        }
        if (comps.contains("FEAR") && aura.originMeta != null && aura.originMeta.getCaster() != null
                && aura.originMeta.getCaster().getEntity() != null) {
            Entity caster = aura.originMeta.getCaster().getEntity().getBukkitEntity();
            if (caster != null && caster.getWorld().equals(entity.getWorld())) {
                entity.setVelocity(computeFearVelocity(entity.getLocation(), caster.getLocation(), 0.35));
            }
        }
        if (comps.contains("CHUNK_LOAD") && plugin != null && entity.getLocation().getWorld() != null) {
            World world = entity.getLocation().getWorld();
            int cx = entity.getLocation().getBlockX() >> 4;
            int cz = entity.getLocation().getBlockZ() >> 4;
            if (!aura.hasChunkTicket || !world.equals(aura.ticketWorld)
                    || cx != aura.ticketChunkX || cz != aura.ticketChunkZ) {
                releaseChunkTicket(aura);
                if (world.addPluginChunkTicket(cx, cz, plugin)) {
                    aura.ticketWorld = world;
                    aura.ticketChunkX = cx;
                    aura.ticketChunkZ = cz;
                    aura.hasChunkTicket = true;
                }
            }
        }
    }

    private void revertComponents(ActiveAura aura) {
        if (aura == null || aura.config.components().isEmpty()) {
            return;
        }
        Set<String> comps = aura.config.components();
        if (comps.contains("STUN")) {
            stunnedEntities.remove(aura.targetId);
        }
        if (comps.contains("INVULNERABLE")) {
            invulnerableEntities.remove(aura.targetId);
        }
        if (comps.contains("SILENCE")) {
            silencedEntities.remove(aura.targetId);
        }
        Entity entity = safeGetEntity(aura.targetId);
        if (entity != null) {
            if (aura.previousGlow != null) {
                entity.setGlowing(aura.previousGlow);
            }
            if (aura.previousInvisible != null && entity instanceof org.bukkit.entity.LivingEntity living) {
                living.setInvisible(aura.previousInvisible);
            }
            if (aura.previousAllowFlight != null && entity instanceof Player player) {
                player.setAllowFlight(aura.previousAllowFlight);
                if (!aura.previousAllowFlight) {
                    player.setFlying(false);
                }
            }
            if (!aura.appliedModifiers.isEmpty() && entity instanceof Attributable attributable) {
                for (AttributeModifierRecord rec : aura.appliedModifiers) {
                    AttributeInstance inst = attributable.getAttribute(rec.attribute());
                    if (inst != null) {
                        inst.removeModifier(rec.key());
                    }
                }
                aura.appliedModifiers.clear();
            }
        }
        releaseChunkTicket(aura);
    }

    private void releaseChunkTicket(ActiveAura aura) {
        if (aura.hasChunkTicket && aura.ticketWorld != null && plugin != null) {
            try {
                aura.ticketWorld.removePluginChunkTicket(aura.ticketChunkX, aura.ticketChunkZ, plugin);
            } catch (Throwable ignored) {
                // Safe if world unloaded
            }
            aura.hasChunkTicket = false;
            aura.ticketWorld = null;
        }
    }

    private static Attribute resolveAttribute(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return null;
        }
        String key = rawName.trim().toLowerCase(Locale.ROOT).replace("generic_", "");
        Attribute direct = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(key));
        if (direct != null) {
            return direct;
        }
        return Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic_" + key));
    }

    private boolean checkTerminate(ActiveAura aura, Entity entity) {
        if (aura.terminateNode == null || conditionEvaluator == null) {
            return false;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(aura.originMeta, BukkitAdapter.adapt(entity));
        TargeterConditionEvaluator.EntityEvalContext evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                entity,
                entity.getLocation(),
                ctx,
                e -> isMythicMob(e)
        );
        return conditionEvaluator.testEntity(aura.terminateNode, evalCtx);
    }

    private void fireSkill(ActiveAura aura, String skillName) {
        if (skillName == null || skillName.isBlank()) {
            return;
        }
        Entity entity = safeGetEntity(aura.targetId);
        if (entity != null) {
            fireSkill(aura, skillName, entity, Map.of());
        }
    }

    private void fireSkill(ActiveAura aura, String skillName, Entity entity) {
        fireSkill(aura, skillName, entity, Map.of());
    }

    private void fireSkill(ActiveAura aura, String skillName, Entity entity, Map<String, String> extraParams) {
        if (skillName == null || skillName.isBlank() || skillService == null || aura.originMeta == null) {
            return;
        }
        AbstractEntity adapted = BukkitAdapter.adapt(entity);
        Map<String, String> params = new LinkedHashMap<>();
        params.put("aura", aura.config.name());
        params.put("aura_stacks", String.valueOf(aura.stacks));
        if (extraParams != null && !extraParams.isEmpty()) {
            params.putAll(extraParams);
        }
        skillService.invokeSkill(
                skillName,
                aura.originMeta,
                adapted,
                adapted != null ? adapted.getLocation() : null,
                params,
                true,
                null
        );
    }

    private static Entity safeGetEntity(UUID id) {
        try {
            return Bukkit.getServer() != null ? Bukkit.getEntity(id) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isMythicMob(Entity e) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
