package dev.mythicexpansion.math;

import dev.mythicexpansion.modules.math.CompiledExpression;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.math.ExpressionException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionEngineTest {

    private final ExpressionEngine engine = ExpressionEngine.defaultEngine();

    @Test
    void evaluatesArithmeticAndPrecedence() {
        assertEquals(14.0, engine.evaluateDouble("2 + 3 * 4", Map.of()), 1e-9);
        assertEquals(20.0, engine.evaluateDouble("(2 + 3) * 4", Map.of()), 1e-9);
        assertEquals(512.0, engine.evaluateDouble("2 ^ 3 ^ 2", Map.of()), 1e-9);
        assertEquals(2.0, engine.evaluateDouble("17 % 5", Map.of()), 1e-9);
        assertEquals(-7.0, engine.evaluateDouble("-3 + -4", Map.of()), 1e-9);
        assertEquals(0.125, engine.evaluateDouble("2 ^ -3", Map.of()), 1e-9);
    }

    @Test
    void evaluatesFunctionsAndConstants() {
        assertEquals(8.0, engine.evaluateDouble("sqrt(16) * 2", Map.of()), 1e-9);
        assertEquals(5.0, engine.evaluateDouble("clamp(12, 0, 5)", Map.of()), 1e-9);
        assertEquals(10.0, engine.evaluateDouble("max(3, 10, 7)", Map.of()), 1e-9);
        assertEquals(3.0, engine.evaluateDouble("min(3, 10, 7)", Map.of()), 1e-9);
        assertEquals(Math.PI, engine.evaluateDouble("pi", Map.of()), 1e-9);
        assertEquals(4.0, engine.evaluateDouble("floor(4.9)", Map.of()), 1e-9);
        assertEquals(5.0, engine.evaluateDouble("ceil(4.1)", Map.of()), 1e-9);
        assertEquals(1.0, engine.evaluateDouble("sin(pi / 2)", Map.of()), 1e-9);
    }

    @Test
    void resolvesBracketedPlaceholdersAndVariables() {
        Map<String, Double> vars = Map.of("caster.level", 5.0, "health", 100.0);
        assertEquals(50.0, engine.evaluateDouble("<caster.level>*10", vars), 1e-9);
        assertEquals(45.0, engine.evaluateDouble("(20+<caster.level>*5)", vars), 1e-9);
        assertEquals(20.0, engine.evaluateDouble("sqrt(health)*2", vars), 1e-9);
    }

    @Test
    void handlesDivisionByZeroSafely() {
        ExpressionEngine customFallback = new ExpressionEngine(64, 256, 32, -1.0);
        assertEquals(-1.0, customFallback.evaluateDouble("10 / 0", Map.of()), 1e-9);
        assertEquals(-1.0, customFallback.evaluateDouble("10 % 0", Map.of()), 1e-9);
        assertEquals(0.0, engine.evaluateDouble("10 / (5 - 5)", Map.of()), 1e-9);
    }

    @Test
    void cachesCompiledExpressions() {
        engine.clearCache();
        CompiledExpression a = engine.compile("20 + <caster.level> * 5");
        CompiledExpression b = engine.compile("20 + <caster.level> * 5");
        assertSame(a, b);
        assertEquals(1, engine.cacheSize());
    }

    @Test
    void rejectsInvalidExpressionsWithDiagnostics() {
        ExpressionException unclosed = assertThrows(ExpressionException.class, () -> engine.compile("(1 + 2"));
        assertTrue(unclosed.getMessage().contains("Missing closing ')'"));
        assertTrue(unclosed.isParseError());

        ExpressionException unknownFn = assertThrows(ExpressionException.class, () -> engine.compile("nope(5)"));
        assertTrue(unknownFn.getMessage().contains("Unknown function"));
        assertTrue(unknownFn.isParseError());

        assertThrows(ExpressionException.class, () -> engine.compile(""));
    }

    @Test
    void supportsTwoArgRoundAndEnforcesOperationBudget() {
        assertEquals(3.14, engine.evaluateDouble("round(3.14159, 2)", Map.of()), 1e-9);
        assertEquals(3.142, engine.evaluateDouble("round(3.14159, 3)", Map.of()), 1e-9);

        ExpressionEngine tight = new ExpressionEngine(64, 512, 64, 0.0, 16);
        String manyOps = "1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1+1";
        ExpressionException evalEx = assertThrows(ExpressionException.class, () -> tight.evaluateDouble(manyOps, Map.of()));
        assertTrue(evalEx.isEvalError());
        assertTrue(evalEx.getMessage().contains("maximum operation limit"));
    }
}
