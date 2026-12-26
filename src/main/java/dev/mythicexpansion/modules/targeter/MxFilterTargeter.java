package dev.mythicexpansion.modules.targeter;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.IEntityTargeter;
import io.lumine.mythic.api.skills.targeters.ILocationTargeter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.SkillTargeter;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Generic inline-condition wrapper targeter ({@code @mxFilter}, aliases: {@code @mxTargetFilter},
 * {@code @mxFilterTarget}). Wraps ANY built-in MythicMobs Free targeter (e.g. {@code @PIR}, {@code @Cone},
 * {@code @Line}, {@code @Ring}, {@code @NearestPlayer}, {@code @ThreatTable}) with inline boolean conditions,
 * sorting, limits, {@code fallback=} chaining, and {@code sudoParent}/{@code sudoOwner}/{@code sudoTrigger} scopes.
 */
public final class MxFilterTargeter implements IEntityTargeter, ILocationTargeter {

    private final org.bukkit.plugin.Plugin plugin;
    private final dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter;
    private final TargeterConditionEvaluator evaluator;
    private final VariableResolver variableResolver;
    private final String primaryTargeter;
    private final String fallbackTargeter;
    private final ConditionExpressionParser.ConditionNode conditionNode;
    private final int limit;
    private final String sortMode;
    private final boolean sudoParent;
    private final boolean sudoOwner;
    private final boolean sudoTrigger;

    public MxFilterTargeter(
            TargeterConditionEvaluator evaluator,
            VariableResolver variableResolver,
            MythicLineConfig mlc
    ) {
        this(null, new dev.mythicexpansion.core.scheduler.SchedulerAdapter(), evaluator, variableResolver, mlc);
    }

    public MxFilterTargeter(
            org.bukkit.plugin.Plugin plugin,
            dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter,
            TargeterConditionEvaluator evaluator,
            VariableResolver variableResolver,
            MythicLineConfig mlc
    ) {
        this.plugin = plugin;
        this.schedulerAdapter = schedulerAdapter != null ? schedulerAdapter : new dev.mythicexpansion.core.scheduler.SchedulerAdapter();
        this.evaluator = evaluator;
        this.variableResolver = variableResolver;
        this.primaryTargeter = mlc.getString(new String[]{"targeter", "t", "source"}, "@self").trim();
        this.fallbackTargeter = mlc.getString(new String[]{"fallback", "fb"}, "").trim();
        String condRaw = mlc.getString(new String[]{"conditions", "cond", "c", "targetconditions"}, "true");
        this.conditionNode = (condRaw == null || condRaw.isBlank()) ? null : ConditionExpressionParser.parse(condRaw);
        this.limit = Math.max(0, mlc.getInteger(new String[]{"limit", "l", "max"}, 0));
        this.sortMode = mlc.getString(new String[]{"sort", "order"}, "nearest").trim().toLowerCase(Locale.ROOT);
        this.sudoParent = mlc.getBoolean(new String[]{"sudoParent", "parent", "asParent"}, false);
        this.sudoOwner = mlc.getBoolean(new String[]{"sudoOwner", "owner", "asOwner"}, false);
        this.sudoTrigger = mlc.getBoolean(new String[]{"sudoTrigger", "trigger", "asTrigger"}, false);
    }

    /**
     * Pure testable helper applying predicate filter, optional fallback supplier when empty, and limit cap.
     */
    public static <T> List<T> filterAndFallback(
            List<T> primary,
            Predicate<T> predicate,
            Supplier<List<T>> fallbackSupplier,
            int limit
    ) {
        return selectFilteredAndSorted(primary, predicate, null, fallbackSupplier, limit);
    }

    /**
     * Strict selection pipeline: filter independently per candidate -> sort matched candidates
     * -> invoke fallback if empty -> apply target limit.
     */
    public static <T> List<T> selectFilteredAndSorted(
            List<T> candidates,
            Predicate<T> filter,
            Comparator<T> sorter,
            Supplier<List<T>> fallbackSupplier,
            int limit
    ) {
        List<T> matched = new ArrayList<>();
        if (candidates != null) {
            for (T item : candidates) {
                if (filter == null || filter.test(item)) {
                    matched.add(item);
                }
            }
        }
        if (matched.isEmpty() && fallbackSupplier != null) {
            List<T> fb = fallbackSupplier.get();
            if (fb != null) {
                matched.addAll(fb);
            }
        }
        if (sorter != null && matched.size() > 1) {
            matched.sort(sorter);
        }
        if (limit > 0 && matched.size() > limit) {
            return List.copyOf(matched.subList(0, limit));
        }
        return List.copyOf(matched);
    }

    @Override
    public Collection<AbstractEntity> getEntities(SkillMetadata data) {
        if (data == null || primaryTargeter.isEmpty()) {
            return List.of();
        }
        SkillMetadata evalMeta = applySudoContext(data);
        Location origin = resolveOrigin(evalMeta);
        return schedulerAdapter.callAtLocationSync(
                plugin,
                origin,
                () -> {
                    List<AbstractEntity> primary = resolveRawEntities(evalMeta, primaryTargeter);
                    Comparator<AbstractEntity> sorter = entityComparator(origin);
                    return selectFilteredAndSorted(
                            primary,
                            ent -> passesEntityCondition(ent, origin, evalMeta),
                            sorter,
                            () -> fallbackTargeter.isEmpty() ? List.of() : resolveRawEntities(evalMeta, fallbackTargeter),
                            limit
                    );
                },
                List.of()
        );
    }

