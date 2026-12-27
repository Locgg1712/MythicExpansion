package dev.mythicexpansion.modules.raytrace;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.damage.DamageCalculationRequest;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.projectile.MxProjectileMechanic;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Raytrace engine and mechanics ({@code mxRaytrace}, {@code mxRaytraceTo}) supporting
 * directional and targeted raycasts, block & entity collision, ray width, penetration,
 * max targets, inline collision filters, particle beams, elemental damage, and callbacks.
 */
public final class RaytraceEngine {

    public enum FluidCollisionMode {
        NEVER,
        SOURCE_ONLY,
        ALWAYS;

        public static FluidCollisionMode parse(String raw) {
            if (raw == null || raw.isBlank()) return NEVER;
            return switch (raw.trim().toUpperCase(java.util.Locale.ROOT)) {
                case "SOURCE_ONLY", "SOURCE" -> SOURCE_ONLY;
                case "ALWAYS", "ALL", "TRUE" -> ALWAYS;
                default -> NEVER;
            };
        }
    }

    public record RaytraceConfig(
            double range,
            double rayWidth,
            double stepSize,
            boolean penetrate,
            int maxTargets,
            boolean stopOnBlock,
            boolean ignoreEntities,
            double damage,
            double headshotMultiplier,
            DamageElement element,
            Particle particle,
            ConditionExpressionParser.ConditionNode hitConditions,
            String onHitSkill,
            String onHeadshotSkill,
            String onBlockHitSkill,
            boolean ignorePassableBlocks,
            FluidCollisionMode fluidCollisionMode
    ) {
        public RaytraceConfig(
                double range,
                double rayWidth,
                double stepSize,
                boolean penetrate,
                int maxTargets,
                boolean stopOnBlock,
                boolean ignoreEntities,
                double damage,
                double headshotMultiplier,
                DamageElement element,
                Particle particle,
                ConditionExpressionParser.ConditionNode hitConditions,
                String onHitSkill,
                String onHeadshotSkill,
                String onBlockHitSkill
        ) {
            this(range, rayWidth, stepSize, penetrate, maxTargets, stopOnBlock, ignoreEntities,
                    damage, headshotMultiplier, element, particle, hitConditions,
                    onHitSkill, onHeadshotSkill, onBlockHitSkill, true, FluidCollisionMode.NEVER);
        }
    }

    public record RaytraceOutcome(
            List<Entity> hitEntities,
            Location blockHitLocation,
            Location endLocation,
            double distanceTraveled
    ) {}

    private volatile PluginConfig pluginConfig;
    private final DamageEngine damageEngine;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private org.bukkit.plugin.Plugin plugin;
    private dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter = new dev.mythicexpansion.core.scheduler.SchedulerAdapter();

    public RaytraceEngine(
            PluginConfig pluginConfig,
            DamageEngine damageEngine,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService
    ) {
        this.pluginConfig = pluginConfig;
        this.damageEngine = damageEngine;
        this.conditionEvaluator = conditionEvaluator;
        this.skillService = skillService;
    }

    public void setSchedulerAdapter(org.bukkit.plugin.Plugin plugin, dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter) {
        this.plugin = plugin;
        if (schedulerAdapter != null) {
            this.schedulerAdapter = schedulerAdapter;
        }
    }

    public void reload(PluginConfig newConfig) {
        this.pluginConfig = newConfig;
    }

    public RaytraceOutcome castRay(SkillMetadata data, Location origin, Vector direction, RaytraceConfig rawConfig) {
        if (origin == null || origin.getWorld() == null || direction == null || direction.lengthSquared() < 1e-8) {
            return new RaytraceOutcome(List.of(), null, origin, 0.0);
        }
        return schedulerAdapter.callAtLocationSync(
                plugin,
                origin,
                () -> executeRaytrace(data, origin, direction, rawConfig),
                new RaytraceOutcome(List.of(), null, origin, 0.0)
        );
    }

    public record RayEntityCandidate(UUID id, BoundingBox box, boolean validTarget) {}

    public record RayHit(UUID entityId, double distance, Vector hitPoint, boolean headshot) {}

