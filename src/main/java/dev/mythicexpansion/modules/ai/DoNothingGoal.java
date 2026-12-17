package dev.mythicexpansion.modules.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

import java.util.EnumSet;

/**
 * Paper-native {@link Goal} reproducing {@code doNothing} / {@code nothing}:
 * suspends selected AI goal types conditionally for a configured duration, then restores normal AI safely.
 */
public final class DoNothingGoal implements Goal<Mob> {

    private final GoalKey<Mob> key;
    private final Mob mob;
    private final EnumSet<GoalType> blockedTypes;
    private final ConditionExpressionParser.ConditionNode condition;
    private final TargeterConditionEvaluator evaluator;
    private final int maxDurationTicks;
    private int ticksActive;
    private boolean expired;

    public DoNothingGoal(
            Plugin plugin,
            Mob mob,
            EnumSet<GoalType> blockedTypes,
            ConditionExpressionParser.ConditionNode condition,
            TargeterConditionEvaluator evaluator,
            int maxDurationTicks
    ) {
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, "mx_do_nothing"));
        this.mob = mob;
        this.blockedTypes = blockedTypes == null || blockedTypes.isEmpty()
                ? EnumSet.of(GoalType.MOVE, GoalType.LOOK, GoalType.JUMP, GoalType.TARGET)
                : EnumSet.copyOf(blockedTypes);
        this.condition = condition;
        this.evaluator = evaluator;
        this.maxDurationTicks = maxDurationTicks;
    }

    @Override
    public boolean shouldActivate() {
        if (expired || !mob.isValid() || mob.isDead()) {
            return false;
        }
        return checkCondition();
    }

    @Override
    public boolean shouldStayActive() {
        if (expired || !mob.isValid() || mob.isDead()) {
            return false;
        }
        if (maxDurationTicks > 0 && ticksActive >= maxDurationTicks) {
            expired = true;
            return false;
        }
        return checkCondition();
    }

    @Override
    public void start() {
        ticksActive = 0;
        mob.getPathfinder().stopPathfinding();
        if (blockedTypes.contains(GoalType.TARGET)) {
            mob.setTarget(null);
        }
    }

    @Override
    public void stop() {
        // Paper's MobGoals scheduler resumes lower-priority vanilla/Mythic goals automatically
    }

    @Override
    public void tick() {
        ticksActive++;
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public GoalKey<Mob> getKey() {
        return key;
    }

    @Override
    public EnumSet<GoalType> getTypes() {
        return EnumSet.copyOf(blockedTypes);
    }

    public boolean isExpired() {
        return expired;
    }

    private boolean checkCondition() {
        if (condition == null) return true;
        VariableContext varCtx = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.fromEntities(mob, null, mob.getLocation());
        var ctx = new TargeterConditionEvaluator.EntityEvalContext(
                mob, mob.getLocation(), varCtx,
                e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e)
        );
        return evaluator.testEntity(condition, ctx);
    }
}
