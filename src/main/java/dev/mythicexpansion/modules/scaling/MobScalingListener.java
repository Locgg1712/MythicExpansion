package dev.mythicexpansion.modules.scaling;

import dev.mythicexpansion.modules.math.ExpressionEngine;
import io.lumine.mythic.api.config.MythicConfig;
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Map;

/**
 * Applies configured health and damage scaling equations on {@link MythicMobSpawnEvent},
 * plus optional {@code MythicExpansion.DynamicOptions} expression-driven attributes
 * ({@code FollowRange}, {@code KnockbackResistance}, {@code MovementSpeed}, {@code Scale}).
 */
public final class MobScalingListener implements Listener {

    private final ScalingEngine scalingEngine;
    private ExpressionEngine expressionEngine;

    public MobScalingListener(ScalingEngine scalingEngine) {
        this(scalingEngine, null);
    }

    public MobScalingListener(ScalingEngine scalingEngine, ExpressionEngine expressionEngine) {
        this.scalingEngine = scalingEngine;
        this.expressionEngine = expressionEngine;
    }

    public void setExpressionEngine(ExpressionEngine expressionEngine) {
        this.expressionEngine = expressionEngine;
    }

    /**
     * Pure testable helper evaluating a {@code MythicExpansion.DynamicOptions} expression.
     */
    public static double evaluateDynamicOption(
            ExpressionEngine engine,
            String expr,
            double level,
            double power,
            double base
    ) {
        if (engine == null || expr == null || expr.isBlank()) {
            return base;
        }
        try {
            double val = engine.evaluateDouble(expr.trim(), Map.of(
                    "level", level,
                    "l", level,
                    "power", power,
                    "base", base
            ));
            return Double.isFinite(val) ? val : base;
        } catch (Throwable ignored) {
            return base;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMythicMobSpawn(MythicMobSpawnEvent event) {
        LivingEntity living = event.getLivingEntity();
        ActiveMob activeMob = event.getMob();
        if (living == null || activeMob == null) {
            return;
        }

        double level = event.getMobLevel();
        double power = activeMob.getPower();

        if (scalingEngine.isEnabled() && level > 1.0) {
            String worldName = living.getWorld() != null ? living.getWorld().getName() : null;
            String mobType = activeMob.getMobType();
            double armor = activeMob.getArmor();

            AttributeInstance maxHealthAttr = living.getAttribute(Attribute.MAX_HEALTH);
            double baseHealth = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : living.getHealth();

            AttributeInstance damageAttr = living.getAttribute(Attribute.ATTACK_DAMAGE);
            double baseDamage = damageAttr != null ? damageAttr.getBaseValue() : activeMob.getDamage();

            AttributeInstance armorAttr = living.getAttribute(Attribute.ARMOR);
            double baseArmor = armorAttr != null ? armorAttr.getBaseValue() : armor;

            AttributeInstance speedAttr = living.getAttribute(Attribute.MOVEMENT_SPEED);
            double baseSpeed = speedAttr != null ? speedAttr.getBaseValue() : 0.25;

            double scaledHealth = scalingEngine.computeScaledHealth(worldName, mobType, baseHealth, level, power, baseDamage, baseArmor);
            double scaledDamage = scalingEngine.computeScaledDamage(worldName, mobType, baseDamage, level, power, baseHealth, baseArmor);
            double scaledArmor = scalingEngine.computeScaledArmor(worldName, mobType, baseArmor, level, power, baseHealth, baseDamage);
            double scaledSpeed = scalingEngine.computeScaledSpeed(worldName, mobType, baseSpeed, level, power, baseHealth, baseDamage);

            if (maxHealthAttr != null) {
                maxHealthAttr.setBaseValue(scaledHealth);
                living.setHealth(Math.min(scaledHealth, maxHealthAttr.getValue()));
            }
            if (damageAttr != null) {
                damageAttr.setBaseValue(scaledDamage);
            }
            if (armorAttr != null && Math.abs(scaledArmor - baseArmor) > 1e-6) {
                armorAttr.setBaseValue(scaledArmor);
            }
            if (speedAttr != null && Math.abs(scaledSpeed - baseSpeed) > 1e-6) {
                speedAttr.setBaseValue(scaledSpeed);
            }
        }

        if (expressionEngine != null && activeMob.getType() != null && activeMob.getType().getConfig() != null) {
            MythicConfig cfg = activeMob.getType().getConfig();
            applyDynamicOption(living, cfg, "FollowRange", Attribute.FOLLOW_RANGE, level, power, 1.0, 256.0);
            applyDynamicOption(living, cfg, "KnockbackResistance", Attribute.KNOCKBACK_RESISTANCE, level, power, 0.0, 1.0);
            applyDynamicOption(living, cfg, "MovementSpeed", Attribute.MOVEMENT_SPEED, level, power, 0.01, 10.0);
            applyDynamicOption(living, cfg, "Scale", Attribute.SCALE, level, power, 0.0625, 16.0);
        }
    }

    private void applyDynamicOption(
            LivingEntity living,
            MythicConfig cfg,
            String optionKey,
            Attribute attribute,
            double level,
            double power,
            double min,
            double max
    ) {
        String expr = cfg.getString("MythicExpansion.DynamicOptions." + optionKey, "");
        if (expr == null || expr.isBlank()) {
            return;
        }
        AttributeInstance inst = living.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        double base = inst.getBaseValue();
        double evaluated = evaluateDynamicOption(expressionEngine, expr, level, power, base);
        double clamped = Math.max(min, Math.min(max, evaluated));
        if (Math.abs(clamped - base) > 1e-6) {
            inst.setBaseValue(clamped);
        }
    }
}
