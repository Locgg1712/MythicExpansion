package dev.mythicexpansion.modules.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Paper-native {@link Goal} reproducing {@code nearestConditionalTarget} / {@code nearestIf}:
 * acquires valid combat targets using inline conditions, priority ordering, blacklists,
 * faction awareness, and configurable target switching.
 */
public final class NearestConditionalTargetGoal implements Goal<Mob> {

    public enum PriorityMode {
        NEAREST,
        LOWEST_HEALTH,
        HIGHEST_HEALTH,
        PLAYERS_FIRST;

        public static PriorityMode parse(String raw) {
            if (raw == null || raw.isBlank()) return NEAREST;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "LOWEST_HEALTH", "LOWESTHEALTH", "LOW_HP" -> LOWEST_HEALTH;
                case "HIGHEST_HEALTH", "HIGHESTHEALTH", "HIGH_HP" -> HIGHEST_HEALTH;
                case "PLAYERS_FIRST", "PLAYERSFIRST", "PLAYER" -> PLAYERS_FIRST;
                default -> NEAREST;
            };
        }
    }

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final double detectionRange;
    private final ConditionExpressionParser.ConditionNode conditions;
    private final PriorityMode priorityMode;
    private final boolean allowTargetSwitch;
    private final boolean ignoreSameFaction;
    private final Set<EntityType> blacklist;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private LivingEntity selectedTarget;
    private int tickCounter;

    public NearestConditionalTargetGoal(
            Plugin plugin,
            Mob mob,
            double detectionRange,
            ConditionExpressionParser.ConditionNode conditions,
            PriorityMode priorityMode,
            boolean allowTargetSwitch,
            boolean ignoreSameFaction,
            Set<EntityType> blacklist,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_nearest_conditional_target"));
        this.mob = mob;
        this.detectionRange = Math.max(1.0, detectionRange);
        this.conditions = conditions;
        this.priorityMode = priorityMode != null ? priorityMode : PriorityMode.NEAREST;
        this.allowTargetSwitch = allowTargetSwitch;
        this.ignoreSameFaction = ignoreSameFaction;
        this.blacklist = blacklist != null ? Set.copyOf(blacklist) : Set.of();
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    @Override
    public boolean shouldActivate() {
        if (!mob.isValid() || mob.isDead()) return false;
        if (!allowTargetSwitch && mob.getTarget() != null && mob.getTarget().isValid() && !mob.getTarget().isDead()) {
            return false;
        }
        selectedTarget = findBestTarget();
        return selectedTarget != null;
    }

    @Override
    public boolean shouldStayActive() {
        if (!mob.isValid() || mob.isDead()) return false;
        LivingEntity current = mob.getTarget();
        if (current == null || !current.isValid() || current.isDead()) {
            return false;
        }
        if (!mob.getWorld().equals(current.getWorld())) return false;
        return mob.getLocation().distanceSquared(current.getLocation()) <= (detectionRange * detectionRange * 1.44);
    }

    @Override
    public void start() {
        tickCounter = 0;
        if (selectedTarget != null) {
            mob.setTarget(selectedTarget);
        }
    }

    @Override
    public void stop() {
        selectedTarget = null;
    }

    @Override
    public void tick() {
        if (allowTargetSwitch && (++tickCounter % tickInterval) == 0) {
            LivingEntity better = findBestTarget();
            if (better != null && !better.equals(mob.getTarget())) {
                selectedTarget = better;
                mob.setTarget(better);
            }
        }
    }

    @Override
    public GoalKey<Mob> getKey() {
        return key;
    }

    @Override
    public EnumSet<GoalType> getTypes() {
        return EnumSet.of(GoalType.TARGET);
    }

    private LivingEntity findBestTarget() {
        Location origin = mob.getLocation();
        String selfFaction = getFaction(mob);
        Collection<Entity> nearby = mob.getWorld().getNearbyEntities(origin, detectionRange, detectionRange, detectionRange);
        return selectTarget(
                nearby,
                mob.getUniqueId(),
                origin,
                detectionRange,
                priorityMode,
                blacklist,
                ignoreSameFaction ? selfFaction : null,
                NearestConditionalTargetGoal::getFaction,
                candidate -> {
                    VariableContext varCtx = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.fromEntities(mob, candidate, origin);
                    var ctx = new TargeterConditionEvaluator.EntityEvalContext(
                            candidate, origin, varCtx,
                            e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e)
                    );
                    return evaluator.testEntity(conditions, ctx);
                }
        );
    }

    /**
     * Pure testable target selector honoring distance, blacklist, faction exclusion, condition predicate, and priority.
     */
    public static LivingEntity selectTarget(
            Collection<? extends Entity> candidates,
            java.util.UUID selfId,
            Location origin,
            double range,
            PriorityMode mode,
            Set<EntityType> blacklist,
            String excludedFaction,
            Function<Entity, String> factionLookup,
            Predicate<Entity> conditionPredicate
    ) {
        double rangeSq = range * range;
        Comparator<LivingEntity> comparator = switch (mode) {
            case LOWEST_HEALTH -> Comparator.comparingDouble(LivingEntity::getHealth)
                    .thenComparingDouble(e -> e.getLocation().toVector().distanceSquared(origin.toVector()));
            case HIGHEST_HEALTH -> Comparator.comparingDouble(LivingEntity::getHealth).reversed()
                    .thenComparingDouble(e -> e.getLocation().toVector().distanceSquared(origin.toVector()));
            case PLAYERS_FIRST -> Comparator.<LivingEntity, Integer>comparing(e -> e instanceof Player ? 0 : 1)
                    .thenComparingDouble(e -> e.getLocation().toVector().distanceSquared(origin.toVector()));
            case NEAREST -> Comparator.comparingDouble(e -> e.getLocation().toVector().distanceSquared(origin.toVector()));
        };

        return candidates.stream()
                .filter(e -> e instanceof LivingEntity)
                .map(e -> (LivingEntity) e)
                .filter(e -> e.isValid() && !e.isDead())
                .filter(e -> selfId == null || !selfId.equals(e.getUniqueId()))
                .filter(e -> blacklist == null || !blacklist.contains(e.getType()))
                .filter(e -> {
                    if (excludedFaction == null || excludedFaction.isBlank() || factionLookup == null) return true;
                    String otherFaction = factionLookup.apply(e);
                    return !excludedFaction.equalsIgnoreCase(otherFaction);
                })
                .filter(e -> e.getLocation().toVector().distanceSquared(origin.toVector()) <= rangeSq)
                .filter(e -> conditionPredicate == null || conditionPredicate.test(e))
                .min(comparator)
                .orElse(null);
    }

    private static String getFaction(Entity entity) {
        try {
            Optional<ActiveMob> opt = MythicBukkit.inst().getMobManager().getActiveMob(entity.getUniqueId());
            return opt.map(ActiveMob::getFaction).orElse(null);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
