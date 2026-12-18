package dev.mythicexpansion.modules.math;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Built-in mathematical functions and constants for the MythicExpansion expression engine.
 */
public final class MathFunctions {

    @FunctionalInterface
    public interface MathFunction {
        double apply(double[] args, String expression);
    }

    private static final Map<String, Double> CONSTANTS = Map.of(
            "pi", Math.PI,
            "e", Math.E
    );

    private static final Map<String, MathFunction> FUNCTIONS = Map.ofEntries(
            Map.entry("abs", unary(Math::abs)),
            Map.entry("sqrt", (args, expr) -> {
                requireArity("sqrt", args, 1, expr);
                if (args[0] < 0) return 0.0;
                return Math.sqrt(args[0]);
            }),
            Map.entry("cbrt", unary(Math::cbrt)),
            Map.entry("sin", unary(Math::sin)),
            Map.entry("cos", unary(Math::cos)),
            Map.entry("tan", unary(Math::tan)),
            Map.entry("asin", (args, expr) -> {
                requireArity("asin", args, 1, expr);
                return Math.asin(Math.max(-1.0, Math.min(1.0, args[0])));
            }),
            Map.entry("acos", (args, expr) -> {
                requireArity("acos", args, 1, expr);
                return Math.acos(Math.max(-1.0, Math.min(1.0, args[0])));
            }),
            Map.entry("atan", unary(Math::atan)),
            Map.entry("atan2", binary(Math::atan2)),
            Map.entry("to_radians", unary(Math::toRadians)),
            Map.entry("rad", unary(Math::toRadians)),
            Map.entry("to_degrees", unary(Math::toDegrees)),
            Map.entry("deg", unary(Math::toDegrees)),
            Map.entry("floor", unary(Math::floor)),
            Map.entry("ceil", unary(Math::ceil)),
            Map.entry("round", (args, expr) -> {
                if (args.length == 1) {
                    return (double) Math.round(args[0]);
                }
                if (args.length == 2) {
                    int decimals = Math.max(0, Math.min(10, (int) Math.round(args[1])));
                    double scale = Math.pow(10.0, decimals);
                    return Math.round(args[0] * scale) / scale;
                }
                throw new ExpressionException("Function 'round' expects 1 or 2 arguments", expr);
            }),
            Map.entry("sign", unary(Math::signum)),
            Map.entry("exp", unary(Math::exp)),
            Map.entry("log", (args, expr) -> {
                requireArity("log", args, 1, expr);
                return args[0] <= 0 ? 0.0 : Math.log(args[0]);
            }),
            Map.entry("ln", (args, expr) -> {
                requireArity("ln", args, 1, expr);
                return args[0] <= 0 ? 0.0 : Math.log(args[0]);
            }),
            Map.entry("log10", (args, expr) -> {
                requireArity("log10", args, 1, expr);
                return args[0] <= 0 ? 0.0 : Math.log10(args[0]);
            }),
            Map.entry("pow", binary(Math::pow)),
            Map.entry("min", (args, expr) -> {
                if (args.length < 2) throw new ExpressionException("Function 'min' requires at least 2 arguments", expr);
                double m = args[0];
                for (int i = 1; i < args.length; i++) m = Math.min(m, args[i]);
                return m;
            }),
            Map.entry("max", (args, expr) -> {
                if (args.length < 2) throw new ExpressionException("Function 'max' requires at least 2 arguments", expr);
                double m = args[0];
                for (int i = 1; i < args.length; i++) m = Math.max(m, args[i]);
                return m;
            }),
            Map.entry("clamp", (args, expr) -> {
                requireArity("clamp", args, 3, expr);
                double lo = Math.min(args[1], args[2]);
                double hi = Math.max(args[1], args[2]);
                return Math.max(lo, Math.min(hi, args[0]));
            }),
            Map.entry("lerp", (args, expr) -> {
                requireArity("lerp", args, 3, expr);
                return args[0] + (args[1] - args[0]) * args[2];
            }),
            Map.entry("if", (args, expr) -> {
                requireArity("if", args, 3, expr);
                return Math.abs(args[0]) > 1e-12 ? args[1] : args[2];
            }),
            Map.entry("rand", (args, expr) -> {
                if (args.length == 0) {
                    return ThreadLocalRandom.current().nextDouble();
                }
                if (args.length == 2) {
                    double lo = Math.min(args[0], args[1]);
                    double hi = Math.max(args[0], args[1]);
                    return lo == hi ? lo : ThreadLocalRandom.current().nextDouble(lo, hi);
                }
                throw new ExpressionException("Function 'rand' expects 0 or 2 arguments", expr);
            }),
            Map.entry("random", (args, expr) -> {
                if (args.length == 0) {
                    return ThreadLocalRandom.current().nextDouble();
                }
                if (args.length == 2) {
                    double lo = Math.min(args[0], args[1]);
                    double hi = Math.max(args[0], args[1]);
                    return lo == hi ? lo : ThreadLocalRandom.current().nextDouble(lo, hi);
                }
                throw new ExpressionException("Function 'random' expects 0 or 2 arguments", expr);
            })
    );

    private MathFunctions() {}

    public static Double constant(String name) {
        return CONSTANTS.get(name.toLowerCase(Locale.ROOT));
    }

    public static MathFunction function(String name) {
        return FUNCTIONS.get(name.toLowerCase(Locale.ROOT));
    }

    private static MathFunction unary(java.util.function.DoubleUnaryOperator op) {
        return (args, expr) -> {
            if (args.length != 1) {
                throw new ExpressionException("Expected 1 argument, got " + args.length, expr);
            }
            return op.applyAsDouble(args[0]);
        };
    }

    private static MathFunction binary(java.util.function.DoubleBinaryOperator op) {
        return (args, expr) -> {
            if (args.length != 2) {
                throw new ExpressionException("Expected 2 arguments, got " + args.length, expr);
            }
            return op.applyAsDouble(args[0], args[1]);
        };
    }

    private static void requireArity(String name, double[] args, int expected, String expr) {
        if (args.length != expected) {
            throw new ExpressionException("Function '" + name + "' requires " + expected + " arguments, got " + args.length, expr);
        }
    }
}
