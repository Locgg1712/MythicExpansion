package dev.mythicexpansion.modules.drop;

import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;

import java.util.function.DoubleSupplier;

/**
 * Evaluates dynamic mathematical expressions and placeholders for Drop Table amounts and chances
 * (P-007 & P-008), with safe clamping, non-finite protection, and deterministic testing hooks.
 */
public final class DropAmountEngine {

    public static final int DEFAULT_MAX_STACK_CAP = 6400;

    private final VariableResolver variableResolver;

    public DropAmountEngine(VariableResolver variableResolver) {
        this.variableResolver = variableResolver;
    }

    /**
     * Evaluates a drop amount expression against drop/caster/trigger context and clamps safely to {@code [min, max]}.
     */
    public int evaluateAmount(
            String amountExpr,
            VariableContext context,
            int minAmount,
            int maxAmount,
            double fallbackAmount
    ) {
        int safeMin = Math.max(0, minAmount);
        int safeMax = Math.max(safeMin, Math.min(DEFAULT_MAX_STACK_CAP, maxAmount));
        double evaluated = variableResolver.resolveDouble(amountExpr, context, fallbackAmount);
        if (!Double.isFinite(evaluated) || evaluated <= 0.0) {
            return safeMin;
        }
        long rounded = Math.round(evaluated);
        if (rounded < safeMin) return safeMin;
        if (rounded > safeMax) return safeMax;
        return (int) rounded;
    }

    /**
     * Evaluates a drop probability expression in {@code [0.0, 1.0]} and tests against {@code randomRoll}.
     */
    public boolean rollChance(String chanceExpr, VariableContext context, DoubleSupplier randomRoll) {
        if (chanceExpr == null || chanceExpr.isBlank()) {
            return true;
        }
        double chance = variableResolver.resolveDouble(chanceExpr, context, 1.0);
        if (!Double.isFinite(chance) || chance <= 0.0) {
            return false;
        }
        if (chance >= 1.0) {
            return true;
        }
        double roll = randomRoll != null ? randomRoll.getAsDouble() : Math.random();
        return roll < chance;
    }
}
