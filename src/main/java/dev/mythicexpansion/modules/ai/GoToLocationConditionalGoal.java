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

import java.util.EnumSet;

/**
 * Paper-native 5th conditional AI goal reproducing MythicMobs 5.14.0 {@code GoToLocationConditionalGoal}
 * ({@code mxGoToIf}): navigates a mob toward a target coordinate (absolute or relative to spawn)
 * while {@code selfConditions} evaluate to true.
 */
public final class GoToLocationConditionalGoal implements Goal<Mob> {

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final Location anchor;
    private final double x;
    private final double y;
    private final double z;
    private final boolean relative;
    private final double arrivalRadius;
    private final double movementSpeed;
    private final boolean stopOnArrival;
    private final ConditionExpressionParser.ConditionNode selfConditions;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private Location destination;
    private boolean arrived;
    private int tickCounter;

    public GoToLocationConditionalGoal(
            Plugin plugin,
            Mob mob,
            double x,
            double y,
            double z,
            boolean relative,
            double arrivalRadius,
            double movementSpeed,
            boolean stopOnArrival,
            ConditionExpressionParser.ConditionNode selfConditions,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_goto_location_conditional"));
        this.mob = mob;
        this.anchor = mob.getLocation().clone();
        this.x = x;
        this.y = y;
        this.z = z;
        this.relative = relative;
        this.arrivalRadius = Math.max(0.25, arrivalRadius);
        this.movementSpeed = Math.max(0.2, movementSpeed);
        this.stopOnArrival = stopOnArrival;
        this.selfConditions = selfConditions;
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    /**
     * Pure testable helper resolving destination coordinates relative to an anchor or as absolute world coords.
     */
    public static Location resolveDestination(Location anchor, double x, double y, double z, boolean relative) {
        if (anchor == null) {
            return null;
        }
        if (relative) {
            return new Location(anchor.getWorld(), anchor.getX() + x, anchor.getY() + y, anchor.getZ() + z);
        }
        return new Location(anchor.getWorld(), x, y, z);
    }

    /**
     * Pure testable helper checking arrival against the configured radius.
     */
    public static boolean isWithinArrivalRadius(double distanceSquared, double arrivalRadius) {
        double r = Math.max(0.25, arrivalRadius);
        return distanceSquared <= r * r;
    }

    @Override
    public boolean shouldActivate() {
        if (!mob.isValid() || mob.isDead()) {
            return false;
        }
        if (arrived && stopOnArrival) {
            return false;
        }
        if (!passesSelfCondition()) {
            return false;
        }
        destination = resolveDestination(anchor, x, y, z, relative);
        if (destination == null || !mob.getWorld().equals(destination.getWorld())) {
            return false;
        }
        return !isWithinArrivalRadius(mob.getLocation().distanceSquared(destination), arrivalRadius);
    }

    @Override
    public boolean shouldStayActive() {
        if (!mob.isValid() || mob.isDead() || destination == null || !mob.getWorld().equals(destination.getWorld())) {
            return false;
        }
        if (isWithinArrivalRadius(mob.getLocation().distanceSquared(destination), arrivalRadius)) {
            arrived = true;
            return false;
        }
        return passesSelfCondition();
    }

    @Override
    public void start() {
        tickCounter = 0;
        navigate();
    }

    @Override
    public void stop() {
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
        if (destination != null && mob.getWorld().equals(destination.getWorld())) {
            mob.getPathfinder().moveTo(destination, movementSpeed);
        }
    }

    private boolean passesSelfCondition() {
        if (selfConditions == null || evaluator == null) {
            return true;
        }
        return evaluator.testEntity(selfConditions, new TargeterConditionEvaluator.EntityEvalContext(
                mob, mob.getLocation(), VariableContext.empty(), GoToLocationConditionalGoal::isMythicMob
        ));
    }

    private static boolean isMythicMob(Entity entity) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(entity);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
