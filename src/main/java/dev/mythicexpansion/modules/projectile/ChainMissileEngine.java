package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.damage.DamageCalculationRequest;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Chain Missile engine and mechanic ({@code mxChainMissile}) reproducing multi-hop chaining
 * with configurable chain count, radius, hop delay, damage falloff, max travel distance,
 * target exclusion, inline filtering, visual beam particles, and custom impact callbacks.
 */
public final class ChainMissileEngine {

    public record ChainConfig(
            int maxChains,
            double chainRadius,
            int delayTicks,
            double initialDamage,
            double damageFalloff,
            double maxTravelDistance,
            DamageElement element,
            Particle particle,
            ConditionExpressionParser.ConditionNode hitConditions,
            String onHitSkill,
            String onStartSkill,
            String onEndSkill,
            boolean excludeCaster,
            boolean allowRehit,
            boolean returnToCaster,
            boolean fromOrigin,
            boolean cancelOnCasterDeath
    ) {
        public ChainConfig(
                int maxChains,
                double chainRadius,
                int delayTicks,
                double initialDamage,
                double damageFalloff,
                double maxTravelDistance,
                DamageElement element,
                Particle particle,
                ConditionExpressionParser.ConditionNode hitConditions,
                String onHitSkill,
                String onStartSkill,
                String onEndSkill,
                boolean excludeCaster,
                boolean allowRehit,
                boolean returnToCaster,
                boolean fromOrigin
        ) {
            this(maxChains, chainRadius, delayTicks, initialDamage, damageFalloff, maxTravelDistance,
                    element, particle, hitConditions, onHitSkill, onStartSkill, onEndSkill,
                    excludeCaster, allowRehit, returnToCaster, fromOrigin, false);
        }

        public ChainConfig(
                int maxChains,
                double chainRadius,
                int delayTicks,
                double initialDamage,
                double damageFalloff,
                double maxTravelDistance,
                DamageElement element,
                Particle particle,
                ConditionExpressionParser.ConditionNode hitConditions,
                String onHitSkill,
                boolean excludeCaster,
                boolean allowRehit,
                boolean returnToCaster
        ) {
            this(maxChains, chainRadius, delayTicks, initialDamage, damageFalloff, maxTravelDistance,
                    element, particle, hitConditions, onHitSkill, "", "", excludeCaster, allowRehit, returnToCaster, false, false);
        }
    }

    private final Plugin plugin;
    private volatile PluginConfig pluginConfig;
    private final DamageEngine damageEngine;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private final Set<SchedulerAdapter.CancellableTask> activeTasks = ConcurrentHashMap.newKeySet();
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    public ChainMissileEngine(
            Plugin plugin,
            PluginConfig pluginConfig,
            DamageEngine damageEngine,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService
    ) {
        this.plugin = plugin;
        this.pluginConfig = pluginConfig;
        this.damageEngine = damageEngine;
        this.conditionEvaluator = conditionEvaluator;
        this.skillService = skillService;
    }

    public void reload(PluginConfig newConfig) {
        this.pluginConfig = newConfig;
    }

    public void shutdown() {
        for (SchedulerAdapter.CancellableTask task : activeTasks) {
            task.cancel();
        }
        activeTasks.clear();
    }

