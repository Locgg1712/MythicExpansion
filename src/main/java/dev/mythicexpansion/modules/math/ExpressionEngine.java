package dev.mythicexpansion.modules.math;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Thread-safe expression compiler and evaluator with bounded LRU cache.
 */
public final class ExpressionEngine {

    private final int maxCacheSize;
    private final int maxExpressionLength;
    private final int maxAstDepth;
    private final double divZeroFallback;
    private final int maxOperations;
    private final Map<String, CompiledExpression> cache;

    public ExpressionEngine(int maxCacheSize, int maxExpressionLength, int maxAstDepth, double divZeroFallback) {
        this(maxCacheSize, maxExpressionLength, maxAstDepth, divZeroFallback, 10_000);
    }

    public ExpressionEngine(int maxCacheSize, int maxExpressionLength, int maxAstDepth, double divZeroFallback, int maxOperations) {
        this.maxCacheSize = Math.max(16, maxCacheSize);
        this.maxExpressionLength = Math.max(16, maxExpressionLength);
        this.maxAstDepth = Math.max(4, maxAstDepth);
        this.divZeroFallback = Double.isFinite(divZeroFallback) ? divZeroFallback : 0.0;
        this.maxOperations = Math.max(16, maxOperations);
        this.cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CompiledExpression> eldest) {
                return size() > ExpressionEngine.this.maxCacheSize;
            }
        });
    }

    public static ExpressionEngine defaultEngine() {
        return new ExpressionEngine(2048, 512, 64, 0.0, 10_000);
    }

    public CompiledExpression compile(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new ExpressionException("Expression cannot be empty", String.valueOf(expression), 0, ExpressionException.ErrorPhase.PARSE);
        }
        String trimmed = expression.trim();
        if (trimmed.length() > maxExpressionLength) {
            throw new ExpressionException(
                    "Expression length " + trimmed.length() + " exceeds limit " + maxExpressionLength,
                    trimmed,
                    maxExpressionLength,
                    ExpressionException.ErrorPhase.PARSE
            );
        }
        CompiledExpression cached = cache.get(trimmed);
        if (cached != null) {
            return cached;
        }
        List<MathTokenizer.Token> tokens = MathTokenizer.tokenize(trimmed);
        AstNode root = new MathParser(trimmed, tokens, maxAstDepth).parse();
        CompiledExpression compiled = new CompiledExpression(trimmed, root, divZeroFallback, maxOperations);
        cache.put(trimmed, compiled);
        return compiled;
    }

    public double evaluateDouble(String expression, ToDoubleFunction<String> variables) {
        return compile(expression).evaluateDouble(variables);
    }

    public double evaluateDouble(String expression, Map<String, Double> variables) {
        return compile(expression).evaluateDouble(variables);
    }

    public float evaluateFloat(String expression, ToDoubleFunction<String> variables) {
        return compile(expression).evaluateFloat(variables);
    }

    public int evaluateInt(String expression, ToDoubleFunction<String> variables) {
        return compile(expression).evaluateInt(variables);
    }

    public double evaluateOrDefault(String expression, ToDoubleFunction<String> variables, double fallback) {
        try {
            return evaluateDouble(expression, variables);
        } catch (ExpressionException ex) {
            return fallback;
        }
    }

    /**
     * Compiles and caches all provided expressions, returning a map from invalid expression
     * text to its diagnostic error message. Valid expressions remain cached for fast execution.
     */
    public Map<String, String> precompileAll(java.util.Collection<String> expressions) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (expressions == null || expressions.isEmpty()) {
            return errors;
        }
        for (String expr : expressions) {
            if (expr == null || expr.isBlank()) {
                continue;
            }
            String trimmed = expr.trim();
            try {
                compile(trimmed);
            } catch (ExpressionException ex) {
                errors.put(trimmed, ex.getMessage());
            }
        }
        return errors;
    }

    public int cacheSize() {
        return cache.size();
    }

    public void clearCache() {
        cache.clear();
    }
}
