package dev.mythicexpansion.drop;

import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.drop.DropAmountEngine;
import dev.mythicexpansion.modules.drop.MxMathDrop;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.core.config.MythicLineConfigImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests Math and Placeholder resolution in Drop Table Amounts and Chances (P-007 & P-008).
 */
class DropAmountEngineTest {

    private VariableResolver newResolver() {
        return new VariableResolver(
                ExpressionEngine.defaultEngine(),
                new VariableStore(),
                new PlaceholderApiBridge(false)
        );
    }

    @Test
    void evaluatesDynamicDropAmountsWithDropCasterAndTriggerPlaceholders() {
        VariableResolver resolver = newResolver();
        DropAmountEngine engine = new DropAmountEngine(resolver);

        VariableContext ctx = VariableContext.builder()
                .casterVar("level", 12)
                .dropVar("level", 12)
                .dropVar("bias", 1.5)
                .triggerVar("luck", 2)
                .build();

        int amount = engine.evaluateAmount("1 + floor(<caster.level> / 4) + <trigger.luck>", ctx, 1, 64, 1.0);
        assertEquals(6, amount);

        // Respects upper clamp
        int capped = engine.evaluateAmount("<drop.level> * 100", ctx, 1, 16, 1.0);
        assertEquals(16, capped);

        // Handles division by zero and negative results safely
        assertEquals(1, engine.evaluateAmount("-50", ctx, 1, 64, 1.0));
        assertEquals(0, engine.evaluateAmount("10 / 0", ctx, 0, 64, 1.0));
    }

    @Test
    void evaluatesDynamicDropChancesDeterministically() {
        DropAmountEngine engine = new DropAmountEngine(newResolver());
        VariableContext ctx = VariableContext.builder().dropVar("level", 5).build();

        // chance = 0.25 + 5 * 0.05 = 0.50
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        assertTrue(engine.rollChance("0.25 + <drop.level> * 0.05", ctx, () -> {
            calls.incrementAndGet();
            return 0.49;
        }));
        assertEquals(1, calls.get());
        assertFalse(engine.rollChance("0.25 + <drop.level> * 0.05", ctx, () -> {
            calls.incrementAndGet();
            return 0.51;
        }));
        assertEquals(2, calls.get());
        assertTrue(engine.rollChance("0.0001", ctx, () -> {
            calls.incrementAndGet();
            return 0.0;
        }));
        assertEquals(3, calls.get());
        assertFalse(engine.rollChance("0.9999", ctx, () -> {
            calls.incrementAndGet();
            return 0.99999;
        }));
        assertEquals(4, calls.get());
        assertFalse(engine.rollChance("-1", ctx, () -> 0.0));
        assertTrue(engine.rollChance("2.0", ctx, () -> 0.99));
        assertTrue(engine.rollChance("", ctx, null));
        assertDoesNotThrow(() -> engine.rollChance("0.5", ctx, null));
    }

    @Test
    void parsesMxMathDropFromRealMythicLineConfig() {
        VariableResolver resolver = newResolver();
        DropAmountEngine engine = new DropAmountEngine(resolver);

        var cfg = new MythicLineConfigImpl("mxDrop{item=TempestBlade;amount=1+floor(<caster.level|1>/5);min=1;max=8;chance=0.75}");
        MxMathDrop drop = new MxMathDrop(engine, resolver, cfg, "");

        assertEquals("1+floor(<caster.level|1>/5)", drop.getAmountExpr());
        assertEquals("0.75", drop.getChanceExpr());
        assertEquals(1, drop.getMinAmount());
        assertEquals(8, drop.getMaxAmount());
    }
}
