package dev.mythicexpansion.modules.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.EnumSet;

/**
 * Paper-native {@link Goal} reproducing {@code moveTowardsConditional} / {@code moveIf}:
 * navigates a mob toward the nearest entity matching inline conditions until reaching {@code stopDistance}.
 */
public final class MoveTowardsConditionalGoal implements Goal<Mob> {

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final double detectionRange;
    private final double stopDistance;
    private final double movementSpeed;
    private final ConditionExpressionParser.ConditionNode targetConditions;
    private final ConditionExpressionParser.ConditionNode selfConditions;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private Entity destinationEntity;
    private int tickCounter;

    public MoveTowardsConditionalGoal(
            Plugin plugin,
            Mob mob,
            double detectionRange,
            double stopDistance,
            double movementSpeed,
            ConditionExpressionParser.ConditionNode targetConditions,
            ConditionExpressionParser.ConditionNode selfConditions,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_move_towards_conditional"));
        this.mob = mob;
        this.detectionRange = Math.max(1.0, detectionRange);
        this.stopDistance = Math.max(0.5, stopDistance);
        this.movementSpeed = Math.max(0.2, movementSpeed);
        this.targetConditions = targetConditions;
        this.selfConditions = selfConditions;
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    @Override
    public boolean shouldActivate() {
        if (!mob.isValid() || mob.isDead() || !passesSelfCondition()) {
            return false;
        }
        destinationEntity = findNearestTarget();
        return destinationEntity != null
                && mob.getLocation().distanceSquared(destinationEntity.getLocation()) > stopDistance * stopDistance;
    }

    @Override
    public boolean shouldStayActive() {
        if (!mob.isValid() || mob.isDead() || destinationEntity == null
                || !destinationEntity.isValid() || destinationEntity.isDead()) {
            return false;
        }
        if (!mob.getWorld().equals(destinationEntity.getWorld())) {
            return false;
        }
        double distSq = mob.getLocation().distanceSquared(destinationEntity.getLocation());
        return distSq > stopDistance * stopDistance
                && distSq <= (detectionRange * 1.25) * (detectionRange * 1.25)
                && passesSelfCondition();
    }

    @Override
    public void start() {
        tickCounter = 0;
        navigate();
    }

    @Override
    public void stop() {
        destinationEntity = null;
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void tick() {
        if ((tickCounter++ % tickInterval) == 0) {
            navigate();
        }
    }

    @Override
    public GoalKey<Mob> getKey() {
        return key;
    }

    @Override
    public EnumSet<GoalType> getTypes() {
        return EnumSet.of(GoalType.MOVE);
    }

    private void navigate() {
        if (destinationEntity != null && destinationEntity.isValid()) {
            mob.getPathfinder().moveTo(destinationEntity.getLocation(), movementSpeed);
        }
    }

    private boolean passesSelfCondition() {
        if (selfConditions == null || evaluator == null) return true;
        return evaluator.testEntity(selfConditions, new TargeterConditionEvaluator.EntityEvalContext(
                mob, mob.getLocation(), VariableContext.empty(), MoveTowardsConditionalGoal::isMythicMob
        ));
    }

    private Entity findNearestTarget() {
        if (evaluator == null) return null;
        Collection<Entity> nearby = mob.getWorld().getNearbyEntities(mob.getLocation(), detectionRange, detectionRange, detectionRange);
        Entity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity candidate : nearby) {
            if (candidate.getUniqueId().equals(mob.getUniqueId()) || !candidate.isValid()) continue;
            if (targetConditions != null) {
                boolean ok = evaluator.testEntity(targetConditions, new TargeterConditionEvaluator.EntityEvalContext(
                        candidate, mob.getLocation(), VariableContext.empty(), MoveTowardsConditionalGoal::isMythicMob
                ));
                if (!ok) continue;
            }
            double dSq = mob.getLocation().distanceSquared(candidate.getLocation());
            if (dSq < bestSq) {
                bestSq = dSq;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean isMythicMob(Entity entity) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(entity);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
