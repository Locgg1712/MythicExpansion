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
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Spatial entity targeter ({@code @mxEntitiesInRadius} / {@code @mxFiltered})
 * with inline boolean conditions, sorting, target count limits, and sync/region thread safety.
 */
public final class MxFilteredEntityTargeter implements IEntityTargeter {

    private final Plugin plugin;
    private final SchedulerAdapter schedulerAdapter;
    private final TargeterConditionEvaluator evaluator;
    private final VariableResolver variableResolver;
    private final String radiusExpr;
    private final ConditionExpressionParser.ConditionNode conditionTree;
    private final int limit;
    private final String sort;
    private final boolean includeCaster;
    private final boolean atImpact;

    public MxFilteredEntityTargeter(
            TargeterConditionEvaluator evaluator,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this(null, new SchedulerAdapter(), evaluator, variableResolver, config);
    }

    public MxFilteredEntityTargeter(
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
        this.radiusExpr = config.getString(new String[]{"radius", "r"}, "16");
        String condRaw = config.getString(new String[]{"conditions", "cond", "c"}, "");
        this.conditionTree = ConditionExpressionParser.parse(condRaw);
        this.limit = Math.max(1, Math.min(256, config.getInteger(new String[]{"limit", "max"}, 64)));
        this.sort = config.getString(new String[]{"sort", "s"}, "nearest").toLowerCase(Locale.ROOT);
        this.atImpact = "impact".equalsIgnoreCase(config.getString(new String[]{"center"}, "origin"));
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
        double radius = Math.max(0.5, Math.min(128.0, variableResolver.resolveDouble(radiusExpr, baseCtx, 16.0)));
        double radiusSq = radius * radius;
        UUID casterId = data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getUniqueId()
                : null;

        return schedulerAdapter.callAtLocationSync(
                plugin,
                origin,
                () -> collectEntities(data, origin, world, radius, radiusSq, casterId),
                List.of()
        );
    }

    private Location resolveTargetOrigin(SkillMetadata data) {
        // Explicit impact centers must never fall back to the caster on a missed projectile.
        if (atImpact) {
            var targets = data.getLocationTargets();
            return targets == null || targets.isEmpty() ? null
                    : MythicMobsContextBuilder.adaptLocation(targets.iterator().next());
        }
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
            double radius,
            double radiusSq,
            UUID casterId
    ) {
        List<Entity> matched = new ArrayList<>();
        for (Entity candidate : world.getNearbyEntities(origin, radius, radius, radius)) {
            if (!candidate.isValid()) continue;
            if (!includeCaster && casterId != null && casterId.equals(candidate.getUniqueId())) continue;
            if (candidate.getLocation().distanceSquared(origin) > radiusSq) continue;

            AbstractEntity abs = BukkitAdapter.adapt(candidate);
            VariableContext entityCtx = MythicMobsContextBuilder.fromSkillMetadata(data, abs);
            TargeterConditionEvaluator.EntityEvalContext evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                    candidate,
                    origin,
                    entityCtx,
                    e -> MythicBukkit.inst().getMobManager().isMythicMob(e)
            );
            if (evaluator.testEntity(conditionTree, evalCtx)) {
                matched.add(candidate);
            }
        }

        sortEntities(matched, origin);

        List<AbstractEntity> results = new ArrayList<>(Math.min(limit, matched.size()));
        for (int i = 0; i < matched.size() && i < limit; i++) {
            results.add(BukkitAdapter.adapt(matched.get(i)));
        }
        return results;
    }

    private void sortEntities(List<Entity> entities, Location origin) {
        switch (sort) {
            case "nearest" -> entities.sort(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(origin)));
            case "farthest" -> entities.sort(Comparator.comparingDouble((Entity e) -> e.getLocation().distanceSquared(origin)).reversed());
            case "lowest_health" -> entities.sort(Comparator.comparingDouble(e -> e instanceof LivingEntity l ? l.getHealth() : Double.MAX_VALUE));
            case "highest_health" -> entities.sort(Comparator.comparingDouble((Entity e) -> e instanceof LivingEntity l ? l.getHealth() : -1.0).reversed());
            default -> {}
        }
    }
}
