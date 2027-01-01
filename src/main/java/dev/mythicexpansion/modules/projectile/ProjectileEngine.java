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

import dev.mythicexpansion.core.integration.BetterModelBridge;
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

        BetterModelBridge.VfxHandle model;
        boolean hitAsTrigger;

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
    private BetterModelBridge models;

    public void setBetterModelBridge(BetterModelBridge models) {
        this.models = models;
    }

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
        return launch(data, start, direction, initialTarget, rawConfig, "", "");
    }

    public boolean launch(SkillMetadata data, Location start, Vector direction, Entity initialTarget,
                          ProjectileConfig rawConfig, String model, String animation) {
        return launch(data, start, direction, initialTarget, rawConfig, model, animation, false);
    }

    public boolean launch(SkillMetadata data, Location start, Vector direction, Entity initialTarget,
                          ProjectileConfig rawConfig, String model, String animation, boolean hitAsTrigger) {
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
                rawConfig.blockConditions(),
                Math.max(0.0, Math.min(180.0, rawConfig.maxTurnDegPerTick()))
        );
        Vector vel = direction.lengthSquared() < 1e-8
                ? new Vector(0, 0, clamped.velocity())
                : direction.clone().normalize().multiply(clamped.velocity());
        ActiveProjectile projectile = new ActiveProjectile(data, clamped, start, vel, initialTarget);
        projectile.hitAsTrigger = hitAsTrigger;
        if (models != null && models.isAvailable() && model != null && !model.isBlank()) {
            projectile.model = models.spawnVfx(new BetterModelBridge.VfxRequest(
                    model, animation, start.clone().setDirection(vel), null, clamped.maxLifetimeTicks(),
                    1.0f, false, -1, 0, 0, true, "SMOKE"));
        }
        active.add(projectile);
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
        for (var projectile : active) if (projectile.model != null) projectile.model.close();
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
            if (proj.model != null) {
                if (alive) proj.model.move(proj.position.clone().setDirection(proj.velocity));
                else proj.model.close();
            }
            if (!alive) {
                fireLocationCallback(proj, proj.config.onEndSkill(), proj.position, null);
                it.remove();
            }
        }
    }

    public record BlockSweepHit(Location hitLocation, Block block, Vector normal, double distance) {}

    /**
     * Steers {@code velocity} toward {@code targetPos} while preserving speed and clamping
     * the per-tick angular deflection to {@code maxTurnDegPerTick} when positive.
     */
    public static Vector steerWithTurnLimit(
            Vector velocity,
            Vector currentPos,
            Vector targetPos,
            double homingStrength,
            double maxTurnDegPerTick
    ) {
        if (velocity == null || currentPos == null || targetPos == null) {
            return velocity == null ? new Vector() : velocity.clone();
        }
        if (maxTurnDegPerTick <= 0.0) {
            return BouncePhysics.steerHoming(velocity, currentPos, targetPos, homingStrength);
        }
        double speed = velocity.length();
        if (speed < 1e-8 || homingStrength <= 0.0) {
            return velocity.clone();
        }
        Vector desiredDelta = targetPos.clone().subtract(currentPos);
        if (desiredDelta.lengthSquared() < 1e-8) {
            return velocity.clone();
        }
        Vector currentDir = velocity.clone().normalize();
        Vector desiredDir = desiredDelta.normalize();
        double dot = Math.max(-1.0, Math.min(1.0, currentDir.dot(desiredDir)));
        double angleRad = Math.acos(dot);
        if (angleRad < 1e-6) {
            return currentDir.multiply(speed);
        }
        double maxRad = Math.toRadians(Math.min(180.0, maxTurnDegPerTick));
        double stepRad = Math.min(maxRad, angleRad * Math.max(0.0, Math.min(1.0, homingStrength)));
        Vector axis = currentDir.clone().crossProduct(desiredDir);
        if (axis.lengthSquared() < 1e-10) {
            // Antiparallel 180-degree turn: pick an arbitrary perpendicular axis.
            Vector ref = Math.abs(currentDir.getY()) < 0.9 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
            axis = currentDir.clone().crossProduct(ref);
        }
        axis.normalize();
        // Rodrigues' rotation formula around unit axis by stepRad
        double cos = Math.cos(stepRad);
        double sin = Math.sin(stepRad);
        Vector rotated = currentDir.clone().multiply(cos)
                .add(axis.clone().crossProduct(currentDir).multiply(sin))
                .add(axis.clone().multiply(axis.dot(currentDir) * (1.0 - cos)));
        return rotated.normalize().multiply(speed);
    }

    /**
     * Exact 3D Amanatides-Woo DDA voxel sweep from {@code start} along {@code delta} returning
     * the first solid block satisfying {@code blockConditions}, or {@code null} when clear.
     */
    public static BlockSweepHit sweepFirstSolidBlock(
            World world,
            Location start,
            Vector delta,
            ProjectileConfig config,
            TargeterConditionEvaluator eval
    ) {
        if (world == null || start == null || delta == null || config == null || !config.stopAtBlock()) {
            return null;
        }
        double totalDist = delta.length();
        if (totalDist < 1e-8) {
            return null;
        }
        double dx = delta.getX() / totalDist;
        double dy = delta.getY() / totalDist;
        double dz = delta.getZ() / totalDist;

        int x = (int) Math.floor(start.getX());
        int y = (int) Math.floor(start.getY());
        int z = (int) Math.floor(start.getZ());

        int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
        int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
        int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;

        double tMaxX = stepX > 0 ? ((x + 1.0 - start.getX()) / dx)
                : (stepX < 0 ? ((x - start.getX()) / dx) : Double.POSITIVE_INFINITY);
        double tMaxY = stepY > 0 ? ((y + 1.0 - start.getY()) / dy)
                : (stepY < 0 ? ((y - start.getY()) / dy) : Double.POSITIVE_INFINITY);
        double tMaxZ = stepZ > 0 ? ((z + 1.0 - start.getZ()) / dz)
                : (stepZ < 0 ? ((z - start.getZ()) / dz) : Double.POSITIVE_INFINITY);

        double t = 0.0;
        Vector lastNormal = new Vector(0, 1, 0);
        int maxIterations = Math.max(4, (int) Math.ceil(totalDist) * 3 + 4);
        for (int i = 0; i < maxIterations && t <= totalDist + 1e-9; i++) {
            Block block = world.getBlockAt(x, y, z);
            if (block != null && block.getType().isSolid()
                    && shouldCollideWithBlock(config.blockConditions(), block.getLocation(), eval)) {
                double hitDist = Math.max(0.0, Math.min(totalDist, t));
                Location hitLoc = start.clone().add(dx * hitDist, dy * hitDist, dz * hitDist);
                return new BlockSweepHit(hitLoc, block, lastNormal.clone(), hitDist);
            }
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                t = tMaxX;
                tMaxX += tDeltaX;
                x += stepX;
                lastNormal = new Vector(-stepX, 0, 0);
            } else if (tMaxY <= tMaxZ) {
                t = tMaxY;
                tMaxY += tDeltaY;
                y += stepY;
                lastNormal = new Vector(0, -stepY, 0);
            } else {
                t = tMaxZ;
                tMaxZ += tDeltaZ;
                z += stepZ;
                lastNormal = new Vector(0, 0, -stepZ);
            }
        }
        return null;
    }

    private static double pointToSegmentDistance(Vector point, Vector segStart, Vector segEnd) {
        Vector ab = segEnd.clone().subtract(segStart);
        double lenSq = ab.lengthSquared();
        if (lenSq < 1e-12) {
            return point.distance(segStart);
        }
        double t = Math.max(0.0, Math.min(1.0, point.clone().subtract(segStart).dot(ab) / lenSq));
        Vector closest = segStart.clone().add(ab.multiply(t));
        return point.distance(closest);
    }

    private static double projectionAlongSegment(Vector point, Vector segStart, Vector segEnd) {
        Vector ab = segEnd.clone().subtract(segStart);
        double lenSq = ab.lengthSquared();
        if (lenSq < 1e-12) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, point.clone().subtract(segStart).dot(ab) / lenSq));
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

        // Apply homing steering with optional angular turn-rate limit
        if (proj.config.homing()) {
            updateHomingTarget(proj, world);
            if (proj.homingTarget != null && proj.homingTarget.isValid() && !proj.homingTarget.isDead()) {
                Location targetLoc = proj.homingTarget instanceof LivingEntity le
                        ? le.getEyeLocation()
                        : proj.homingTarget.getLocation();
                proj.velocity = steerWithTurnLimit(
                        proj.velocity, proj.position.toVector(), targetLoc.toVector(),
                        proj.config.homingStrength(), proj.config.maxTurnDegPerTick()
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

        Location start = proj.position.clone();
        Vector delta = proj.velocity.clone();

        // Continuous 3D DDA block sweep prevents high-speed thin-wall tunneling.
        BlockSweepHit blockHit = sweepFirstSolidBlock(world, start, delta, proj.config, conditionEvaluator);
        double effectiveLen = blockHit != null ? blockHit.distance() : stepLen;
        Vector segDir = delta.clone().multiply(1.0 / stepLen);
        Location segEnd = start.clone().add(segDir.clone().multiply(effectiveLen));

        // Gather candidates across the clipped segment only (never past a solid wall).
        double r = proj.config.hitRadius();
        Location mid = start.clone().add(segDir.clone().multiply(effectiveLen * 0.5));
        double searchR = (effectiveLen * 0.5) + r + 1.0;
        List<Entity> candidates = new ArrayList<>();
        for (Entity c : world.getNearbyEntities(mid, searchR, searchR, searchR)) {
            if (!canHitEntity(c, proj.casterId, proj.initialTargetId, proj.config)) continue;
            if (c.getWorld() == null || !world.equals(c.getWorld())) continue;
            candidates.add(c);
        }
        Vector startVec = start.toVector();
        Vector endVec = segEnd.toVector();
        candidates.sort((a, b) -> Double.compare(
                projectionAlongSegment(a.getLocation().toVector(), startVec, endVec),
                projectionAlongSegment(b.getLocation().toVector(), startVec, endVec)
        ));

        Set<UUID> hitThisTick = new HashSet<>();
        int effectiveImmuneTicks = Math.max(1, proj.config.immuneDelayTicks());
        for (Entity candidate : candidates) {
            UUID cid = candidate.getUniqueId();
            if (hitThisTick.contains(cid)) continue;
            Integer lastHit = proj.lastHitTickByEntity.get(cid);
            if (lastHit != null && (proj.ticksAlive - lastHit) < effectiveImmuneTicks) continue;

            Location candCenter = candidate instanceof LivingEntity le
                    ? le.getLocation().clone().add(0.0, 0.9, 0.0)
                    : candidate.getLocation();
            if (pointToSegmentDistance(candCenter.toVector(), startVec, endVec) > r + 0.35) {
                continue;
            }
            if (!passesHitConditions(proj, candidate)) continue;

            hitThisTick.add(cid);
            proj.lastHitTickByEntity.put(cid, proj.ticksAlive);
            double tHit = projectionAlongSegment(candCenter.toVector(), startVec, endVec);
            Location impactLoc = start.clone().add(segDir.clone().multiply(effectiveLen * tHit));
            proj.position.setX(impactLoc.getX());
            proj.position.setY(impactLoc.getY());
            proj.position.setZ(impactLoc.getZ());
            proj.distanceTraveled += effectiveLen * tHit;
            handleEntityHit(proj, candidate);

            if (proj.config.bounceEntities() && proj.remainingBounces > 0) {
                Vector normal = startVec.clone().subtract(candidate.getLocation().toVector());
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

        // Advance to block impact point or end of segment.
        if (blockHit != null) {
            Block block = blockHit.block();
            proj.distanceTraveled += blockHit.distance();
            if (proj.config.hugSurface() && !block.getRelative(0, 1, 0).getType().isSolid()) {
                proj.position.setX(segEnd.getX());
                proj.position.setY(block.getY() + 1.05);
                proj.position.setZ(segEnd.getZ());
                if (proj.velocity.getY() < 0.0) {
                    proj.velocity.setY(0.0);
                }
            } else if (proj.remainingBounces > 0) {
                double backoff = Math.min(blockHit.distance(), 0.05);
                Location bouncePos = blockHit.hitLocation().clone().add(blockHit.normal().clone().multiply(backoff));
                proj.position.setX(bouncePos.getX());
                proj.position.setY(bouncePos.getY());
                proj.position.setZ(bouncePos.getZ());
                proj.velocity = BouncePhysics.reflect(
                        proj.velocity, blockHit.normal(), proj.config.restitution(), proj.config.velocityRetention()
                );
                proj.remainingBounces--;
                fireLocationCallback(proj, proj.config.onBounceSkill(), proj.position, null);
                if (proj.velocity.lengthSquared() < 1e-4) {
                    return false;
                }
                return true;
            } else {
                proj.position.setX(blockHit.hitLocation().getX());
                proj.position.setY(blockHit.hitLocation().getY());
                proj.position.setZ(blockHit.hitLocation().getZ());
                fireLocationCallback(proj, proj.config.onHitBlockSkill(), proj.position, null);
                return false;
            }
        } else {
            proj.position.setX(segEnd.getX());
            proj.position.setY(segEnd.getY());
            proj.position.setZ(segEnd.getZ());
            proj.distanceTraveled += effectiveLen;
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
        if (proj.homingTarget != null) {
            boolean sameWorld = proj.homingTarget.getWorld() != null && world.equals(proj.homingTarget.getWorld());
            boolean alive = proj.homingTarget.isValid() && !proj.homingTarget.isDead();
            boolean visited = proj.lastHitTickByEntity.containsKey(proj.homingTarget.getUniqueId());
            if (sameWorld && alive && !visited) {
                return;
            }
            proj.homingTarget = null;
            if (!proj.config.targetSwitch()) {
                return;
            }
        }
        double r = Math.max(1.0, proj.config.homingRadius());
        Entity best = null;
        double bestDistSq = r * r;
        for (Entity candidate : world.getNearbyEntities(proj.position, r, r, r)) {
            if (!canHitEntity(candidate, proj.casterId, proj.initialTargetId, proj.config)) continue;
            if (candidate.getWorld() == null || !world.equals(candidate.getWorld())) continue;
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
        if (proj.config.hitConditions() == null || conditionEvaluator == null) {
            return true;
        }
        AbstractEntity abs = BukkitAdapter.adapt(candidate);
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(proj.originMeta, abs);
        var evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                candidate,
                proj.originLocation,
                ctx,
                e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager() != null
                        && MythicBukkit.inst().getMobManager().isMythicMob(e)
        );
        return conditionEvaluator.testEntity(proj.config.hitConditions(), evalCtx);
    }

    private void handleEntityHit(ActiveProjectile proj, Entity victim) {
        if (proj.config.damage() > 0.0 && victim instanceof LivingEntity living) {
            Entity attacker = proj.originMeta.getCaster() != null && proj.originMeta.getCaster().getEntity() != null
                    ? proj.originMeta.getCaster().getEntity().getBukkitEntity()
                    : null;
            String mobType = (MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager() != null)
                    ? MythicBukkit.inst().getMobManager().getActiveMob(victim.getUniqueId())
                            .map(ActiveMob::getMobType)
                            .orElse(null)
                    : null;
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
        // A ricochet may hit an entity outside the caster's line of sight.
        SkillMetadata callback = proj.originMeta;
        if (proj.hitAsTrigger && absTarget != null) {
            callback = proj.originMeta.deepCloneNoTargets();
            callback.setTrigger(absTarget);
            callback.setOrigin(BukkitAdapter.adapt(loc));
        }
        skillService.invokeSkill(
                skillName,
                callback,
                absTarget,
                BukkitAdapter.adapt(loc),
                Map.of("bounces_left", String.valueOf(proj.remainingBounces)),
                true,
                null
        );
    }
}