    @Override
    public Collection<AbstractLocation> getLocations(SkillMetadata data) {
        if (data == null || primaryTargeter.isEmpty()) {
            return List.of();
        }
        SkillMetadata evalMeta = applySudoContext(data);
        Location origin = resolveOrigin(evalMeta);
        List<AbstractLocation> primary = resolveRawLocations(evalMeta, primaryTargeter);
        return filterAndFallback(
                primary,
                loc -> passesLocationCondition(loc, origin, evalMeta),
                () -> fallbackTargeter.isEmpty() ? List.of() : resolveRawLocations(evalMeta, fallbackTargeter),
                limit
        );
    }

    private SkillMetadata applySudoContext(SkillMetadata data) {
        SkillMetadata cloned = data.deepClone();
        if (sudoTrigger && cloned.getTrigger() != null) {
            cloned.setOrigin(cloned.getTrigger().getLocation());
        }
        // sudoParent and sudoOwner resolve gracefully when caster exposes them via MythicMobs API
        if ((sudoParent || sudoOwner) && cloned.getCaster() != null) {
            try {
                var caster = cloned.getCaster();
                if (caster instanceof io.lumine.mythic.core.mobs.ActiveMob activeMob) {
                    if (sudoParent && activeMob.getParent().isPresent()) {
                        var parent = activeMob.getParent().get();
                        if (parent.getLocation() != null) cloned.setOrigin(parent.getLocation());
                    } else if (sudoOwner && activeMob.getOwner().isPresent()) {
                        var owner = activeMob.getOwner().get();
                        if (owner.getLocation() != null) cloned.setOrigin(owner.getLocation());
                    }
                }
            } catch (Throwable ignored) {
                // Keep original context if caster does not expose parent/owner
            }
        }
        return cloned;
    }

    private List<AbstractEntity> resolveRawEntities(SkillMetadata meta, String expr) {
        try {
            var sm = MythicBukkit.inst().getSkillManager();
            SkillTargeter targeter = sm.getTargeter(expr);
            if (targeter == null) return List.of();
            SkillMetadata processed = sm.processTargets(meta.deepClone(), targeter);
            if (processed == null || processed.getEntityTargets() == null) return List.of();
            return new ArrayList<>(processed.getEntityTargets());
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    private List<AbstractLocation> resolveRawLocations(SkillMetadata meta, String expr) {
        try {
            var sm = MythicBukkit.inst().getSkillManager();
            SkillTargeter targeter = sm.getTargeter(expr);
            if (targeter == null) return List.of();
            SkillMetadata processed = sm.processTargets(meta.deepClone(), targeter);
            if (processed == null || processed.getLocationTargets() == null) return List.of();
            return new ArrayList<>(processed.getLocationTargets());
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    private boolean passesEntityCondition(AbstractEntity entity, Location origin, SkillMetadata meta) {
        if (entity == null || conditionNode == null || evaluator == null) return entity != null;
        Entity bukkit = entity.getBukkitEntity();
        if (bukkit == null) return false;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(meta, entity);
        return evaluator.testEntity(conditionNode, new TargeterConditionEvaluator.EntityEvalContext(
                bukkit, origin != null ? origin : bukkit.getLocation(), ctx,
                e -> MythicBukkit.inst().getMobManager().isMythicMob(e)
        ));
    }

    private boolean passesLocationCondition(AbstractLocation absLoc, Location origin, SkillMetadata meta) {
        if (absLoc == null || conditionNode == null || evaluator == null) return absLoc != null;
        Location loc = MythicMobsContextBuilder.adaptLocation(absLoc);
        if (loc == null) return false;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(meta, null);
        return evaluator.testLocation(conditionNode, new TargeterConditionEvaluator.LocationEvalContext(
                loc, origin != null ? origin : loc, ctx
        ));
    }

    private Comparator<AbstractEntity> entityComparator(Location origin) {
        if (origin == null) return null;
        return switch (sortMode) {
            case "farthest", "furthest" -> Comparator.comparingDouble(
                    (AbstractEntity e) -> distSq(e, origin)).reversed();
            case "lowest_health", "lowhp" -> Comparator.comparingDouble(MxFilterTargeter::entityHealth);
            case "highest_health", "highhp" -> Comparator.comparingDouble(MxFilterTargeter::entityHealth).reversed();
            default -> Comparator.comparingDouble(e -> distSq(e, origin));
        };
    }

    private static double distSq(AbstractEntity e, Location origin) {
        if (e == null || e.getBukkitEntity() == null || origin.getWorld() == null) return Double.MAX_VALUE;
        Location l = e.getBukkitEntity().getLocation();
        if (l.getWorld() == null || !l.getWorld().equals(origin.getWorld())) return Double.MAX_VALUE;
        return l.distanceSquared(origin);
    }

    private static double entityHealth(AbstractEntity e) {
        if (e != null && e.getBukkitEntity() instanceof LivingEntity le) return le.getHealth();
        return Double.MAX_VALUE;
    }

    private static Location resolveOrigin(SkillMetadata meta) {
        if (meta.getOrigin() != null) {
            return MythicMobsContextBuilder.adaptLocation(meta.getOrigin());
        }
        if (meta.getCaster() != null && meta.getCaster().getEntity() != null) {
            return MythicMobsContextBuilder.adaptLocation(meta.getCaster().getEntity().getLocation());
        }
        return null;
    }
}
