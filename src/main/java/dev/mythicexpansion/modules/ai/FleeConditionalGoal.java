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

import java.util.EnumSet;

/**
 * Paper-native {@link Goal} reproducing {@code fleeConditional} / {@code fleeIf}:
 * makes a mob flee from nearby entities matching inline conditions.
 */
public final class FleeConditionalGoal implements Goal<Mob> {

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final double detectionRange;
    private final double fleeDistance;
    private final double movementSpeed;
    private final ConditionExpressionParser.ConditionNode threatConditions;
    private final ConditionExpressionParser.ConditionNode selfConditions;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private Entity currentThreat;
    private int tickCounter;

    public FleeConditionalGoal(
            Plugin plugin,
            Mob mob,
            double detectionRange,
            double fleeDistance,
            double movementSpeed,
            ConditionExpressionParser.ConditionNode threatConditions,
            ConditionExpressionParser.ConditionNode selfConditions,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_flee_conditional"));
        this.mob = mob;
        this.detectionRange = Math.max(1.0, detectionRange);
        this.fleeDistance = Math.max(2.0, fleeDistance);
        this.movementSpeed = Math.max(0.2, movementSpeed);
        this.threatConditions = threatConditions;
        this.selfConditions = selfConditions;
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    @Override
    public boolean shouldActivate() {
        if (!mob.isValid() || mob.isDead() || !passesSelfCondition()) {
            return false;
        }
        currentThreat = findNearestThreat();
        return currentThreat != null;
    }

    @Override
    public boolean shouldStayActive() {
        if (!mob.isValid() || mob.isDead() || currentThreat == null || !currentThreat.isValid() || currentThreat.isDead()) {
            return false;
        }
        if (!mob.getWorld().equals(currentThreat.getWorld())) {
            return false;
        }
        double distSq = mob.getLocation().distanceSquared(currentThreat.getLocation());
        double stopDist = fleeDistance * 1.25;
        return distSq <= stopDist * stopDist && passesSelfCondition();
    }

    @Override
    public void start() {
        tickCounter = 0;
        navigateAway();
    }

    @Override
    public void stop() {
        currentThreat = null;
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void tick() {
        if ((tickCounter++ % tickInterval) == 0) {
            navigateAway();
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

    private void navigateAway() {
        if (currentThreat == null || !currentThreat.isValid()) return;
        Location dest = computeFleeDestination(mob.getLocation(), currentThreat.getLocation(), fleeDistance);
        mob.getPathfinder().moveTo(dest, movementSpeed);
    }

    /**
     * Pure geometric helper computing a flee destination opposite the threat vector.
     */
    public static Location computeFleeDestination(Location mobLoc, Location threatLoc, double fleeDistance) {
        Vector away = mobLoc.toVector().subtract(threatLoc.toVector());
        away.setY(0);
        if (away.lengthSquared() < 1e-6) {
            away = new Vector(1, 0, 0);
        } else {
            away.normalize();
        }
        return mobLoc.clone().add(away.multiply(fleeDistance));
    }

    private boolean passesSelfCondition() {
        if (selfConditions == null) return true;
        VariableContext varCtx = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.fromEntities(mob, null, mob.getLocation());
        var ctx = new TargeterConditionEvaluator.EntityEvalContext(
                mob, mob.getLocation(), varCtx,
                e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e)
        );
        return evaluator.testEntity(selfConditions, ctx);
    }

    private Entity findNearestThreat() {
        Location origin = mob.getLocation();
        double bestSq = detectionRange * detectionRange;
        Entity best = null;
        for (Entity candidate : mob.getWorld().getNearbyEntities(origin, detectionRange, detectionRange, detectionRange)) {
            if (candidate.getUniqueId().equals(mob.getUniqueId())) continue;
            if (!candidate.isValid() || candidate.isDead()) continue;
            double dSq = candidate.getLocation().distanceSquared(origin);
            if (dSq >= bestSq) continue;
            VariableContext varCtx = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.fromEntities(mob, candidate, origin);
            var ctx = new TargeterConditionEvaluator.EntityEvalContext(
                    candidate, origin, varCtx,
                    e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e)
            );
            if (evaluator.testEntity(threatConditions, ctx)) {
                bestSq = dSq;
                best = candidate;
            }
        }
        return best;
    }
}
