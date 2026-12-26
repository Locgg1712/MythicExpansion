package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.damage.DamageCalculationRequest;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tick-driven projectile simulator supporting block/entity bouncing, bounce callbacks,
 * inline hit conditions, piercing, homing, target switching, trails, and strict lifecycle limits.
 */
public final class ProjectileEngine {

    private static final class ActiveProjectile {
        final SkillMetadata originMeta;
        final ProjectileConfig config;
        final UUID casterId;
        final UUID initialTargetId;
        final Location originLocation;
        final Location position;
        Vector velocity;
        Entity homingTarget;
        int ticksAlive;
        int remainingBounces;
        int remainingPierces;
        double distanceTraveled;
        final java.util.Map<UUID, Integer> lastHitTickByEntity = new java.util.HashMap<>();

        ActiveProjectile(SkillMetadata originMeta, ProjectileConfig config, Location start, Vector velocity, Entity initialTarget) {
            this.originMeta = originMeta.deepClone();
            this.config = config;
            this.casterId = originMeta.getCaster() != null && originMeta.getCaster().getEntity() != null
                    ? originMeta.getCaster().getEntity().getUniqueId()
                    : null;
            this.initialTargetId = initialTarget != null ? initialTarget.getUniqueId() : null;
            this.originLocation = start.clone();
            this.position = start.clone();
            this.velocity = velocity.clone();
            this.homingTarget = initialTarget;
            this.remainingBounces = config.maxBounces();
            this.remainingPierces = config.piercing();
        }
    }

    private final Plugin plugin;
    private final DamageEngine damageEngine;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private volatile PluginConfig pluginConfig;
    private final List<ActiveProjectile> active = new ArrayList<>();
    private SchedulerAdapter.CancellableTask tickTask;
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();
    private EngineProfiler profiler;

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    public void setProfiler(EngineProfiler profiler) {
        this.profiler = profiler;
    }

