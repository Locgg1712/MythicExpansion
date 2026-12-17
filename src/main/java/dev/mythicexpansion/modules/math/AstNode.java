package dev.mythicexpansion.modules.math;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Immutable AST nodes for compiled mathematical expressions.
 */
public sealed interface AstNode {

    double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source);

    record NumberLiteral(double value) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source) {
            return value;
        }
    }

    record VariableRef(String name) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source) {
            Double constant = MathFunctions.constant(name);
            if (constant != null && variableLookup == null) {
                return constant;
            }
            if (variableLookup != null) {
                double resolved = variableLookup.applyAsDouble(name);
                if (Double.isFinite(resolved)) {
                    return resolved;
                }
            }
            return constant != null ? constant : 0.0;
        }
    }

    record UnaryOp(char op, AstNode operand) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source) {
            double v = operand.evaluate(variableLookup, divZeroFallback, source);
            return op == '-' ? -v : v;
        }
    }

    record BinaryOp(char op, AstNode left, AstNode right) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source) {
            double l = left.evaluate(variableLookup, divZeroFallback, source);
            double r = right.evaluate(variableLookup, divZeroFallback, source);
            double result = switch (op) {
                case '+' -> l + r;
                case '-' -> l - r;
                case '*' -> l * r;
                case '/' -> Math.abs(r) < 1e-12 ? divZeroFallback : l / r;
                case '%' -> Math.abs(r) < 1e-12 ? divZeroFallback : l % r;
                case '^' -> Math.pow(l, r);
                default -> throw new ExpressionException("Unsupported binary operator '" + op + "'", source);
            };
            return Double.isFinite(result) ? result : divZeroFallback;
        }
    }

    record FunctionCall(String name, MathFunctions.MathFunction fn, List<AstNode> args) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source) {
            double[] evaluated = new double[args.size()];
            for (int i = 0; i < args.size(); i++) {
                evaluated[i] = args.get(i).evaluate(variableLookup, divZeroFallback, source);
            }
            double result = fn.apply(evaluated, source);
            return Double.isFinite(result) ? result : divZeroFallback;
        }
    }
}