    public record ContinuousRayResult(
            List<RayHit> hits,
            double blockHitDistance,
            Vector endPoint,
            double traveledDistance
    ) {}

    private record BlockTraceResult(
            Block hitBlock,
            double blockHitT,
            double effectiveRange,
            boolean hitUnloadedChunk
    ) {}

    private static Vector clampToBox(Vector p, BoundingBox box) {
        return new Vector(
                Math.clamp(p.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(p.getY(), box.getMinY(), box.getMaxY()),
                Math.clamp(p.getZ(), box.getMinZ(), box.getMaxZ())
        );
    }

    private static Vector resolveEntitySurfacePoint(
            Vector origin,
            Vector unitDir,
            Vector expandedHitPoint,
            BoundingBox entityBox
    ) {
        double realT = intersectRayAabb(origin, unitDir, entityBox, Double.POSITIVE_INFINITY);
        if (realT >= 0.0) {
            return origin.clone().add(unitDir.clone().multiply(realT));
        }
        return clampToBox(expandedHitPoint, entityBox);
    }

    /**
     * Pure continuous raycast solver separating range, width, penetration, and damage application.
     * Always resolves the nearest solid block impact first so walls strictly occlude entities behind them,
     * orders entity hits by ascending intersection distance {@code t}, and reports each entity at most once.
     */
    public static ContinuousRayResult traceContinuous(
            Vector origin,
            Vector direction,
            double range,
            double rayWidth,
            boolean penetrate,
            int maxTargets,
            List<RayEntityCandidate> candidates,
            List<BoundingBox> solidBlocks
    ) {
        java.util.function.Predicate<Vector> surfaceOccluded = null;
        if (origin != null && solidBlocks != null && !solidBlocks.isEmpty()) {
            surfaceOccluded = surfacePoint -> {
                Vector toSurface = surfacePoint.clone().subtract(origin);
                double dist = toSurface.length();
                if (dist <= 1e-6) {
                    return false;
                }
                Vector losDir = toSurface.multiply(1.0 / dist);
                for (BoundingBox blockBox : solidBlocks) {
                    if (blockBox == null) continue;
                    if (intersectRayAabb(origin, losDir, blockBox, dist - 1e-6) >= 0.0) {
                        return true;
                    }
                }
                return false;
            };
        }
        return traceContinuous(origin, direction, range, rayWidth, penetrate, maxTargets,
                candidates, solidBlocks, surfaceOccluded);
    }

    public static ContinuousRayResult traceContinuous(
            Vector origin,
            Vector direction,
            double range,
            double rayWidth,
            boolean penetrate,
            int maxTargets,
            List<RayEntityCandidate> candidates,
            List<BoundingBox> solidBlocks,
            java.util.function.Predicate<Vector> surfacePointOccluded
    ) {
        if (origin == null || direction == null || direction.lengthSquared() < 1e-12 || range <= 0.0) {
            return new ContinuousRayResult(List.of(), -1.0, origin != null ? origin.clone() : new Vector(), 0.0);
        }
        Vector unitDir = direction.clone().normalize();
        double width = Math.max(0.0, rayWidth);
        int cap = penetrate ? Math.max(1, maxTargets) : 1;

        double blockHitT = -1.0;
        if (solidBlocks != null) {
            for (BoundingBox blockBox : solidBlocks) {
                if (blockBox == null) continue;
                double t = intersectRayAabb(origin, unitDir, blockBox, range);
                if (t >= 0.0 && (blockHitT < 0.0 || t < blockHitT)) {
                    blockHitT = t;
                }
            }
        }
        double effectiveRange = blockHitT >= 0.0 ? blockHitT : range;

        List<RayHit> found = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        if (candidates != null) {
            for (RayEntityCandidate candidate : candidates) {
                if (candidate == null || !candidate.validTarget() || candidate.box() == null) continue;
                if (candidate.id() != null && !seen.add(candidate.id())) continue;
                BoundingBox expanded = width > 0.0 ? candidate.box().clone().expand(width) : candidate.box();
                double t = intersectRayAabb(origin, unitDir, expanded, effectiveRange);
                if (t >= 0.0 && t <= effectiveRange) {
                    Vector hitPoint = origin.clone().add(unitDir.clone().multiply(t));
                    if (surfacePointOccluded != null) {
                        Vector surfacePoint = resolveEntitySurfacePoint(origin, unitDir, hitPoint, candidate.box());
                        if (surfacePointOccluded.test(surfacePoint)) {
                            continue;
                        }
                    }
                    boolean headshot = isHeadshot(hitPoint.getY(), candidate.box());
                    found.add(new RayHit(candidate.id(), t, hitPoint, headshot));
                }
            }
        }
        found.sort(java.util.Comparator.comparingDouble(RayHit::distance));
        List<RayHit> limited = found.size() > cap ? List.copyOf(found.subList(0, cap)) : List.copyOf(found);
        double traveled = (!penetrate && !limited.isEmpty()) ? limited.get(0).distance() : effectiveRange;
        Vector endPoint = origin.clone().add(unitDir.clone().multiply(traveled));
        return new ContinuousRayResult(limited, blockHitT, endPoint, traveled);
    }

    private static BlockTraceResult traceFirstBlock(
            World world,
            Vector originVec,
            Vector unitDir,
            double maxDistance,
            RaytraceConfig rawConfig
    ) {
        if (maxDistance <= 0.0) {
            return new BlockTraceResult(null, -1.0, 0.0, false);
        }
        double effectiveRange = maxDistance;
        Block hitBlock = null;
        double blockHitT = -1.0;
        boolean hitUnloadedChunk = false;

        int bx = (int) Math.floor(originVec.getX());
        int by = (int) Math.floor(originVec.getY());
        int bz = (int) Math.floor(originVec.getZ());
        int stepX = unitDir.getX() > 0 ? 1 : (unitDir.getX() < 0 ? -1 : 0);
        int stepY = unitDir.getY() > 0 ? 1 : (unitDir.getY() < 0 ? -1 : 0);
        int stepZ = unitDir.getZ() > 0 ? 1 : (unitDir.getZ() < 0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / unitDir.getX()) : Double.POSITIVE_INFINITY;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / unitDir.getY()) : Double.POSITIVE_INFINITY;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / unitDir.getZ()) : Double.POSITIVE_INFINITY;

