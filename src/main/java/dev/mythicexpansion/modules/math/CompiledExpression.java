package dev.mythicexpansion.modules.math;

import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Thread-safe, reusable compiled mathematical expression with bounded evaluation budget.
 */
public final class CompiledExpression {

    private final String source;
    private final AstNode root;
    private final double divZeroFallback;
    private final int maxOperations;

    CompiledExpression(String source, AstNode root, double divZeroFallback) {
        this(source, root, divZeroFallback, 10_000);
    }

    CompiledExpression(String source, AstNode root, double divZeroFallback, int maxOperations) {
        this.source = source;
        this.root = root;
        this.divZeroFallback = divZeroFallback;
        this.maxOperations = Math.max(1, maxOperations);
    }

    public String getSource() {
        return source;
    }

    public double evaluateDouble(ToDoubleFunction<String> variables) {
        return root.evaluate(variables, divZeroFallback, source, new AstNode.EvalBudget(maxOperations));
    }

    public double evaluateDouble(Map<String, Double> variables) {
        return evaluateDouble(name -> {
            Double value = variables.get(name);
            if (value != null) return value;
            Double constant = MathFunctions.constant(name);
            return constant != null ? constant : 0.0;
        });
    }

    public float evaluateFloat(ToDoubleFunction<String> variables) {
        return (float) evaluateDouble(variables);
    }

    public int evaluateInt(ToDoubleFunction<String> variables) {
        return (int) Math.round(evaluateDouble(variables));
    }
}