    public void startChain(SkillMetadata data, Entity initialTarget, ChainConfig rawConfig) {
        if (initialTarget == null || !initialTarget.isValid() || initialTarget.isDead()) {
            return;
        }
        int cappedChains = Math.max(1, Math.min(rawConfig.maxChains(), pluginConfig.getMaxChainTargetsLimit()));
        ChainConfig cfg = new ChainConfig(
                cappedChains,
                Math.max(0.5, rawConfig.chainRadius()),
                Math.max(0, rawConfig.delayTicks()),
                Math.max(0.0, rawConfig.initialDamage()),
                Math.max(0.0, rawConfig.damageFalloff()),
                Math.max(1.0, rawConfig.maxTravelDistance()),
                rawConfig.element(),
                rawConfig.particle(),
                rawConfig.hitConditions(),
                rawConfig.onHitSkill(),
                rawConfig.onStartSkill(),
                rawConfig.onEndSkill(),
                rawConfig.excludeCaster(),
                rawConfig.allowRehit(),
                rawConfig.returnToCaster(),
                rawConfig.fromOrigin(),
                rawConfig.cancelOnCasterDeath()
        );

        SkillMetadata cloned = data.deepClone();
        Entity casterEntity = cloned.getCaster() != null && cloned.getCaster().getEntity() != null
                ? cloned.getCaster().getEntity().getBukkitEntity()
                : null;
        if (shouldAbortForCaster(casterEntity, cfg.cancelOnCasterDeath())) {
            return;
        }
        Location startLoc = MythicMobsContextBuilder.resolveExecutionStartLocation(cloned, cfg.fromOrigin());
        if (startLoc == null) {
            startLoc = initialTarget.getLocation();
        }

        if (cfg.onStartSkill() != null && !cfg.onStartSkill().isBlank()) {
            skillService.invokeSkill(
                    cfg.onStartSkill(), cloned, BukkitAdapter.adapt(initialTarget), BukkitAdapter.adapt(startLoc),
                    Map.of("chain_max", String.valueOf(cfg.maxChains())), true, null
            );
        }

        Set<UUID> visited = new HashSet<>();
        if (cfg.excludeCaster() && casterEntity != null) {
            visited.add(casterEntity.getUniqueId());
        }
        executeHop(cloned, casterEntity, startLoc, initialTarget, cfg, 0, cfg.initialDamage(), 0.0, visited);
    }

    private void executeHop(
            SkillMetadata meta,
            Entity casterEntity,
            Location fromLocation,
            Entity currentTarget,
            ChainConfig cfg,
            int hopIndex,
            double currentDamage,
            double totalDistance,
            Set<UUID> visited
    ) {
        if (currentTarget == null || !currentTarget.isValid() || currentTarget.isDead()) {
            return;
        }
        Location targetLoc = currentTarget instanceof LivingEntity le
                ? le.getEyeLocation()
                : currentTarget.getLocation();
        if (fromLocation.getWorld() == null || !fromLocation.getWorld().equals(targetLoc.getWorld())) {
            return;
        }
        double hopDist = fromLocation.distance(targetLoc);
        double nextTotalDist = totalDistance + hopDist;
        if (nextTotalDist > cfg.maxTravelDistance()) {
            return;
        }

        spawnBeamParticles(fromLocation, targetLoc, cfg.particle());

        if (!cfg.allowRehit()) {
            visited.add(currentTarget.getUniqueId());
        }

        if (currentDamage > 0.0 && currentTarget instanceof LivingEntity living) {
            String mobType = MythicBukkit.inst().getMobManager().getActiveMob(currentTarget.getUniqueId())
                    .map(ActiveMob::getMobType)
                    .orElse(null);
            DamageCalculationRequest req = new DamageCalculationRequest(
                    currentDamage, cfg.element(), 1.0, 0.0, damageEngine.getDefaultCritMultiplier(),
                    false, false, false,
                    casterEntity != null ? casterEntity.getUniqueId() : null,
                    currentTarget.getUniqueId(),
                    "mxChainMissile"
            );
            damageEngine.applyDamage(casterEntity, living, req, mobType);
        }

        if (cfg.onHitSkill() != null && !cfg.onHitSkill().isBlank()) {
            skillService.invokeSkill(
                    cfg.onHitSkill(),
                    meta,
                    BukkitAdapter.adapt(currentTarget),
                    BukkitAdapter.adapt(targetLoc),
                    Map.of("chain_hop", String.valueOf(hopIndex), "chain_damage", String.valueOf(currentDamage)),
                    true,
                    null
            );
        }

        int nextHop = hopIndex + 1;
        if (nextHop >= cfg.maxChains()) {
            finishChain(meta, casterEntity, currentTarget, targetLoc, cfg, nextHop);
            return;
        }
        double nextDamage = currentDamage * cfg.damageFalloff();

        Runnable scheduleNext = () -> {
            if (!currentTarget.isValid() || shouldAbortForCaster(casterEntity, cfg.cancelOnCasterDeath())) return;
            World w = currentTarget.getWorld();
            double r = cfg.chainRadius();
            Collection<Entity> nearby = w.getNearbyEntities(targetLoc, r, r, r);
            Entity nextTarget = selectNextTarget(
                    nearby,
                    targetLoc,
                    r,
                    visited,
                    currentTarget.getUniqueId(),
                    candidate -> {
                        AbstractEntity abs = BukkitAdapter.adapt(candidate);
                        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(meta, abs);
                        var evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                                candidate, targetLoc, ctx,
                                e -> MythicBukkit.inst().getMobManager().isMythicMob(e)
                        );
                        return conditionEvaluator.testEntity(cfg.hitConditions(), evalCtx);
                    }
            );
            if (nextTarget != null) {
                executeHop(meta, casterEntity, targetLoc, nextTarget, cfg, nextHop, nextDamage, nextTotalDist, visited);
            } else {
                finishChain(meta, casterEntity, currentTarget, targetLoc, cfg, nextHop);
            }
        };

