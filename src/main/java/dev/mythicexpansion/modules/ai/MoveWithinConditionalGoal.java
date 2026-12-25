package dev.mythicexpansion.modules.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.EnumSet;

/**
 * Paper-native conditional distance-band goal reproducing MythicMobs 5.14.0
 * {@code MoveWithinConditionalGoal} ({@code mxMoveWithinIf}): keeps the mob inside
 * {@code [minDistance, maxDistance]} of the nearest matching entity.
 */
public final class MoveWithinConditionalGoal implements Goal<Mob> {

    public enum BandAction {
        APPROACH,
        RETREAT,
        HOLD
    }

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final double detectionRange;
    private final double minDistance;
    private final double maxDistance;
    private final double movementSpeed;
    private final ConditionExpressionParser.ConditionNode targetConditions;
    private final ConditionExpressionParser.ConditionNode selfConditions;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private Entity target;
    private int tickCounter;

    public MoveWithinConditionalGoal(
            Plugin plugin,
            Mob mob,
            double detectionRange,
            double minDistance,
            double maxDistance,
            double movementSpeed,
            ConditionExpressionParser.ConditionNode targetConditions,
            ConditionExpressionParser.ConditionNode selfConditions,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_move_within_conditional"));
        this.mob = mob;
        this.detectionRange = Math.max(2.0, detectionRange);
        this.minDistance = Math.max(0.0, minDistance);
        this.maxDistance = Math.max(this.minDistance + 0.5, maxDistance);
        this.movementSpeed = Math.max(0.2, movementSpeed);
        this.targetConditions = targetConditions;
        this.selfConditions = selfConditions;
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    public static BandAction computeDistanceAction(double distanceSquared, double minDistance, double maxDistance) {
        double min = Math.max(0.0, minDistance);
        double max = Math.max(min, maxDistance);
        if (distanceSquared < min * min) {
            return BandAction.RETREAT;
        }
        if (distanceSquared > max * max) {
            return BandAction.APPROACH;
        }
        return BandAction.HOLD;
    }

    @Override
    public boolean shouldActivate() {
        if (!mob.isValid() || mob.isDead() || !passesSelfCondition()) {
            return false;
        }
        target = findTarget();
        if (target == null) return false;
        return computeDistanceAction(mob.getLocation().distanceSquared(target.getLocation()), minDistance, maxDistance) != BandAction.HOLD;
    }

    @Override
    public boolean shouldStayActive() {
        if (!mob.isValid() || mob.isDead() || target == null || !target.isValid() || target.isDead()) {
            return false;
        }
        return mob.getWorld().equals(target.getWorld())
                && passesSelfCondition()
                && mob.getLocation().distanceSquared(target.getLocation()) <= (detectionRange * 1.25) * (detectionRange * 1.25);
    }

    @Override
    public void start() {
        tickCounter = 0;
        updateNavigation();
    }

    @Override
    public void stop() {
        target = null;
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void tick() {
        if ((tickCounter++ % tickInterval) == 0) {
            updateNavigation();
        }
    }

    private void updateNavigation() {
        if (target == null || !target.isValid()) return;
        BandAction action = computeDistanceAction(mob.getLocation().distanceSquared(target.getLocation()), minDistance, maxDistance);
        switch (action) {
            case APPROACH -> mob.getPathfinder().moveTo(target.getLocation(), movementSpeed);
            case RETREAT -> {
                Vector away = mob.getLocation().toVector().subtract(target.getLocation().toVector());
                if (away.lengthSquared() < 1e-4) away = new Vector(1, 0, 0);
                double desired = (minDistance + maxDistance) * 0.5;
                Location dest = target.getLocation().clone().add(away.normalize().multiply(desired));
                mob.getPathfinder().moveTo(dest, movementSpeed);
            }
            case HOLD -> mob.getPathfinder().stopPathfinding();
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

    private Entity findTarget() {
        if (evaluator == null) return null;
        Collection<Entity> nearby = mob.getWorld().getNearbyEntities(mob.getLocation(), detectionRange, detectionRange, detectionRange);
        Entity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity c : nearby) {
            if (c.getUniqueId().equals(mob.getUniqueId()) || !c.isValid() || c.isDead()) continue;
            if (targetConditions != null) {
                boolean ok = evaluator.testEntity(targetConditions, new TargeterConditionEvaluator.EntityEvalContext(
                        c, mob.getLocation(), VariableContext.empty(), MoveWithinConditionalGoal::isMythicMob
                ));
                if (!ok) continue;
            }
            double dSq = mob.getLocation().distanceSquared(c.getLocation());
            if (dSq < bestSq) {
                bestSq = dSq;
                best = c;
            }
        }
        return best;
    }

    private boolean passesSelfCondition() {
        if (selfConditions == null || evaluator == null) return true;
        return evaluator.testEntity(selfConditions, new TargeterConditionEvaluator.EntityEvalContext(
                mob, mob.getLocation(), VariableContext.empty(), MoveWithinConditionalGoal::isMythicMob
        ));
    }

    private static boolean isMythicMob(Entity e) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
