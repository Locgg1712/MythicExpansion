package dev.mythicexpansion.modules.aura;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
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
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
            boolean reboundProjectiles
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

        ActiveAura(UUID targetId, AuraConfig config, SkillMetadata originMeta,
                   ConditionExpressionParser.ConditionNode terminateNode, long nowMillis, Location startLocation) {
            this.targetId = targetId;
            this.config = config;
            this.originMeta = originMeta;
            this.terminateNode = terminateNode;
            this.expiresAtMillis = nowMillis + config.durationTicks() * 50L;
            this.remainingCharges = config.charges();
            this.stacks = 1;
            this.elapsedTicks = 0;
            this.startLocation = startLocation != null ? startLocation.clone() : null;
        }
    }

    private final Plugin plugin;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private final LongSupplier clockMillis;
    private final Map<UUID, Map<String, ActiveAura>> activeByEntity = new ConcurrentHashMap<>();
    private BukkitTask tickTask;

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
        SkillMetadata clonedMeta = originMeta != null ? originMeta.deepClone() : null;
        ActiveAura created = new ActiveAura(targetId, config, clonedMeta, node, now, startLocation);
        map.put(key, created);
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
     */
    public boolean removeAura(UUID entityId, String auraName, boolean terminated) {
        if (entityId == null || auraName == null || auraName.isBlank()) {
            return false;
        }
        Map<String, ActiveAura> map = activeByEntity.get(entityId);
        if (map == null) {
            return false;
        }
        ActiveAura removed = map.remove(auraName.trim().toLowerCase(Locale.ROOT));
        if (removed == null) {
            return false;
        }
        if (map.isEmpty()) {
            activeByEntity.remove(entityId);
        }
        fireSkill(removed, terminated && !removed.config.onTerminateSkill().isBlank()
                ? removed.config.onTerminateSkill()
                : removed.config.onEndSkill());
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

    public void clearEntity(UUID entityId) {
        if (entityId == null) return;
        Map<String, ActiveAura> map = activeByEntity.remove(entityId);
        if (map != null) {
            for (ActiveAura aura : map.values()) {
                if (aura.config.cancelOnDeath()) {
                    fireSkill(aura, aura.config.onTerminateSkill().isBlank()
                            ? aura.config.onEndSkill()
                            : aura.config.onTerminateSkill());
                }
            }
        }
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        activeByEntity.clear();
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
            tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
        } catch (Throwable ignored) {
            // Safe when invoked in headless JUnit tests without a live Paper scheduler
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
                outer.remove();
                continue;
            }
            Iterator<Map.Entry<String, ActiveAura>> inner = entry.getValue().entrySet().iterator();
            while (inner.hasNext()) {
                ActiveAura aura = inner.next().getValue();
                aura.elapsedTicks++;
                boolean terminateMatched = checkTerminate(aura, entity);
                TickOutcome outcome = evaluateTick(aura, now, terminateMatched);
                if (outcome != TickOutcome.CONTINUE) {
                    inner.remove();
                    String endSkill = (outcome == TickOutcome.TERMINATED && !aura.config.onTerminateSkill().isBlank())
                            ? aura.config.onTerminateSkill()
                            : aura.config.onEndSkill();
                    fireSkill(aura, endSkill, entity);
                    continue;
                }
                if (aura.elapsedTicks % aura.config.intervalTicks() == 0) {
                    fireSkill(aura, aura.config.onTickSkill(), entity);
                }
            }
            if (entry.getValue().isEmpty()) {
                outer.remove();
            }
        }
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
            fireSkill(aura, skillName, entity);
        }
    }

    private void fireSkill(ActiveAura aura, String skillName, Entity entity) {
        if (skillName == null || skillName.isBlank() || skillService == null || aura.originMeta == null) {
            return;
        }
        AbstractEntity adapted = BukkitAdapter.adapt(entity);
        skillService.invokeSkill(
                skillName,
                aura.originMeta,
                adapted,
                adapted != null ? adapted.getLocation() : null,
                Map.of("aura", aura.config.name(), "aura_stacks", String.valueOf(aura.stacks)),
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