        double tMaxX = stepX > 0 ? ((bx + 1.0) - originVec.getX()) * tDeltaX
                : stepX < 0 ? (originVec.getX() - bx) * tDeltaX : Double.POSITIVE_INFINITY;
        double tMaxY = stepY > 0 ? ((by + 1.0) - originVec.getY()) * tDeltaY
                : stepY < 0 ? (originVec.getY() - by) * tDeltaY : Double.POSITIVE_INFINITY;
        double tMaxZ = stepZ > 0 ? ((bz + 1.0) - originVec.getZ()) * tDeltaZ
                : stepZ < 0 ? (originVec.getZ() - bz) * tDeltaZ : Double.POSITIVE_INFINITY;

        double entryT = 0.0;
        int maxVoxels = (int) Math.ceil(maxDistance * 3.0) + 4;
        for (int i = 0; i < maxVoxels && entryT <= maxDistance + 1e-9; i++) {
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)) {
                effectiveRange = Math.min(effectiveRange, entryT);
                hitUnloadedChunk = true;
                break;
            }
            if (rawConfig.stopOnBlock()) {
                Block block = world.getBlockAt(bx, by, bz);
                if (shouldCollideWithBlock(block, rawConfig)) {
                    BoundingBox blockBox = new BoundingBox(bx, by, bz, bx + 1.0, by + 1.0, bz + 1.0);
                    double exactT = intersectRayAabb(originVec, unitDir, blockBox, maxDistance);
                    blockHitT = exactT >= 0.0 ? exactT : Math.min(maxDistance, entryT);
                    hitBlock = block;
                    effectiveRange = blockHitT;
                    break;
                }
            }
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                entryT = tMaxX;
                tMaxX += tDeltaX;
                bx += stepX;
            } else if (tMaxY <= tMaxZ) {
                entryT = tMaxY;
                tMaxY += tDeltaY;
                by += stepY;
            } else {
                entryT = tMaxZ;
                tMaxZ += tDeltaZ;
                bz += stepZ;
            }
        }
        return new BlockTraceResult(hitBlock, blockHitT, effectiveRange, hitUnloadedChunk);
    }

    private RaytraceOutcome executeRaytrace(SkillMetadata data, Location origin, Vector direction, RaytraceConfig rawConfig) {
        World world = origin.getWorld();
        double range = Math.max(0.5, Math.min(rawConfig.range(), pluginConfig.getMaxRaytraceRangeLimit()));
        double particleStep = Math.max(0.1, rawConfig.stepSize() > 0 ? rawConfig.stepSize() : pluginConfig.getDefaultRaytraceStepSize());
        double width = Math.max(0.05, rawConfig.rayWidth());
        int maxTargets = Math.max(1, Math.min(rawConfig.maxTargets(), pluginConfig.getMaxRaytraceTargetsLimit()));
        if (!rawConfig.penetrate()) {
            maxTargets = 1;
        }

        Vector unitDir = direction.clone().normalize();
        Vector originVec = origin.toVector();

        // 1. Exact 3D voxel DDA traversal decoupled from visual particle stepSize.
        BlockTraceResult blockTrace = traceFirstBlock(world, originVec, unitDir, range, rawConfig);
        double effectiveRange = blockTrace.effectiveRange();
        Block hitBlock = blockTrace.hitBlock();
        double blockHitT = blockTrace.blockHitT();

        // 2. Collect unique entity candidates along [0, effectiveRange] and reuse traceContinuous.
        UUID casterId = data != null && data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getUniqueId()
                : null;
        Entity casterEntity = data != null && data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getBukkitEntity()
                : null;

        List<Entity> hitEntities = new ArrayList<>();
        double firstHitT = -1.0;

        if (!rawConfig.ignoreEntities()) {
            double queryRadius = Math.max(width + 2.0, 2.5);
            double sampleSpan = Math.max(1.0, queryRadius * 0.75);
            Map<UUID, Entity> candidateMap = new java.util.LinkedHashMap<>();
            List<RayEntityCandidate> candidates = new ArrayList<>();

            for (double d = 0.0; d <= effectiveRange + sampleSpan; d += sampleSpan) {
                double clampedD = Math.min(d, effectiveRange);
                Location sampleLoc = origin.clone().add(unitDir.clone().multiply(clampedD));
                if (!world.isChunkLoaded(sampleLoc.getBlockX() >> 4, sampleLoc.getBlockZ() >> 4)) {
                    break;
                }
                for (Entity candidate : world.getNearbyEntities(sampleLoc, queryRadius, queryRadius, queryRadius)) {
                    if (candidate == null || !candidate.isValid() || candidate.isDead()) continue;
                    UUID cid = candidate.getUniqueId();
                    if (casterId != null && casterId.equals(cid)) continue;
                    if (candidateMap.containsKey(cid)) continue;

                    if (conditionEvaluator != null && rawConfig.hitConditions() != null) {
                        AbstractEntity abs = BukkitAdapter.adapt(candidate);
                        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, abs);
                        var evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                                candidate, origin, ctx,
                                e -> MythicBukkit.inst().getMobManager().isMythicMob(e)
                        );
                        if (!conditionEvaluator.testEntity(rawConfig.hitConditions(), evalCtx)) {
                            continue;
                        }
                    }
                    candidateMap.put(cid, candidate);
                    candidates.add(new RayEntityCandidate(cid, candidate.getBoundingBox(), true));
                }
                if (clampedD >= effectiveRange) {
                    break;
                }
            }

            java.util.function.Predicate<Vector> surfaceOccluded = rawConfig.stopOnBlock()
                    ? surfacePoint -> {
                        Vector toSurface = surfacePoint.clone().subtract(originVec);
                        double dist = toSurface.length();
                        if (dist <= 1e-6) {
                            return false;
                        }
                        BlockTraceResult los = traceFirstBlock(
                                world, originVec, toSurface.multiply(1.0 / dist), dist - 1e-6, rawConfig
                        );
                        return los.hitBlock() != null || los.hitUnloadedChunk();
                    }
                    : null;

            ContinuousRayResult trace = traceContinuous(
                    originVec, unitDir, effectiveRange, width, rawConfig.penetrate(), maxTargets,
                    candidates, List.of(), surfaceOccluded
            );
            for (RayHit hit : trace.hits()) {
                Entity candidate = candidateMap.get(hit.entityId());
                if (candidate == null) continue;
                if (firstHitT < 0.0) {
                    firstHitT = hit.distance();
                }
                hitEntities.add(candidate);
                Location hitLoc = new Location(world, hit.hitPoint().getX(), hit.hitPoint().getY(), hit.hitPoint().getZ());

                if (rawConfig.damage() > 0.0 && damageEngine != null && candidate instanceof LivingEntity living) {
                    String mobType = null;
                    try {
                        mobType = MythicBukkit.inst().getMobManager().getActiveMob(candidate.getUniqueId())
                                .map(ActiveMob::getMobType)
                                .orElse(null);
                    } catch (Throwable ignored) {}
                    double effectiveMult = hit.headshot() ? Math.max(1.0, rawConfig.headshotMultiplier()) : 1.0;
                    DamageCalculationRequest req = new DamageCalculationRequest(
                            rawConfig.damage(), rawConfig.element(), effectiveMult, 0.0, damageEngine.getDefaultCritMultiplier(),
                            false, false, false, casterId, candidate.getUniqueId(), "mxRaytrace"
                    );
                    damageEngine.applyDamage(casterEntity, living, req, mobType);
                }

                if (skillService != null && data != null) {
                    AbstractEntity abs = BukkitAdapter.adapt(candidate);
                    if (hit.headshot() && rawConfig.onHeadshotSkill() != null && !rawConfig.onHeadshotSkill().isBlank()) {
                        skillService.invokeSkill(
                                rawConfig.onHeadshotSkill(), data, abs, BukkitAdapter.adapt(hitLoc),
                                Map.of("ray_distance", String.valueOf(hit.distance()), "headshot", "true"),
                                true, null
                        );
                    }
                    if (rawConfig.onHitSkill() != null && !rawConfig.onHitSkill().isBlank()) {
                        skillService.invokeSkill(
                                rawConfig.onHitSkill(), data, abs, BukkitAdapter.adapt(hitLoc),
                                Map.of("ray_distance", String.valueOf(hit.distance()),
                                        "ray_hit_index", String.valueOf(hitEntities.size()),
                                        "headshot", String.valueOf(hit.headshot())),
                                true, null
                        );
                    }
                }
            }
        }

        // 3. Final impact location and distance (never truncated by particleStep).
        double finalTraveled;
        Location blockHitLoc = null;
        if (!rawConfig.penetrate() && !hitEntities.isEmpty() && firstHitT >= 0.0) {
            finalTraveled = firstHitT;
        } else if (hitBlock != null && blockHitT >= 0.0) {
            finalTraveled = blockHitT;
            blockHitLoc = origin.clone().add(unitDir.clone().multiply(blockHitT));
            if (skillService != null && rawConfig.onBlockHitSkill() != null && !rawConfig.onBlockHitSkill().isBlank() && data != null) {
                skillService.invokeSkill(
                        rawConfig.onBlockHitSkill(), data, null, BukkitAdapter.adapt(blockHitLoc),
                        Map.of(
                                "ray_distance", String.valueOf(blockHitT),
                                "hit-block-type", hitBlock.getType() != null && hitBlock.getType().name() != null ? hitBlock.getType().name() : "UNKNOWN"
                        ), true, null
                );
            }
        } else {
            finalTraveled = effectiveRange;
        }

        // 4. Spawn visual particles along [0, finalTraveled] using particleStep strictly for rendering.
        if (rawConfig.particle() != null) {
            for (double d = 0.0; d <= finalTraveled + 1e-9; d += particleStep) {
                Location pLoc = origin.clone().add(unitDir.clone().multiply(Math.min(d, finalTraveled)));
                dev.mythicexpansion.core.compat.SafeParticleSpawner.spawn(world, rawConfig.particle(), pLoc, 1, 0, 0, 0, 0);
            }
        }

        Location endLoc = origin.clone().add(unitDir.clone().multiply(finalTraveled));
        return new RaytraceOutcome(List.copyOf(hitEntities), blockHitLoc, endLoc, finalTraveled);
    }

    /**
     * Pure helper determining whether a ray impact Y coordinate falls in the upper 25% headshot zone of an entity hitbox.
     */
    public static boolean isHeadshot(double impactY, BoundingBox entityBox) {
        if (entityBox == null || entityBox.getHeight() <= 1e-6) {
            return false;
        }
        double headThreshold = entityBox.getMinY() + (entityBox.getHeight() * 0.75);
        return impactY >= headThreshold;
    }

    /**
     * Pure geometric priority helper determining whether an entity hitbox is intersected
     * before a solid block box along the same ray (Section 3.4).
     */
    public static boolean isEntityBeforeBlock(
            Vector origin,
            Vector direction,
            BoundingBox entityBox,
            BoundingBox blockBox,
            double maxDistance
    ) {
        double entityT = entityBox != null ? intersectRayAabb(origin, direction, entityBox, maxDistance) : -1.0;
        if (entityT < 0.0) {
            return false;
        }
        double blockT = blockBox != null ? intersectRayAabb(origin, direction, blockBox, maxDistance) : -1.0;
        return blockT < 0.0 || entityT <= blockT + 1e-6;
    }

    /**
     * Pure geometric helper: slab-method ray-AABB intersection distance (or {@code -1.0} if no hit).
     */
    public static double intersectRayAabb(Vector origin, Vector direction, BoundingBox box, double maxDistance) {
        if (direction == null || direction.lengthSquared() < 1e-12) {
            return -1.0;
        }
        Vector dir = direction.clone().normalize();
        double tmin = 0.0;
        double tmax = maxDistance;

        double[] o = {origin.getX(), origin.getY(), origin.getZ()};
        double[] d = {dir.getX(), dir.getY(), dir.getZ()};
        double[] bmin = {box.getMinX(), box.getMinY(), box.getMinZ()};
        double[] bmax = {box.getMaxX(), box.getMaxY(), box.getMaxZ()};

        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(d[axis]) < 1e-12) {
                if (o[axis] < bmin[axis] || o[axis] > bmax[axis]) {
                    return -1.0;
                }
            } else {
                double invD = 1.0 / d[axis];
                double t1 = (bmin[axis] - o[axis]) * invD;
                double t2 = (bmax[axis] - o[axis]) * invD;
                if (t1 > t2) {
                    double tmp = t1;
                    t1 = t2;
                    t2 = tmp;
                }
                tmin = Math.max(tmin, t1);
                tmax = Math.min(tmax, t2);
                if (tmin > tmax) {
                    return -1.0;
                }
            }
        }
        return tmin >= 0.0 && tmin <= maxDistance ? tmin : -1.0;
    }

    public static boolean shouldCollideWithBlock(Block block, RaytraceConfig cfg) {
        if (block == null) return false;
        if (block.isLiquid()) {
            return switch (cfg.fluidCollisionMode()) {
                case NEVER -> false;
                case ALWAYS -> true;
                case SOURCE_ONLY -> {
                    var data = block.getBlockData();
                    if (data instanceof org.bukkit.block.data.Levelled levelled) {
                        yield levelled.getLevel() == 0;
                    }
                    yield true;
                }
            };
        }
        if (cfg.ignorePassableBlocks() && block.isPassable()) {
            return false;
        }
        return !block.getType().isAir() && (block.getType().isSolid() || !cfg.ignorePassableBlocks());
    }

    public static boolean rayPointInsideBox(Vector point, BoundingBox box) {
        return point.getX() >= box.getMinX() && point.getX() <= box.getMaxX()
                && point.getY() >= box.getMinY() && point.getY() <= box.getMaxY()
                && point.getZ() >= box.getMinZ() && point.getZ() <= box.getMaxZ();
    }

    /**
     * Directional / targeted raytrace mechanic ({@code mxRaytrace}, {@code mxRaytraceTo}).
     */
    public static final class MxRaytraceMechanic implements INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {

        @Override
        public io.lumine.mythic.api.skills.ThreadSafetyLevel getThreadSafetyLevel() {
            return io.lumine.mythic.api.skills.ThreadSafetyLevel.SYNC_ONLY;
        }

        private final RaytraceEngine engine;
        private final VariableResolver variableResolver;
        private final boolean towardTarget;
        private final String rangeExpr;
        private final double rayWidth;
        private final double stepSize;
        private final boolean penetrate;
        private final int maxTargets;
        private final boolean stopOnBlock;
        private final boolean ignoreEntities;
        private final boolean ignorePassableBlocks;
        private final FluidCollisionMode fluidCollisionMode;
        private final boolean fromOrigin;
        private final boolean useEyeDirection;
        private final double accuracy;
        private final double horizontalNoise;
        private final double verticalNoise;
        private final String startYOffsetExpr;
        private final String targetYOffsetExpr;
        private final String forwardOffsetExpr;
        private final String sideOffsetExpr;
        private final String damageExpr;
        private final double headshotMultiplier;
        private final String elementExpr;
        private final Particle particle;
        private final ConditionExpressionParser.ConditionNode hitConditions;
        private final String onHitSkill;
        private final String onHeadshotSkill;
        private final String onBlockHitSkill;

        public MxRaytraceMechanic(
                RaytraceEngine engine,
                VariableResolver variableResolver,
                MythicLineConfig config,
                boolean towardTarget
        ) {
            this.engine = engine;
            this.variableResolver = variableResolver;
            this.towardTarget = towardTarget;
            this.rangeExpr = config.getString(new String[]{"maxDistance", "distance", "range", "maxRange", "md", "r"}, "50");
            this.rayWidth = config.getDouble(new String[]{"rayWidth", "width", "rw", "w"}, 0.25);
            this.stepSize = config.getDouble(new String[]{"step", "stepSize", "s"}, 0.25);
            this.penetrate = config.getBoolean(new String[]{"penetrate", "pierce", "p"}, false);
            this.maxTargets = config.getInteger(new String[]{"maxTargets", "max", "mt"}, 1);
            this.stopOnBlock = config.getBoolean(new String[]{"stopOnBlock", "blockCollision"}, true);
            this.ignoreEntities = config.getBoolean(new String[]{"ignoreEntities", "ignoreEntity", "ie"}, false);
            this.ignorePassableBlocks = config.getBoolean(new String[]{"ignorePassableBlocks", "ignorePassable", "ip"}, true);
            this.fluidCollisionMode = FluidCollisionMode.parse(config.getString(new String[]{"fluidCollisionMode", "fcm"}, "NEVER"));
            this.fromOrigin = config.getBoolean(new String[]{"fromOrigin", "fo", "sourceIsOrigin"}, false);
            this.useEyeDirection = config.getBoolean(new String[]{"useEyeDirection", "uel"}, false);
            this.accuracy = config.getDouble(new String[]{"accuracy", "ac", "a"}, 1.0);
            this.horizontalNoise = config.getDouble(new String[]{"horizontalNoise", "hn"}, -1.0);
            this.verticalNoise = config.getDouble(new String[]{"verticalNoise", "vn"}, -1.0);
            this.startYOffsetExpr = config.getString(new String[]{"startYOffset", "syo", "ystartoffset", "ys"}, "0");
            this.targetYOffsetExpr = config.getString(new String[]{"targetYOffset", "tyo", "ytargetoffset", "ts"}, "0");
            this.forwardOffsetExpr = config.getString(new String[]{"forwardOffset", "startfoffset", "sfo"}, "0");
            this.sideOffsetExpr = config.getString(new String[]{"sideOffset", "startsoffset", "sso"}, "0");
            this.damageExpr = config.getString(new String[]{"damage", "amount", "d"}, "0");
            this.headshotMultiplier = config.getDouble(new String[]{"headshotMultiplier", "hsmultipler", "hsm"}, 1.0);
            this.elementExpr = config.getString(new String[]{"element", "type"}, "PHYSICAL");
            this.particle = MxProjectileMechanic.parseParticle(config.getString(new String[]{"particle"}, "FLAME"));
            this.hitConditions = ConditionExpressionParser.parse(
                    config.getString(new String[]{"raytraceConditions", "rconditions", "rcond", "rc", "conditions", "hitConditions", "cond"}, "isLiving")
            );
            this.onHitSkill = config.getString(new String[]{"entitySkill", "eskill", "es", "onHitSkill", "onhit", "oh"}, "");
            this.onHeadshotSkill = config.getString(new String[]{"headshotSkill", "hsskill", "hs"}, "");
            this.onBlockHitSkill = config.getString(new String[]{"locationSkill", "lskill", "ls", "onBlockHitSkill", "onblock", "ob"}, "");
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return run(data, null, null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            Location targetLoc = target != null ? BukkitAdapter.adapt(target.getLocation()) : null;
            if (target != null && target.getBukkitEntity() instanceof LivingEntity living) {
                targetLoc = living.getEyeLocation();
            }
            return run(data, target, targetLoc);
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
            return run(data, null, target != null ? BukkitAdapter.adapt(target) : null);
        }

        private SkillResult run(SkillMetadata data, AbstractEntity targetEntity, Location targetLoc) {
            Location start = MythicMobsContextBuilder.resolveExecutionStartLocation(data, fromOrigin && !useEyeDirection);
            if (start == null || start.getWorld() == null) {
                return SkillResult.INVALID_TARGET;
            }
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, targetEntity);

            double syo = variableResolver.resolveDouble(startYOffsetExpr, ctx, 0.0);
            double sfo = variableResolver.resolveDouble(forwardOffsetExpr, ctx, 0.0);
            double sso = variableResolver.resolveDouble(sideOffsetExpr, ctx, 0.0);
            if (syo != 0.0 || sfo != 0.0 || sso != 0.0) {
                var offsetSpec = new dev.mythicexpansion.core.context.OriginSpec(
                        dev.mythicexpansion.core.context.OriginSpec.OriginType.CURRENT,
                        null, 0, syo, 0, sfo, sso, 0, null, null
                );
                start = dev.mythicexpansion.core.context.OriginResolver.applyOffsets(start.clone(), offsetSpec);
            }

            Location adjustedTarget = targetLoc != null ? targetLoc.clone() : null;
            if (adjustedTarget != null) {
                double tyo = variableResolver.resolveDouble(targetYOffsetExpr, ctx, 0.0);
                if (tyo != 0.0) {
                    adjustedTarget.add(0, tyo, 0);
                }
            }

            Vector direction;
            double effectiveRange;
            double configuredRange = Math.max(0.5, variableResolver.resolveDouble(rangeExpr, ctx, 32.0));

            if (towardTarget && !useEyeDirection && adjustedTarget != null && start.getWorld().equals(adjustedTarget.getWorld())) {
                Vector delta = adjustedTarget.toVector().subtract(start.toVector());
                double dist = delta.length();
                if (dist < 1e-6) return SkillResult.INVALID_TARGET;
                direction = delta.normalize();
                effectiveRange = Math.min(configuredRange, dist + 0.5);
            } else {
                direction = start.getDirection();
                effectiveRange = configuredRange;
            }

            direction = dev.mythicexpansion.modules.projectile.BouncePhysics.applyAccuracyNoise(
                    direction,
                    accuracy,
                    horizontalNoise,
                    verticalNoise,
                    java.util.concurrent.ThreadLocalRandom.current().nextDouble(-1.0, 1.0),
                    java.util.concurrent.ThreadLocalRandom.current().nextDouble(-1.0, 1.0)
            );

            RaytraceConfig cfg = new RaytraceConfig(
                    effectiveRange,
                    rayWidth,
                    stepSize,
                    penetrate,
                    maxTargets,
                    stopOnBlock,
                    ignoreEntities,
                    Math.max(0.0, variableResolver.resolveDouble(damageExpr, ctx, 0.0)),
                    headshotMultiplier,
                    DamageElement.of(variableResolver.resolveString(elementExpr, ctx)),
                    particle,
                    hitConditions,
                    onHitSkill,
                    onHeadshotSkill,
                    onBlockHitSkill,
                    ignorePassableBlocks,
                    fluidCollisionMode
            );
            engine.castRay(data, start, direction, cfg);
            return SkillResult.SUCCESS;
        }
    }
}
