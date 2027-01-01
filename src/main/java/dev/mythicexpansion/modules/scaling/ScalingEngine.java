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

    public record ScaledStats(
            double health,
            double damage,
            double armor,
            double speed,
            double level,
            String worldName,
            String mobType
    ) {}

    public enum RuleSource {
        MOB,
        WORLD,
        DEFAULT
    }

    public record RuleSources(
            RuleSource health,
            RuleSource damage,
            RuleSource armor,
            RuleSource speed
    ) {}

    public double computeScaledHealth(String mobType, double baseHealth, double level, double power, double baseDamage, double armor) {
        return computeScaledHealth(null, mobType, baseHealth, level, power, baseDamage, armor);
    }

    public double computeScaledHealth(String worldName, String mobType, double baseHealth, double level, double power, double baseDamage, double armor) {
        if (!config.isScalingEnabled()) {
            return clamp(baseHealth, config.getMinHealth(), config.getMaxHealth());
        }
        String equation = resolveEquation(worldName, mobType, PluginConfig.MobScalingConfig::healthEquation, config.getDefaultHealthEquation());
        return evaluateClamped(equation, baseHealth, level, power, baseHealth, baseDamage, armor, config.getMinHealth(), config.getMaxHealth());
    }

    public double computeScaledDamage(String mobType, double baseDamage, double level, double power, double baseHealth, double armor) {
        return computeScaledDamage(null, mobType, baseDamage, level, power, baseHealth, armor);
    }

    public double computeScaledDamage(String worldName, String mobType, double baseDamage, double level, double power, double baseHealth, double armor) {
        if (!config.isScalingEnabled()) {
            return clamp(baseDamage, config.getMinDamage(), config.getMaxDamage());
        }
        String equation = resolveEquation(worldName, mobType, PluginConfig.MobScalingConfig::damageEquation, config.getDefaultDamageEquation());
        return evaluateClamped(equation, baseDamage, level, power, baseHealth, baseDamage, armor, config.getMinDamage(), config.getMaxDamage());
    }

    public double computeScaledArmor(String worldName, String mobType, double baseArmor, double level, double power, double baseHealth, double baseDamage) {
        if (!config.isScalingEnabled()) {
            return baseArmor;
        }
        String equation = resolveEquation(worldName, mobType, PluginConfig.MobScalingConfig::armorEquation, null);
        if (equation == null || equation.isBlank()) {
            return baseArmor;
        }
        return evaluateClamped(equation, baseArmor, level, power, baseHealth, baseDamage, baseArmor, 0.0, 100.0);
    }

    public double computeScaledSpeed(String worldName, String mobType, double baseSpeed, double level, double power, double baseHealth, double baseDamage) {
        if (!config.isScalingEnabled()) {
            return baseSpeed;
        }
        String equation = resolveEquation(worldName, mobType, PluginConfig.MobScalingConfig::speedEquation, null);
        if (equation == null || equation.isBlank()) {
            return baseSpeed;
        }
        return evaluateClamped(equation, baseSpeed, level, power, baseHealth, baseDamage, 0.0, 0.01, 2.0);
    }

    /**
     * Previews scaled stats for a specific mob, world, and level (including level 1).
     */
    public ScaledStats preview(
            String worldName,
            String mobType,
            double baseHealth,
            double baseDamage,
            double baseArmor,
            double baseSpeed,
            double level,
            double power
    ) {
        double h = computeScaledHealth(worldName, mobType, baseHealth, level, power, baseDamage, baseArmor);
        double d = computeScaledDamage(worldName, mobType, baseDamage, level, power, baseHealth, baseArmor);
        double a = computeScaledArmor(worldName, mobType, baseArmor, level, power, baseHealth, baseDamage);
        double s = computeScaledSpeed(worldName, mobType, baseSpeed, level, power, baseHealth, baseDamage);
        return new ScaledStats(h, d, a, s, level, worldName, mobType);
    }

    /**
     * Previews scaled stats across a range of levels (inclusive), e.g. level 1 to 10.
     */
    public java.util.List<ScaledStats> previewLevels(
            String worldName,
            String mobType,
            double baseHealth,
            double baseDamage,
            double baseArmor,
            double baseSpeed,
            double power,
            int fromLevel,
            int toLevel
    ) {
        int start = Math.max(1, fromLevel);
        int end = Math.max(start, toLevel);
        java.util.List<ScaledStats> rows = new java.util.ArrayList<>(end - start + 1);
        for (int lvl = start; lvl <= end; lvl++) {
            rows.add(preview(worldName, mobType, baseHealth, baseDamage, baseArmor, baseSpeed, lvl, power));
        }
        return java.util.List.copyOf(rows);
    }

    /**
     * Reports which override layer ({@code MOB}, {@code WORLD}, or {@code DEFAULT}) governs each stat.
     */
    public RuleSources resolveEffectiveRuleSource(String worldName, String mobType) {
        return new RuleSources(
                resolveRuleSource(worldName, mobType, PluginConfig.MobScalingConfig::healthEquation),
                resolveRuleSource(worldName, mobType, PluginConfig.MobScalingConfig::damageEquation),
                resolveRuleSource(worldName, mobType, PluginConfig.MobScalingConfig::armorEquation),
                resolveRuleSource(worldName, mobType, PluginConfig.MobScalingConfig::speedEquation)
        );
    }

    private RuleSource resolveRuleSource(
            String worldName,
            String mobType,
            java.util.function.Function<PluginConfig.MobScalingConfig, String> extractor
    ) {
        if (mobType != null) {
            PluginConfig.MobScalingConfig mobOverride = config.getMobScalingOverrides().get(mobType);
            if (mobOverride != null) {
                String eq = extractor.apply(mobOverride);
                if (eq != null && !eq.isBlank()) {
                    return RuleSource.MOB;
                }
            }
        }
        if (worldName != null && !worldName.isBlank()) {
            PluginConfig.MobScalingConfig worldOverride = config.getWorldScalingOverrides().get(worldName);
            if (worldOverride == null) {
                worldOverride = config.getWorldScalingOverrides().get(worldName.toLowerCase(java.util.Locale.ROOT));
            }
            if (worldOverride != null) {
                String eq = extractor.apply(worldOverride);
                if (eq != null && !eq.isBlank()) {
                    return RuleSource.WORLD;
                }
            }
        }
        return RuleSource.DEFAULT;
    }

    private double evaluateClamped(
            String equation,
            double baseValue,
            double level,
            double power,
            double baseHealth,
            double baseDamage,
            double armor,
            double min,
            double max
    ) {
        Map<String, Double> vars = Map.of(
                "base", baseValue,
                "v", baseValue,
                "level", level,
                "l", level,
                "power", power,
                "health", baseHealth,
                "damage", baseDamage,
                "armor", armor
        );
        try {
            double result = expressionEngine.evaluateDouble(equation, vars);
            return clamp(result, min, max);
        } catch (ExpressionException ex) {
            return clamp(baseValue, min, max);
        }
    }

    private String resolveEquation(
            String worldName,
            String mobType,
            java.util.function.Function<PluginConfig.MobScalingConfig, String> extractor,
            String fallback
    ) {
        if (mobType != null) {
            PluginConfig.MobScalingConfig mobOverride = config.getMobScalingOverrides().get(mobType);
            if (mobOverride != null) {
                String eq = extractor.apply(mobOverride);
                if (eq != null && !eq.isBlank()) {
                    return eq;
                }
            }
        }
        if (worldName != null && !worldName.isBlank()) {
            PluginConfig.MobScalingConfig worldOverride = config.getWorldScalingOverrides().get(worldName);
            if (worldOverride == null) {
                worldOverride = config.getWorldScalingOverrides().get(worldName.toLowerCase(java.util.Locale.ROOT));
            }
            if (worldOverride != null) {
                String eq = extractor.apply(worldOverride);
                if (eq != null && !eq.isBlank()) {
                    return eq;
                }
            }
        }
        return fallback;
    }

    private static double clamp(double val, double min, double max) {
        if (!Double.isFinite(val)) return min;
        return Math.max(min, Math.min(max, val));
    }
}