    public ProjectileEngine(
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

    public boolean launch(SkillMetadata data, Location start, Vector direction, Entity initialTarget, ProjectileConfig rawConfig) {
        if (start == null || start.getWorld() == null || direction == null) {
            return false;
        }
        if (active.size() >= pluginConfig.getMaxActiveProjectiles()) {
            return false;
        }
        ProjectileConfig clamped = new ProjectileConfig(
                rawConfig.velocity(),
                rawConfig.gravity(),
                Math.max(0, Math.min(rawConfig.maxBounces(), pluginConfig.getMaxBouncesLimit())),
                rawConfig.restitution(),
                rawConfig.velocityRetention(),
                rawConfig.bounceEntities(),
                Math.max(1, Math.min(rawConfig.maxLifetimeTicks(), pluginConfig.getMaxProjectileLifetimeTicks())),
                Math.max(1.0, Math.min(rawConfig.maxRange(), pluginConfig.getMaxProjectileRangeLimit())),
                Math.max(0, rawConfig.piercing()),
                rawConfig.homing(),
                rawConfig.homingStrength(),
                rawConfig.homingRadius(),
                rawConfig.targetSwitch(),
                Math.max(0.1, rawConfig.hitRadius()),
                rawConfig.damage(),
                rawConfig.element(),
                rawConfig.trailParticle(),
                rawConfig.hitConditions(),
                rawConfig.onBounceSkill(),
                rawConfig.onHitSkill(),
                rawConfig.onHitBlockSkill(),
                rawConfig.onTickSkill(),
                rawConfig.onEndSkill(),
                rawConfig.stopAtBlock(),
                rawConfig.hitPlayers(),
                rawConfig.hitNonPlayers(),
                rawConfig.hitSelf(),
                rawConfig.hitArmorStands(),
                rawConfig.hitTargetOnly(),
                rawConfig.hugSurface(),
                Math.max(0, rawConfig.immuneDelayTicks()),
                rawConfig.stopConditions(),
                rawConfig.blockConditions()
        );
        Vector vel = direction.lengthSquared() < 1e-8
                ? new Vector(0, 0, clamped.velocity())
                : direction.clone().normalize().multiply(clamped.velocity());
        active.add(new ActiveProjectile(data, clamped, start, vel, initialTarget));
        ensureTaskRunning();
        return true;
    }

    /**
     * Pure testable helper checking MythicMobs {@code stopConditions} at the projectile's current location.
     */
    public static boolean shouldStopAtLocation(
            ConditionExpressionParser.ConditionNode stopConditions,
            Location loc,
            TargeterConditionEvaluator eval
    ) {
        if (stopConditions == null || loc == null || eval == null) {
            return false;
        }
        return eval.testLocation(stopConditions, new TargeterConditionEvaluator.LocationEvalContext(loc, loc, VariableContext.empty()));
    }

    /**
     * Pure testable helper checking MythicMobs {@code blockConditions} before colliding/bouncing on a solid block.
     */
    public static boolean shouldCollideWithBlock(
            ConditionExpressionParser.ConditionNode blockConditions,
            Location blockLoc,
            TargeterConditionEvaluator eval
    ) {
        if (blockConditions == null || blockLoc == null || eval == null) {
            return true;
        }
        return eval.testLocation(blockConditions, new TargeterConditionEvaluator.LocationEvalContext(blockLoc, blockLoc, VariableContext.empty()));
    }

    /**
     * Pure testable helper checking MythicMobs entity-type hit filters
     * ({@code hitSelf}, {@code hitPlayers}, {@code hitNonPlayers}, {@code hitArmorStands}, {@code hitTargetOnly}).
     */
    public static boolean canHitEntity(Entity candidate, UUID casterId, UUID initialTargetId, ProjectileConfig cfg) {
        if (candidate == null || !candidate.isValid() || candidate.isDead()) {
            return false;
        }
        if (!cfg.hitSelf() && casterId != null && casterId.equals(candidate.getUniqueId())) {
            return false;
        }
        if (cfg.hitTargetOnly() && initialTargetId != null && !initialTargetId.equals(candidate.getUniqueId())) {
            return false;
        }
        if (candidate instanceof org.bukkit.entity.ArmorStand) {
            return cfg.hitArmorStands();
        }
        if (candidate instanceof org.bukkit.entity.Player) {
            return cfg.hitPlayers();
        }
        return cfg.hitNonPlayers();
    }

    public int activeCount() {
        return active.size();
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        active.clear();
    }

    private void ensureTaskRunning() {
        if (tickTask != null || plugin == null) {
            return;
        }
        int interval = Math.max(1, pluginConfig.getProjectileTickInterval());
        tickTask = schedulerAdapter.runGlobalRepeating(plugin, this::profiledTickAll, 1L, interval);
    }

    private void profiledTickAll() {
        long start = profiler != null ? System.nanoTime() : 0L;
        try {
            tickAll();
        } finally {
            if (profiler != null) {
                profiler.recordNanos("ProjectileEngine", System.nanoTime() - start);
            }
        }
    }

    private void tickAll() {
        if (active.isEmpty()) {
            if (tickTask != null) {
                tickTask.cancel();
                tickTask = null;
            }
            return;
        }

        Iterator<ActiveProjectile> it = active.iterator();
        while (it.hasNext()) {
            ActiveProjectile proj = it.next();
            boolean alive = stepProjectile(proj);
            if (!alive) {
                fireLocationCallback(proj, proj.config.onEndSkill(), proj.position, null);
                it.remove();
            }
        }
    }

    private boolean stepProjectile(ActiveProjectile proj) {
        proj.ticksAlive++;
        World world = proj.position.getWorld();
        if (world == null || !world.isChunkLoaded(proj.position.getBlockX() >> 4, proj.position.getBlockZ() >> 4)) {
            return false;
        }
        if (proj.ticksAlive > proj.config.maxLifetimeTicks() || proj.distanceTraveled >= proj.config.maxRange()) {
            return false;
        }
        if (shouldStopAtLocation(proj.config.stopConditions(), proj.position, conditionEvaluator)) {
            return false;
        }

        // Apply homing steering
        if (proj.config.homing()) {
            updateHomingTarget(proj, world);
            if (proj.homingTarget != null && proj.homingTarget.isValid() && !proj.homingTarget.isDead()) {
                Location targetLoc = proj.homingTarget instanceof LivingEntity le
                        ? le.getEyeLocation()
                        : proj.homingTarget.getLocation();
                proj.velocity = BouncePhysics.steerHoming(
                        proj.velocity, proj.position.toVector(), targetLoc.toVector(), proj.config.homingStrength()
                );
            }
        }

        // Gravity
        if (proj.config.gravity() != 0.0) {
            proj.velocity.setY(proj.velocity.getY() - proj.config.gravity());
        }

        double stepLen = proj.velocity.length();
        if (stepLen < 1e-4) {
            return false;
        }

        // Sub-step along segment to avoid tunneling through thin walls or entities
        int subSteps = Math.max(1, (int) Math.ceil(stepLen / 0.35));
        Vector subDelta = proj.velocity.clone().multiply(1.0 / subSteps);

        for (int s = 0; s < subSteps; s++) {
            Location prev = proj.position.clone();
            proj.position.add(subDelta);
            proj.distanceTraveled += subDelta.length();

            // Block collision check (honors blockConditions when configured)
            Block block = proj.position.getBlock();
            if (proj.config.stopAtBlock() && block.getType().isSolid()
                    && shouldCollideWithBlock(proj.config.blockConditions(), block.getLocation(), conditionEvaluator)) {
                if (proj.config.hugSurface() && !block.getRelative(0, 1, 0).getType().isSolid()) {
                    proj.position.setY(block.getY() + 1.05);
                    if (proj.velocity.getY() < 0.0) {
                        proj.velocity.setY(0.0);
                    }
                } else if (proj.remainingBounces > 0) {
                    Vector center = new Vector(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
                    Vector normal = BouncePhysics.inferBlockNormal(prev.toVector(), center);
                    proj.velocity = BouncePhysics.reflect(
                            proj.velocity, normal, proj.config.restitution(), proj.config.velocityRetention()
                    );
                    proj.position.setX(prev.getX());
                    proj.position.setY(prev.getY());
                    proj.position.setZ(prev.getZ());
                    proj.remainingBounces--;
                    fireLocationCallback(proj, proj.config.onBounceSkill(), proj.position, null);
                    if (proj.velocity.lengthSquared() < 1e-4) {
                        return false;
                    }
                    break;
                } else {
                    fireLocationCallback(proj, proj.config.onHitBlockSkill(), proj.position, null);
                    return false;
                }
            }

            // Entity collision check
            double r = proj.config.hitRadius();
            for (Entity candidate : world.getNearbyEntities(proj.position, r, r, r)) {
                if (!canHitEntity(candidate, proj.casterId, proj.initialTargetId, proj.config)) continue;
                Integer lastHit = proj.lastHitTickByEntity.get(candidate.getUniqueId());
                if (lastHit != null && (proj.ticksAlive - lastHit) < proj.config.immuneDelayTicks()) continue;
                if (!passesHitConditions(proj, candidate)) continue;

                proj.lastHitTickByEntity.put(candidate.getUniqueId(), proj.ticksAlive);
                handleEntityHit(proj, candidate);

                if (proj.config.bounceEntities() && proj.remainingBounces > 0) {
                    Vector normal = prev.toVector().subtract(candidate.getLocation().toVector());
                    if (normal.lengthSquared() < 1e-6) normal = new Vector(0, 1, 0);
                    proj.velocity = BouncePhysics.reflect(
                            proj.velocity, normal, proj.config.restitution(), proj.config.velocityRetention()
                    );
                    proj.remainingBounces--;
                    fireLocationCallback(proj, proj.config.onBounceSkill(), proj.position, candidate);
                    if (proj.config.targetSwitch()) {
                        proj.homingTarget = null;
                    }
                    return true;
                }

                if (proj.remainingPierces > 0) {
                    proj.remainingPierces--;
                    if (proj.config.targetSwitch()) {
                        proj.homingTarget = null;
                    }
                } else {
                    return false;
                }
            }
        }

        if (proj.config.trailParticle() != null) {
            dev.mythicexpansion.core.compat.SafeParticleSpawner.spawn(world, proj.config.trailParticle(), proj.position, 1, 0, 0, 0, 0);
        }
        if (proj.config.onTickSkill() != null && !proj.config.onTickSkill().isBlank()) {
            fireLocationCallback(proj, proj.config.onTickSkill(), proj.position, null);
        }
        return true;
    }

    private void updateHomingTarget(ActiveProjectile proj, World world) {
        if (proj.homingTarget != null && proj.homingTarget.isValid() && !proj.homingTarget.isDead()
                && !proj.lastHitTickByEntity.containsKey(proj.homingTarget.getUniqueId())) {
            return;
        }
        if (!proj.config.targetSwitch() && proj.homingTarget != null) {
            return;
        }
        double r = Math.max(1.0, proj.config.homingRadius());
        Entity best = null;
        double bestDistSq = r * r;
        for (Entity candidate : world.getNearbyEntities(proj.position, r, r, r)) {
            if (!canHitEntity(candidate, proj.casterId, proj.initialTargetId, proj.config)) continue;
            if (proj.lastHitTickByEntity.containsKey(candidate.getUniqueId())) continue;
            if (!passesHitConditions(proj, candidate)) continue;
            double dSq = candidate.getLocation().distanceSquared(proj.position);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                best = candidate;
            }
        }
        proj.homingTarget = best;
    }

    private boolean passesHitConditions(ActiveProjectile proj, Entity candidate) {
        AbstractEntity abs = BukkitAdapter.adapt(candidate);
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(proj.originMeta, abs);
        var evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                candidate,
                proj.originLocation,
                ctx,
                e -> MythicBukkit.inst().getMobManager().isMythicMob(e)
        );
        return conditionEvaluator.testEntity(proj.config.hitConditions(), evalCtx);
    }

