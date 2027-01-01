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
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.EnumSet;

/**
 * Paper-native conditional melee attack goal reproducing MythicMobs {@code MeleeAttackConditionalGoal} ({@code mxMeleeIf}).
 */
public final class MeleeAttackConditionalGoal implements Goal<Mob> {

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final double detectionRange;
    private final double movementSpeed;
    private final double reach;
    private final int attackIntervalTicks;
    private final ConditionExpressionParser.ConditionNode targetConditions;
    private final ConditionExpressionParser.ConditionNode selfConditions;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private LivingEntity target;
    private int ticksSinceAttack;
    private int tickCounter;

    public MeleeAttackConditionalGoal(
            Plugin plugin,
            Mob mob,
            double detectionRange,
            double movementSpeed,
            double reach,
            int attackIntervalTicks,
            ConditionExpressionParser.ConditionNode targetConditions,
            ConditionExpressionParser.ConditionNode selfConditions,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_melee_attack_conditional"));
        this.mob = mob;
        this.detectionRange = Math.max(2.0, detectionRange);
        this.movementSpeed = Math.max(0.2, movementSpeed);
        this.reach = Math.max(1.0, reach);
        this.attackIntervalTicks = Math.max(1, attackIntervalTicks);
        this.targetConditions = targetConditions;
        this.selfConditions = selfConditions;
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    public static boolean isInMeleeReach(double distanceSquared, double reach) {
        double r = Math.max(0.5, reach);
        return distanceSquared <= r * r;
    }

    public static boolean canAttackTick(int ticksSinceLastAttack, int attackIntervalTicks) {
        return ticksSinceLastAttack >= Math.max(1, attackIntervalTicks);
    }

    @Override
    public boolean shouldActivate() {
        if (!mob.isValid() || mob.isDead() || !passesSelfCondition()) {
            return false;
        }
        target = resolveTarget();
        return target != null;
    }

    @Override
    public boolean shouldStayActive() {
        if (!mob.isValid() || mob.isDead() || target == null || !target.isValid() || target.isDead()) {
            return false;
        }
        if (!mob.getWorld().equals(target.getWorld()) || !passesSelfCondition() || !passesTargetCondition(target)) {
            return false;
        }
        double maxSq = (detectionRange * 1.25) * (detectionRange * 1.25);
        return mob.getLocation().distanceSquared(target.getLocation()) <= maxSq;
    }

    @Override
    public void start() {
        ticksSinceAttack = attackIntervalTicks;
        tickCounter = 0;
        if (target != null) {
            mob.setTarget(target);
        }
    }

    @Override
    public void stop() {
        target = null;
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void tick() {
        ticksSinceAttack++;
        if (target == null || !target.isValid()) return;
        mob.lookAt(target);
        double distSq = mob.getLocation().distanceSquared(target.getLocation());
        if (isInMeleeReach(distSq, reach)) {
            mob.getPathfinder().stopPathfinding();
            if (canAttackTick(ticksSinceAttack, attackIntervalTicks)) {
                ticksSinceAttack = 0;
                mob.swingMainHand();
                mob.attack(target);
            }
        } else if ((tickCounter++ % tickInterval) == 0) {
            mob.getPathfinder().moveTo(target.getLocation(), movementSpeed);
        }
    }

    @Override
    public GoalKey<Mob> getKey() {
        return key;
    }

    @Override
    public EnumSet<GoalType> getTypes() {
        return EnumSet.of(GoalType.MOVE, GoalType.LOOK);
    }

    private LivingEntity resolveTarget() {
        LivingEntity current = mob.getTarget();
        if (current != null && current.isValid() && !current.isDead() && passesTargetCondition(current)) {
            return current;
        }
        Collection<Entity> nearby = mob.getWorld().getNearbyEntities(mob.getLocation(), detectionRange, detectionRange, detectionRange);
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity c : nearby) {
            if (!(c instanceof LivingEntity le) || c.getUniqueId().equals(mob.getUniqueId()) || !c.isValid() || c.isDead()) {
                continue;
            }
            if (!passesTargetCondition(le)) continue;
            double dSq = mob.getLocation().distanceSquared(c.getLocation());
            if (dSq < bestSq) {
                bestSq = dSq;
                best = le;
            }
        }
        return best;
    }

    private boolean passesSelfCondition() {
        if (selfConditions == null || evaluator == null) return true;
        return evaluator.testEntity(selfConditions, new TargeterConditionEvaluator.EntityEvalContext(
                mob, mob.getLocation(), VariableContext.empty(), MeleeAttackConditionalGoal::isMythicMob
        ));
    }

    private boolean passesTargetCondition(LivingEntity candidate) {
        if (targetConditions == null || evaluator == null) return true;
        return evaluator.testEntity(targetConditions, new TargeterConditionEvaluator.EntityEvalContext(
                candidate, mob.getLocation(), VariableContext.empty(), MeleeAttackConditionalGoal::isMythicMob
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
