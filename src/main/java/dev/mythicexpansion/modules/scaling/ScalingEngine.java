package dev.mythicexpansion.modules.scaling;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.math.ExpressionException;

import java.util.Map;

/**
 * Evaluates configurable mob health and damage scaling equations safely with bounds clamping.
 */
public final class ScalingEngine {

    private final ExpressionEngine expressionEngine;
    private volatile PluginConfig config;

    public ScalingEngine(ExpressionEngine expressionEngine, PluginConfig config) {
        this.expressionEngine = expressionEngine;
        this.config = config;
    }

    public void reload(PluginConfig newConfig) {
        this.config = newConfig;
    }

    public boolean isEnabled() {
        return config.isScalingEnabled();
    }

    public double computeScaledHealth(String mobType, double baseHealth, double level, double power, double baseDamage, double armor) {
        if (!config.isScalingEnabled() || level <= 1.0) {
            return clamp(baseHealth, config.getMinHealth(), config.getMaxHealth());
        }
        String equation = resolveHealthEquation(mobType);
        Map<String, Double> vars = Map.of(
                "base", baseHealth,
                "v", baseHealth,
                "level", level,
                "l", level,
                "power", power,
                "health", baseHealth,
                "damage", baseDamage,
                "armor", armor
        );
        try {
            double result = expressionEngine.evaluateDouble(equation, vars);
            return clamp(result, config.getMinHealth(), config.getMaxHealth());
        } catch (ExpressionException ex) {
            return clamp(baseHealth, config.getMinHealth(), config.getMaxHealth());
        }
    }

    public double computeScaledDamage(String mobType, double baseDamage, double level, double power, double baseHealth, double armor) {
        if (!config.isScalingEnabled() || level <= 1.0) {
            return clamp(baseDamage, config.getMinDamage(), config.getMaxDamage());
        }
        String equation = resolveDamageEquation(mobType);
        Map<String, Double> vars = Map.of(
                "base", baseDamage,
                "v", baseDamage,
                "level", level,
                "l", level,
                "power", power,
                "health", baseHealth,
                "damage", baseDamage,
                "armor", armor
        );
        try {
            double result = expressionEngine.evaluateDouble(equation, vars);
            return clamp(result, config.getMinDamage(), config.getMaxDamage());
        } catch (ExpressionException ex) {
            return clamp(baseDamage, config.getMinDamage(), config.getMaxDamage());
        }
    }

    private String resolveHealthEquation(String mobType) {
        if (mobType != null) {
            PluginConfig.MobScalingConfig override = config.getMobScalingOverrides().get(mobType);
            if (override != null && override.healthEquation() != null && !override.healthEquation().isBlank()) {
                return override.healthEquation();
            }
        }
        return config.getDefaultHealthEquation();
    }

    private String resolveDamageEquation(String mobType) {
        if (mobType != null) {
            PluginConfig.MobScalingConfig override = config.getMobScalingOverrides().get(mobType);
            if (override != null && override.damageEquation() != null && !override.damageEquation().isBlank()) {
                return override.damageEquation();
            }
        }
        return config.getDefaultDamageEquation();
    }

    private static double clamp(double val, double min, double max) {
        if (!Double.isFinite(val)) return min;
        return Math.max(min, Math.min(max, val));
    }
}