    private void handleEntityHit(ActiveProjectile proj, Entity victim) {
        if (proj.config.damage() > 0.0 && victim instanceof LivingEntity living) {
            Entity attacker = proj.originMeta.getCaster() != null && proj.originMeta.getCaster().getEntity() != null
                    ? proj.originMeta.getCaster().getEntity().getBukkitEntity()
                    : null;
            String mobType = MythicBukkit.inst().getMobManager().getActiveMob(victim.getUniqueId())
                    .map(ActiveMob::getMobType)
                    .orElse(null);
            DamageCalculationRequest req = new DamageCalculationRequest(
                    proj.config.damage(), proj.config.element(), 1.0, 0.0, damageEngine.getDefaultCritMultiplier(),
                    false, false, false,
                    proj.casterId, victim.getUniqueId(), "mxProjectile"
            );
            damageEngine.applyDamage(attacker, living, req, mobType);
        }
        fireLocationCallback(proj, proj.config.onHitSkill(), proj.position, victim);
    }

    private void fireLocationCallback(ActiveProjectile proj, String skillName, Location loc, Entity target) {
        if (skillName == null || skillName.isBlank()) {
            return;
        }
        AbstractEntity absTarget = target != null ? BukkitAdapter.adapt(target) : null;
        skillService.invokeSkill(
                skillName,
                proj.originMeta,
                absTarget,
                BukkitAdapter.adapt(loc),
                Map.of("bounces_left", String.valueOf(proj.remainingBounces)),
                true,
                null
        );
    }
}
