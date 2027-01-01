package dev.mythicexpansion.modules.ai;

import com.destroystokyo.paper.entity.RangedEntity;
import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;

/**
 * Unified Paper-native conditional ranged attack goal reproducing MythicMobs 5.14.0:
 * {@code ArrowAttackConditionalGoal} ({@code mxArrowIf}),
 * {@code BowAttackConditionalGoal} ({@code mxBowIf}), and
 * {@code CrossbowAttackConditionalGoal} ({@code mxCrossbowIf}).
 */
public final class RangedAttackConditionalGoal implements Goal<Mob> {

    public enum RangedStyle {
        ARROW("mx_arrow_attack_conditional", 0.08),
        BOW("mx_bow_attack_conditional", 0.14),
        CROSSBOW("mx_crossbow_attack_conditional", 0.05);

        private final String goalKeyName;
        private final double defaultArcLift;

        RangedStyle(String goalKeyName, double defaultArcLift) {
            this.goalKeyName = goalKeyName;
            this.defaultArcLift = defaultArcLift;
        }

        public String goalKeyName() { return goalKeyName; }
        public double defaultArcLift() { return defaultArcLift; }

        public static RangedStyle parse(String raw) {
            if (raw == null || raw.isBlank()) return ARROW;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "bow", "bowif", "mxbowif", "bowattackconditional" -> BOW;
                case "crossbow", "crossbowif", "mxcrossbowif", "crossbowattackconditional" -> CROSSBOW;
                default -> ARROW;
            };
        }
    }

    private final RangedStyle style;
    private final GoalKey<Mob> key;
    private final Mob mob;
    private final double minRange;
    private final double maxRange;
    private final double movementSpeed;
    private final int attackIntervalTicks;
    private final int chargeTicks;
    private final ConditionExpressionParser.ConditionNode targetConditions;
    private final ConditionExpressionParser.ConditionNode selfConditions;
    private final TargeterConditionEvaluator evaluator;
    private final int tickInterval;

    private LivingEntity target;
    private int ticksSinceShot;
    private int chargingProgress;
    private int tickCounter;

    public RangedAttackConditionalGoal(
            Plugin plugin,
            Mob mob,
            RangedStyle style,
            double minRange,
            double maxRange,
            double movementSpeed,
            int attackIntervalTicks,
            int chargeTicks,
            ConditionExpressionParser.ConditionNode targetConditions,
            ConditionExpressionParser.ConditionNode selfConditions,
            TargeterConditionEvaluator evaluator,
            int tickInterval
    ) {
        this.style = style != null ? style : RangedStyle.ARROW;
        this.key = GoalKey.of(Mob.class, new NamespacedKey(plugin, this.style.goalKeyName()));
        this.mob = mob;
        this.minRange = Math.max(0.0, minRange);
        this.maxRange = Math.max(this.minRange + 2.0, maxRange);
        this.movementSpeed = Math.max(0.2, movementSpeed);
        this.attackIntervalTicks = Math.max(4, attackIntervalTicks);
        this.chargeTicks = Math.max(0, chargeTicks);
        this.targetConditions = targetConditions;
        this.selfConditions = selfConditions;
        this.evaluator = evaluator;
        this.tickInterval = Math.max(1, tickInterval);
    }

    public static boolean isInRangedWindow(double distanceSquared, double minRange, double maxRange) {
        double min = Math.max(0.0, minRange);
        double max = Math.max(min, maxRange);
        return distanceSquared >= min * min && distanceSquared <= max * max;
    }

    public static Vector computeLaunchVelocity(Vector from, Vector to, double speed, double arcLift) {
        if (from == null || to == null) {
            return new Vector(0, 0, Math.max(0.2, speed));
        }
        Vector delta = to.clone().subtract(from);
        if (delta.lengthSquared() < 1e-6) {
            return new Vector(0, 0, Math.max(0.2, speed));
        }
        double horizDist = Math.sqrt(delta.getX() * delta.getX() + delta.getZ() * delta.getZ());
        delta.setY(delta.getY() + horizDist * Math.max(0.0, arcLift));
        return delta.normalize().multiply(Math.max(0.2, speed));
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
        return mob.getWorld().equals(target.getWorld())
                && passesSelfCondition()
                && passesTargetCondition(target)
                && mob.getLocation().distanceSquared(target.getLocation()) <= (maxRange * 1.4) * (maxRange * 1.4);
    }

    @Override
    public void start() {
        ticksSinceShot = attackIntervalTicks;
        chargingProgress = 0;
        tickCounter = 0;
        if (target != null) {
            mob.setTarget(target);
        }
    }

    @Override
    public void stop() {
        if (mob instanceof RangedEntity re) {
            re.setChargingAttack(false);
        }
        target = null;
        chargingProgress = 0;
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void tick() {
        ticksSinceShot++;
        if (target == null || !target.isValid()) return;
        mob.lookAt(target);

        double distSq = mob.getLocation().distanceSquared(target.getLocation());
        if (distSq > maxRange * maxRange && (tickCounter++ % tickInterval) == 0) {
            mob.getPathfinder().moveTo(target.getLocation(), movementSpeed);
        } else if (distSq < minRange * minRange && (tickCounter++ % tickInterval) == 0) {
            Vector away = mob.getLocation().toVector().subtract(target.getLocation().toVector());
            if (away.lengthSquared() > 1e-4) {
                away.normalize().multiply(minRange + 2.0);
                mob.getPathfinder().moveTo(mob.getLocation().clone().add(away), movementSpeed);
            }
        } else {
            mob.getPathfinder().stopPathfinding();
        }

        if (!isInRangedWindow(distSq, minRange, maxRange)) {
            return;
        }

        if (chargeTicks > 0 && ticksSinceShot >= attackIntervalTicks) {
            if (chargingProgress == 0 && mob instanceof RangedEntity re) {
                re.setChargingAttack(true);
            }
            chargingProgress++;
            if (chargingProgress < chargeTicks) {
                return;
            }
        }

        if (ticksSinceShot >= attackIntervalTicks) {
            ticksSinceShot = 0;
            chargingProgress = 0;
            fireAt(target);
        }
    }

    private void fireAt(LivingEntity victim) {
        if (mob instanceof RangedEntity re) {
            re.setChargingAttack(false);
            float charge = style == RangedStyle.CROSSBOW ? 1.0f : 0.9f;
            re.rangedAttack(victim, charge);
            return;
        }
        Vector vel = computeLaunchVelocity(
                mob.getEyeLocation().toVector(),
                victim.getEyeLocation().toVector(),
                1.6,
                style.defaultArcLift()
        );
        Arrow arrow = mob.getWorld().spawnArrow(mob.getEyeLocation(), vel, (float) vel.length(), 2.0f);
        arrow.setShooter(mob);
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
        Collection<Entity> nearby = mob.getWorld().getNearbyEntities(mob.getLocation(), maxRange, maxRange, maxRange);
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
                mob, mob.getLocation(), VariableContext.empty(), RangedAttackConditionalGoal::isMythicMob
        ));
    }

    private boolean passesTargetCondition(LivingEntity candidate) {
        if (targetConditions == null || evaluator == null) return true;
        return evaluator.testEntity(targetConditions, new TargeterConditionEvaluator.EntityEvalContext(
                candidate, mob.getLocation(), VariableContext.empty(), RangedAttackConditionalGoal::isMythicMob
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
