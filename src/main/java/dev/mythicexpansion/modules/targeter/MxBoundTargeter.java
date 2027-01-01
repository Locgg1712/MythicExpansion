package dev.mythicexpansion.modules.targeter;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.IEntityTargeter;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Geometric bounds entity targeter ({@code @mxBound} / {@code @mxBounds}) supporting
 * cuboid, sphere, and cylinder shapes with inclusive boundary semantics, world-mismatch
 * guards, explicit corner coordinates ({@code x1/y1/z1}, {@code x2/y2/z2}), and inline
 * target conditions (aligned with MythicMobs 5.14.0 Sections 4.5 & 4.7).
 */
public final class MxBoundTargeter implements IEntityTargeter {

    public enum BoundShape {
        CUBOID,
        SPHERE,
        CYLINDER;

        public static BoundShape parse(String raw) {
            if (raw == null || raw.isBlank()) return CUBOID;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "SPHERE", "BALL" -> SPHERE;
                case "CYLINDER", "CYL" -> CYLINDER;
                default -> CUBOID;
            };
        }
    }

    public record BoundVolume(
            BoundShape shape,
            String worldName,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            double centerX, double centerY, double centerZ,
            double radius,
            double halfHeight
    ) {
        public static BoundVolume cuboid(String worldName, double x1, double y1, double z1, double x2, double y2, double z2) {
            double mnX = Math.min(x1, x2), mxX = Math.max(x1, x2);
            double mnY = Math.min(y1, y2), mxY = Math.max(y1, y2);
            double mnZ = Math.min(z1, z2), mxZ = Math.max(z1, z2);
            return new BoundVolume(
                    BoundShape.CUBOID, worldName,
                    mnX, mnY, mnZ, mxX, mxY, mxZ,
                    (mnX + mxX) * 0.5, (mnY + mxY) * 0.5, (mnZ + mxZ) * 0.5,
                    0.0, (mxY - mnY) * 0.5
            );
        }

        public static BoundVolume sphere(String worldName, double cx, double cy, double cz, double radius) {
            double r = Math.max(0.0, radius);
            return new BoundVolume(
                    BoundShape.SPHERE, worldName,
                    cx - r, cy - r, cz - r, cx + r, cy + r, cz + r,
                    cx, cy, cz, r, r
            );
        }

        public static BoundVolume cylinder(String worldName, double cx, double cy, double cz, double radius, double halfHeight) {
            double r = Math.max(0.0, radius);
            double hh = Math.max(0.0, halfHeight);
            return new BoundVolume(
                    BoundShape.CYLINDER, worldName,
                    cx - r, cy - hh, cz - r, cx + r, cy + hh, cz + r,
                    cx, cy, cz, r, hh
            );
        }

        /**
         * Inclusive geometric containment test with world-mismatch protection.
         */
        public boolean contains(String candidateWorld, double x, double y, double z) {
            if (worldName != null && !worldName.isBlank()
                    && candidateWorld != null && !candidateWorld.isBlank()
                    && !worldName.equalsIgnoreCase(candidateWorld)) {
                return false;
            }
            return switch (shape) {
                case CUBOID -> x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
                case SPHERE -> {
                    double dx = x - centerX;
                    double dy = y - centerY;
                    double dz = z - centerZ;
                    yield (dx * dx + dy * dy + dz * dz) <= (radius * radius) + 1e-9;
                }
                case CYLINDER -> {
                    double dx = x - centerX;
                    double dz = z - centerZ;
                    yield Math.abs(y - centerY) <= halfHeight + 1e-9
                            && (dx * dx + dz * dz) <= (radius * radius) + 1e-9;
                }
            };
        }
    }

    private final Plugin plugin;
    private final SchedulerAdapter schedulerAdapter;
    private final TargeterConditionEvaluator evaluator;
    private final VariableResolver variableResolver;
    private final BoundShape shape;
    private final String x1Expr, y1Expr, z1Expr;
    private final String x2Expr, y2Expr, z2Expr;
    private final boolean hasExplicitCorners;
    private final String radiusExpr;
    private final String heightExpr;
    private final ConditionExpressionParser.ConditionNode conditionTree;
    private final int limit;
    private final boolean includeCaster;

    public MxBoundTargeter(
            TargeterConditionEvaluator evaluator,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this(null, new SchedulerAdapter(), evaluator, variableResolver, config);
    }

    public MxBoundTargeter(
            Plugin plugin,
            SchedulerAdapter schedulerAdapter,
            TargeterConditionEvaluator evaluator,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this.plugin = plugin;
        this.schedulerAdapter = schedulerAdapter != null ? schedulerAdapter : new SchedulerAdapter();
        this.evaluator = evaluator;
        this.variableResolver = variableResolver;
        this.shape = BoundShape.parse(config.getString(new String[]{"shape", "type", "s"}, "cuboid"));
        this.x1Expr = config.getString(new String[]{"x1"}, "");
        this.y1Expr = config.getString(new String[]{"y1"}, "");
        this.z1Expr = config.getString(new String[]{"z1"}, "");
        this.x2Expr = config.getString(new String[]{"x2"}, "");
        this.y2Expr = config.getString(new String[]{"y2"}, "");
        this.z2Expr = config.getString(new String[]{"z2"}, "");
        this.hasExplicitCorners = !x1Expr.isBlank() && !x2Expr.isBlank() && !z1Expr.isBlank() && !z2Expr.isBlank();
        this.radiusExpr = config.getString(new String[]{"radius", "r"}, "8");
        this.heightExpr = config.getString(new String[]{"height", "h", "dy"}, "8");
        this.conditionTree = ConditionExpressionParser.parse(config.getString(new String[]{"conditions", "cond", "c"}, ""));
        this.limit = Math.max(1, Math.min(256, config.getInteger(new String[]{"limit", "max"}, 64)));
        this.includeCaster = config.getBoolean(new String[]{"includeCaster", "self"}, false);
    }

    @Override
    public Collection<AbstractEntity> getEntities(SkillMetadata data) {
        if (data == null) {
            return List.of();
        }
        Location origin = resolveTargetOrigin(data);
        World world = origin != null ? origin.getWorld() : null;
        if (world == null) {
            return List.of();
        }

        VariableContext baseCtx = MythicMobsContextBuilder.fromSkillMetadata(data, null);
        BoundVolume volume = buildVolume(origin, world.getName(), baseCtx);

        double dx = Math.min(128.0, Math.max(0.5, (volume.maxX() - volume.minX()) * 0.5));
        double dy = Math.min(128.0, Math.max(0.5, (volume.maxY() - volume.minY()) * 0.5));
        double dz = Math.min(128.0, Math.max(0.5, (volume.maxZ() - volume.minZ()) * 0.5));
        Location center = new Location(world, volume.centerX(), volume.centerY(), volume.centerZ());

        UUID casterId = data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getUniqueId()
                : null;

        return schedulerAdapter.callAtLocationSync(
                plugin,
                center,
                () -> collectEntities(data, origin, world, volume, center, dx, dy, dz, casterId),
                List.of()
        );
    }

    private Location resolveTargetOrigin(SkillMetadata data) {
        boolean customOrigin = Boolean.TRUE.equals(
                data.getMetadata(Boolean.class, MythicMobsContextBuilder.CUSTOM_ORIGIN_SET_KEY).orElse(Boolean.FALSE)
        );
        if (customOrigin && data.getOrigin() != null) {
            return MythicMobsContextBuilder.adaptLocation(data.getOrigin());
        }
        if (data.getCaster() != null && data.getCaster().getEntity() != null) {
            Entity casterEntity = data.getCaster().getEntity().getBukkitEntity();
            if (casterEntity != null) {
                return casterEntity.getLocation();
            }
        }
        return MythicMobsContextBuilder.adaptLocation(data.getOrigin());
    }

    private Collection<AbstractEntity> collectEntities(
            SkillMetadata data,
            Location origin,
            World world,
            BoundVolume volume,
            Location center,
            double dx,
            double dy,
            double dz,
            UUID casterId
    ) {
        List<Entity> matched = new ArrayList<>();
        for (Entity candidate : world.getNearbyEntities(center, dx, dy, dz)) {
            if (!candidate.isValid() || candidate.isDead()) continue;
            if (!includeCaster && casterId != null && casterId.equals(candidate.getUniqueId())) continue;
            Location loc = candidate.getLocation();
            if (!volume.contains(loc.getWorld() != null ? loc.getWorld().getName() : null, loc.getX(), loc.getY(), loc.getZ())) {
                continue;
            }
            AbstractEntity abs = BukkitAdapter.adapt(candidate);
            VariableContext entityCtx = MythicMobsContextBuilder.fromSkillMetadata(data, abs);
            var evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                    candidate, origin, entityCtx,
                    e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e)
            );
            if (evaluator.testEntity(conditionTree, evalCtx)) {
                matched.add(candidate);
            }
        }

        matched.sort(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(origin)));
        List<AbstractEntity> results = new ArrayList<>(Math.min(limit, matched.size()));
        for (int i = 0; i < matched.size() && i < limit; i++) {
            results.add(BukkitAdapter.adapt(matched.get(i)));
        }
        return results;
    }

    private BoundVolume buildVolume(Location origin, String worldName, VariableContext ctx) {
        double radius = Math.max(0.5, Math.min(128.0, variableResolver.resolveDouble(radiusExpr, ctx, 8.0)));
        double height = Math.max(0.5, Math.min(128.0, variableResolver.resolveDouble(heightExpr, ctx, 8.0)));
        return switch (shape) {
            case SPHERE -> BoundVolume.sphere(worldName, origin.getX(), origin.getY(), origin.getZ(), radius);
            case CYLINDER -> BoundVolume.cylinder(worldName, origin.getX(), origin.getY(), origin.getZ(), radius, height * 0.5);
            case CUBOID -> {
                if (hasExplicitCorners) {
                    double x1 = variableResolver.resolveDouble(x1Expr, ctx, origin.getX() - radius);
                    double y1 = y1Expr.isBlank() ? origin.getY() - height * 0.5 : variableResolver.resolveDouble(y1Expr, ctx, origin.getY() - height * 0.5);
                    double z1 = variableResolver.resolveDouble(z1Expr, ctx, origin.getZ() - radius);
                    double x2 = variableResolver.resolveDouble(x2Expr, ctx, origin.getX() + radius);
                    double y2 = y2Expr.isBlank() ? origin.getY() + height * 0.5 : variableResolver.resolveDouble(y2Expr, ctx, origin.getY() + height * 0.5);
                    double z2 = variableResolver.resolveDouble(z2Expr, ctx, origin.getZ() + radius);
                    yield BoundVolume.cuboid(worldName, x1, y1, z1, x2, y2, z2);
                }
                yield BoundVolume.cuboid(
                        worldName,
                        origin.getX() - radius, origin.getY() - height * 0.5, origin.getZ() - radius,
                        origin.getX() + radius, origin.getY() + height * 0.5, origin.getZ() + radius
                );
            }
        };
    }
}
