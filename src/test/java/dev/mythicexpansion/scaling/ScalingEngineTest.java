package dev.mythicexpansion.scaling;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.scaling.ScalingEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScalingEngineTest {

    @Test
    void scalesHealthAndDamageByLevelWithClamping() {
        ScalingEngine engine = new ScalingEngine(ExpressionEngine.defaultEngine(), PluginConfig.defaults());

        // Default health eq: base * (1 + (level - 1) * 0.15)
        // Level 1 -> unchanged (100)
        assertEquals(100.0, engine.computeScaledHealth("Goblin", 100.0, 1.0, 1.0, 10.0, 0.0), 1e-9);
        // Level 11 -> 100 * (1 + 10 * 0.15) = 250
        assertEquals(250.0, engine.computeScaledHealth("Goblin", 100.0, 11.0, 1.0, 10.0, 0.0), 1e-9);

        // Default damage eq: base * (1 + (level - 1) * 0.10)
        // Level 6 -> 20 * (1 + 5 * 0.10) = 30
        assertEquals(30.0, engine.computeScaledDamage("Goblin", 20.0, 6.0, 1.0, 100.0, 0.0), 1e-9);

        // Extreme level clamps to maxHealth (1,000,000)
        assertEquals(1_000_000.0, engine.computeScaledHealth("Boss", 500_000.0, 1000.0, 1.0, 10.0, 0.0), 1e-9);
    }
}
