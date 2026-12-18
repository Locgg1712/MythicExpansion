package dev.mythicexpansion.modules.math;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Immutable AST nodes for compiled mathematical expressions with bounded operation count protection.
 */
public sealed interface AstNode {

    /**
     * Mutable evaluation budget enforcing an upper bound on operations per expression evaluation.
     */
    final class EvalBudget {
        private int remaining;

        public EvalBudget(int maxOperations) {
            this.remaining = Math.max(1, maxOperations);
        }

        public void consume(String source) {
            if (--remaining < 0) {
                throw new ExpressionException(
                        "Expression evaluation exceeded maximum operation limit",
                        source,
                        -1,
                        ExpressionException.ErrorPhase.EVAL
                );
            }
        }
    }

    double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source, EvalBudget budget);

    default double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source) {
        return evaluate(variableLookup, divZeroFallback, source, new EvalBudget(10_000));
    }

    record NumberLiteral(double value) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source, EvalBudget budget) {
            budget.consume(source);
            return value;
        }
    }

    record VariableRef(String name) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source, EvalBudget budget) {
            budget.consume(source);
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
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source, EvalBudget budget) {
            budget.consume(source);
            double v = operand.evaluate(variableLookup, divZeroFallback, source, budget);
            return op == '-' ? -v : v;
        }
    }

    record BinaryOp(char op, AstNode left, AstNode right) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source, EvalBudget budget) {
            budget.consume(source);
            double l = left.evaluate(variableLookup, divZeroFallback, source, budget);
            double r = right.evaluate(variableLookup, divZeroFallback, source, budget);
            double result = switch (op) {
                case '+' -> l + r;
                case '-' -> l - r;
                case '*' -> l * r;
                case '/' -> Math.abs(r) < 1e-12 ? divZeroFallback : l / r;
                case '%' -> Math.abs(r) < 1e-12 ? divZeroFallback : l % r;
                case '^' -> Math.pow(l, r);
                default -> throw new ExpressionException("Unsupported binary operator '" + op + "'", source, -1, ExpressionException.ErrorPhase.EVAL);
            };
            return Double.isFinite(result) ? result : divZeroFallback;
        }
    }

    record FunctionCall(String name, MathFunctions.MathFunction fn, List<AstNode> args) implements AstNode {
        @Override
        public double evaluate(ToDoubleFunction<String> variableLookup, double divZeroFallback, String source, EvalBudget budget) {
            budget.consume(source);
            double[] evaluated = new double[args.size()];
            for (int i = 0; i < args.size(); i++) {
                evaluated[i] = args.get(i).evaluate(variableLookup, divZeroFallback, source, budget);
            }
            double result = fn.apply(evaluated, source);
            return Double.isFinite(result) ? result : divZeroFallback;
        }
    }
}
