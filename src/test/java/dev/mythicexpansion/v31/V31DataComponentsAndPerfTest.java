package dev.mythicexpansion.v31;

import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.modules.item.ItemAttributeEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemRarity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class V31DataComponentsAndPerfTest {

    @Test
    void supportedComponentKeysContainsAll16Keys() {
        List<String> keys = ItemAttributeEngine.supportedComponentKeys();
        assertEquals(16, keys.size());
        assertTrue(keys.containsAll(List.of(
                "CustomModelData",
                "MaxDamage",
                "Unbreakable",
                "EnchantmentGlintOverride",
                "Consumable",
                "AttackRange",
                "BreakSound",
                "BlocksAttacks",
                "DeathProtection",
                "Equippable",
                "Tool",
                "Weapon",
                "HideTooltip",
                "Rarity",
                "MaxStackSize",
                "FireResistant"
        )));
    }

    @Test
    void componentParsersHandleBooleansRaritySlotsAndExpressions() {
        assertTrue(ItemAttributeEngine.parseComponentBool("true"));
        assertTrue(ItemAttributeEngine.parseComponentBool("YES"));
        assertTrue(ItemAttributeEngine.parseComponentBool("1"));
        assertFalse(ItemAttributeEngine.parseComponentBool("false"));
        assertFalse(ItemAttributeEngine.parseComponentBool(""));
        assertFalse(ItemAttributeEngine.parseComponentBool(null));

        assertEquals(ItemRarity.EPIC, ItemAttributeEngine.parseRarity("EPIC"));
        assertEquals(ItemRarity.RARE, ItemAttributeEngine.parseRarity("rare"));
        assertEquals(ItemRarity.COMMON, ItemAttributeEngine.parseRarity("unknown_rarity"));

        assertEquals(EquipmentSlot.HEAD, ItemAttributeEngine.parseEquipmentSlot("HEAD"));
        assertEquals(EquipmentSlot.CHEST, ItemAttributeEngine.parseEquipmentSlot("CHEST"));
        assertEquals(EquipmentSlot.HAND, ItemAttributeEngine.parseEquipmentSlot("MAINHAND"));

        ExpressionEngine expr = new ExpressionEngine(512, 256, 32, 0.0);
        VariableResolver resolver = new VariableResolver(expr, new VariableStore(), null);
        ItemAttributeEngine engine = new ItemAttributeEngine(resolver);
        VariableContext ctx = VariableContext.empty();

        assertEquals(4.5, engine.evaluateComponentDouble("3.0 + 1.5", ctx, 0.5, 64.0, 1.0), 1e-6);
        assertEquals(64.0, engine.evaluateComponentDouble("120.0", ctx, 0.5, 64.0, 1.0), 1e-6);
        assertEquals(0.5, engine.evaluateComponentDouble("-5.0", ctx, 0.5, 64.0, 1.0), 1e-6);
        assertEquals(2.5, engine.evaluateComponentDouble("1 + (", ctx, 0.5, 64.0, 2.5), 1e-6);
        assertEquals(2.5, engine.evaluateComponentDouble("   ", ctx, 0.5, 64.0, 2.5), 1e-6);
    }

    @Test
    void engineProfilerTracksAvgP99MaxRingWrapAndReset() {
        EngineProfiler profiler = new EngineProfiler();
        EngineProfiler.EngineMetrics empty = profiler.snapshot("bullet");
        assertEquals(0L, empty.totalSamples());
        assertEquals(0.0, empty.avgMicros());

        // Record 100 samples (> RING_SIZE = 64) to verify ring wrap & persistent max
        profiler.recordNanos("aura", 500_000L); // 500 us max (will be wrapped out of ring)
        for (int i = 1; i <= 100; i++) {
            profiler.recordNanos("aura", i * 1_000L); // 1..100 us
        }
        EngineProfiler.EngineMetrics snap = profiler.snapshot("aura");
        assertEquals(101L, snap.totalSamples());
        // Last 64 samples are 37..100 -> mean is (37 + 100) / 2 = 68.5 us
        assertEquals(68.5, snap.avgMicros(), 1e-6);
        assertEquals(100.0, snap.p99Micros(), 1e-6);
        assertEquals(500.0, snap.maxMicros(), 1e-6);

        profiler.recordNanos("bullet", 25_000L);
        Map<String, EngineProfiler.EngineMetrics> all = profiler.snapshotAll();
        assertEquals(2, all.size());
        assertTrue(all.containsKey("aura"));
        assertTrue(all.containsKey("bullet"));

        profiler.reset();
        assertTrue(profiler.snapshotAll().isEmpty());
        assertEquals(0L, profiler.snapshot("aura").totalSamples());
    }

    @Test
    void tpsGuardHelpersComputeThrottleAndLoadShedding() {
        assertEquals(1, EngineProfiler.computeThrottleMultiplier(20.0, 18.0, 15.0));
        assertEquals(1, EngineProfiler.computeThrottleMultiplier(18.0, 18.0, 15.0));
        assertEquals(2, EngineProfiler.computeThrottleMultiplier(16.5, 18.0, 15.0));
        assertEquals(4, EngineProfiler.computeThrottleMultiplier(12.0, 18.0, 15.0));
        assertEquals(1, EngineProfiler.computeThrottleMultiplier(Double.NaN, 18.0, 15.0));

        assertFalse(EngineProfiler.shouldShedLoad(19.5, 15.0));
        assertFalse(EngineProfiler.shouldShedLoad(15.0, 15.0));
        assertTrue(EngineProfiler.shouldShedLoad(14.2, 15.0));
        assertFalse(EngineProfiler.shouldShedLoad(0.0, 15.0));
    }
}