        if (cfg.delayTicks() <= 0 || plugin == null) {
            scheduleNext.run();
        } else {
            final SchedulerAdapter.CancellableTask[] holder = new SchedulerAdapter.CancellableTask[1];
            holder[0] = schedulerAdapter.runGlobalDelayed(plugin, () -> {
                if (holder[0] != null) activeTasks.remove(holder[0]);
                scheduleNext.run();
            }, cfg.delayTicks());
            activeTasks.add(holder[0]);
        }
    }

    /**
     * Pure helper checking whether a chain missile should abort due to caster death/despawn.
     */
    public static boolean shouldAbortForCaster(Entity casterEntity, boolean cancelOnCasterDeath) {
        if (!cancelOnCasterDeath) return false;
        return casterEntity == null || !casterEntity.isValid() || casterEntity.isDead();
    }

    private void finishChain(
            SkillMetadata meta,
            Entity casterEntity,
            Entity lastTarget,
            Location lastLoc,
            ChainConfig cfg,
            int totalHops
    ) {
        if (cfg.returnToCaster() && casterEntity != null && casterEntity.isValid() && !casterEntity.isDead()) {
            Location casterLoc = casterEntity instanceof LivingEntity le ? le.getEyeLocation() : casterEntity.getLocation();
            spawnBeamParticles(lastLoc, casterLoc, cfg.particle());
        }
        if (cfg.onEndSkill() != null && !cfg.onEndSkill().isBlank()) {
            skillService.invokeSkill(
                    cfg.onEndSkill(),
                    meta,
                    lastTarget != null ? BukkitAdapter.adapt(lastTarget) : null,
                    BukkitAdapter.adapt(lastLoc),
                    Map.of("chain_hops", String.valueOf(totalHops)),
                    true,
                    null
            );
        }
    }

    /**
     * Pure helper selecting the nearest valid chain target within radius, excluding visited/self entities.
     */
    public static Entity selectNextTarget(
            Collection<Entity> candidates,
            Location from,
            double radius,
            Set<UUID> excluded,
            UUID currentTargetId,
            Predicate<Entity> filter
    ) {
        double radiusSq = radius * radius;
        return candidates.stream()
                .filter(e -> e != null && e.isValid() && !e.isDead())
                .filter(e -> currentTargetId == null || !currentTargetId.equals(e.getUniqueId()))
                .filter(e -> excluded == null || !excluded.contains(e.getUniqueId()))
                .filter(e -> e.getLocation().toVector().distanceSquared(from.toVector()) <= radiusSq)
                .filter(e -> filter == null || filter.test(e))
                .min(Comparator.comparingDouble(e -> e.getLocation().toVector().distanceSquared(from.toVector())))
                .orElse(null);
    }

    /**
     * Pure helper calculating damage on a specific chain hop index (0-based).
     */
    public static double computeHopDamage(double initialDamage, double falloff, int hopIndex) {
        return Math.max(0.0, initialDamage) * Math.pow(Math.max(0.0, falloff), Math.max(0, hopIndex));
    }

    private static void spawnBeamParticles(Location from, Location to, Particle particle) {
        if (particle == null || from.getWorld() == null) return;
        Vector delta = to.toVector().subtract(from.toVector());
        double dist = delta.length();
        if (dist < 0.1) return;
        int steps = Math.min(48, Math.max(2, (int) (dist * 3.0)));
        Vector step = delta.multiply(1.0 / steps);
        Location cursor = from.clone();
        for (int i = 0; i <= steps; i++) {
            dev.mythicexpansion.core.compat.SafeParticleSpawner.spawn(from.getWorld(), particle, cursor, 1, 0, 0, 0, 0);
            cursor.add(step);
        }
    }

    /**
     * MythicMobs mechanic wrapper ({@code mxChainMissile} / {@code mxChain}).
     */
    public static final class MxChainMissileMechanic implements ITargetedEntitySkill {

        private final ChainMissileEngine engine;
        private final VariableResolver variableResolver;
        private final String maxChainsExpr;
        private final String radiusExpr;
        private final int delayTicks;
        private final String damageExpr;
        private final double falloff;
        private final double maxDistance;
        private final String elementExpr;
        private final Particle particle;
        private final ConditionExpressionParser.ConditionNode hitConditions;
        private final String onHitSkill;
        private final String onStartSkill;
        private final String onEndSkill;
        private final boolean excludeCaster;
        private final boolean allowRehit;
        private final boolean returnToCaster;
        private final boolean fromOrigin;
        private final boolean cancelOnCasterDeath;

        public MxChainMissileMechanic(
                ChainMissileEngine engine,
                VariableResolver variableResolver,
                MythicLineConfig config
        ) {
            this.engine = engine;
            this.variableResolver = variableResolver;
            this.maxChainsExpr = config.getString(new String[]{"bounces", "maxChains", "chains", "b", "c"}, "2");
            this.radiusExpr = config.getString(new String[]{"bounceradius", "bouncerange", "radius", "chainRadius", "range", "r"}, "5");
            this.delayTicks = config.getInteger(new String[]{"delay", "chainDelay", "d"}, 4);
            this.damageExpr = config.getString(new String[]{"damage", "amount", "a"}, "10");
            this.falloff = config.getDouble(new String[]{"falloff", "damageFalloff", "f"}, 0.85);
            this.maxDistance = config.getDouble(new String[]{"maxDistance", "mr", "md"}, 40.0);
            this.elementExpr = config.getString(new String[]{"element", "type"}, "LIGHTNING");
            this.particle = MxProjectileMechanic.parseParticle(config.getString(new String[]{"particle", "p"}, "ELECTRIC_SPARK"));
            this.hitConditions = ConditionExpressionParser.parse(
                    config.getString(new String[]{"bounceConditions", "hitConditions", "conditions", "cond"}, "isLiving")
            );
            this.onHitSkill = config.getString(new String[]{"onHitSkill", "onHit", "onhit", "oH", "oh"}, "");
            this.onStartSkill = config.getString(new String[]{"onStartSkill", "onStart", "onstart", "oS", "os"}, "");
            this.onEndSkill = config.getString(new String[]{"onEndSkill", "onEnd", "onend", "oE", "oe"}, "");
            this.excludeCaster = config.getBoolean(new String[]{"excludeCaster"}, true);
            this.allowRehit = config.getBoolean(new String[]{"allowRehit"}, false);
            this.returnToCaster = config.getBoolean(new String[]{"returnToCaster", "return", "rtc"}, false);
            this.fromOrigin = config.getBoolean(new String[]{"fromOrigin", "fo", "sourceIsOrigin"}, false);
            this.cancelOnCasterDeath = config.getBoolean(new String[]{"cancelOnCasterDeath", "stopOnDeath", "cod"}, false);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            if (target == null || target.getBukkitEntity() == null) {
                return SkillResult.INVALID_TARGET;
            }
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            ChainConfig cfg = new ChainConfig(
                    Math.max(1, variableResolver.resolveInt(maxChainsExpr, ctx, 2)),
                    Math.max(0.5, variableResolver.resolveDouble(radiusExpr, ctx, 5.0)),
                    delayTicks,
                    Math.max(0.0, variableResolver.resolveDouble(damageExpr, ctx, 10.0)),
                    falloff,
                    maxDistance,
                    DamageElement.of(variableResolver.resolveString(elementExpr, ctx)),
                    particle,
                    hitConditions,
                    onHitSkill,
                    onStartSkill,
                    onEndSkill,
                    excludeCaster,
                    allowRehit,
                    returnToCaster,
                    fromOrigin,
                    cancelOnCasterDeath
            );
            engine.startChain(data, target.getBukkitEntity(), cfg);
            return SkillResult.SUCCESS;
        }
    }
}
