package dev.mythicexpansion.damage;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.damage.*;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DamageEngineTest {

    @Test
    void calculatesElementalResistanceCritAndAbsorption() {
        DamageEngine engine = new DamageEngine(PluginConfig.defaults());
        DamageModifierProfile profile = new DamageModifierProfile(
                Map.of("FIRE", 0.5, "ICE", 1.5),
                Set.of("VOID"),
                Map.of("ICE", 25.0)
        );

        // Fire damage: 100 * 1.0 * 0.5 = 50
        DamageCalculationRequest fireReq = new DamageCalculationRequest(
                100.0, DamageElement.FIRE, 1.0, 0.0, 1.5, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult fireRes = engine.calculate(fireReq, profile, () -> 0.9);
        assertEquals(50.0, fireRes.finalDamage(), 1e-9);
        assertFalse(fireRes.critical());
        assertFalse(fireRes.immune());

        // Ice crit damage: 100 * 1.0 * 1.5 (vuln) * 2.0 (crit) = 300 - 25 absorb = 275
        DamageCalculationRequest iceReq = new DamageCalculationRequest(
                100.0, DamageElement.ICE, 1.0, 1.0, 2.0, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult iceRes = engine.calculate(iceReq, profile, () -> 0.1);
        assertEquals(275.0, iceRes.finalDamage(), 1e-9);
        assertEquals(25.0, iceRes.absorbedAmount(), 1e-9);
        assertTrue(iceRes.critical());

        // Void immunity -> 0 damage
        DamageCalculationRequest voidReq = new DamageCalculationRequest(
                999.0, DamageElement.VOID, 1.0, 1.0, 3.0, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult voidRes = engine.calculate(voidReq, profile, () -> 0.0);
        assertTrue(voidRes.immune());
        assertEquals(0.0, voidRes.finalDamage(), 1e-9);
    }

    @Test
    void guardsAgainstRecursiveDamageLoops() {
        DamageEventGuard guard = new DamageEventGuard();
        UUID victim = UUID.randomUUID();
        AtomicInteger executions = new AtomicInteger();

        guard.runGuarded(victim, () -> {
            executions.incrementAndGet();
            assertTrue(guard.isGuarded(victim));
            // Recursive re-entry for same victim is ignored
            guard.runGuarded(victim, executions::incrementAndGet);
        });

        assertEquals(1, executions.get());
        assertFalse(guard.isGuarded(victim));
    }
}
