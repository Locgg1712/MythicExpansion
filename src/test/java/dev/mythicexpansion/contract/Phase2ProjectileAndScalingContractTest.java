package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ChainProjectileState;
import dev.mythicexpansion.modules.scaling.MobScalingListener;
import dev.mythicexpansion.modules.scaling.ScalingEngine;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class Phase2ProjectileAndScalingContractTest {

    @Test
    void homingChainRetargetsToCMidFlightPreservingSpeedWithoutRehittingAAndEndsOnce() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();

        ChainProjectileState state = new ChainProjectileState(
                ChainProjectileState.ChainMode.HOMING,
                "world",
                new Vector(0, 0, 0),
                a,
                new Vector(2, 0, 0),
                2.0,   // speed per step
                0.6,   // hitRadius
                15.0,  // chainRadius
                40.0,  // maxTravelDistance
                3,     // maxHops
                true,  // allowRetargetOnTargetLoss
                false  // allowRehit
        );

        // Step 1: hit A at (2,0,0), automatically locks onto nearest unvisited B at (10,0,0)
        var s1 = state.step(List.of(
                new ChainProjectileState.TargetSnapshot(a, "world", new Vector(2, 0, 0), true),
                new ChainProjectileState.TargetSnapshot(b, "world", new Vector(10, 0, 0), true),
                new ChainProjectileState.TargetSnapshot(c, "world", new Vector(2, 0, 8), true)
        ));
        assertTrue(s1.hitCurrentTarget());
        assertEquals(a, s1.hitTargetId());
        assertEquals(b, state.getCurrentTargetId());
        assertFalse(s1.finishedNow());
        assertEquals(2.0, state.getVelocity().length(), 1e-9);

        // Step 2: fly toward B (advance 2 blocks -> (4,0,0))
        var s2 = state.step(List.of(
                new ChainProjectileState.TargetSnapshot(a, "world", new Vector(2, 0, 0), true),
                new ChainProjectileState.TargetSnapshot(b, "world", new Vector(10, 0, 0), true),
                new ChainProjectileState.TargetSnapshot(c, "world", new Vector(2, 0, 8), true)
        ));
        assertFalse(s2.hitCurrentTarget());
        assertFalse(s2.finishedNow());
        assertEquals(4.0, state.getPosition().getX(), 1e-6);

        // Step 3: B disappears mid-flight! Projectile must retarget to C (never A), keep exact speed 2.0
        var s3 = state.step(List.of(
                new ChainProjectileState.TargetSnapshot(a, "world", new Vector(2, 0, 0), true),
                new ChainProjectileState.TargetSnapshot(c, "world", new Vector(2, 0, 8), true)
        ));
        assertTrue(s3.retargeted());
        assertEquals(c, s3.newTargetId());
        assertEquals(2.0, state.getVelocity().length(), 1e-9);
        assertFalse(s3.finishedNow());

        // Fly until hitting C
        ChainProjectileState.StepResult last = s3;
        int guard = 0;
        while (!last.hitCurrentTarget() && !last.finishedNow() && guard++ < 20) {
            last = state.step(List.of(
                    new ChainProjectileState.TargetSnapshot(a, "world", new Vector(2, 0, 0), true),
                    new ChainProjectileState.TargetSnapshot(c, "world", new Vector(2, 0, 8), true)
            ));
        }
        assertTrue(last.hitCurrentTarget());
        assertEquals(c, last.hitTargetId());
        assertTrue(last.finishedNow());
        assertEquals(ChainProjectileState.FinishReason.NO_TARGET, last.finishReason());
        assertEquals(2, state.getCompletedHops());
        assertEquals(java.util.Set.of(a, c), state.getVisitedIds());

        // Calling step() again must never trigger finishedNow a second time (onEndSkill fires strictly once)
        var afterEnd = state.step(List.of(new ChainProjectileState.TargetSnapshot(c, "world", new Vector(2, 0, 8), true)));
        assertFalse(afterEnd.finishedNow());
        assertTrue(state.isEnded());
    }

    @Test
    void chainProjectileStopsOutOfRangeAndRespectsNoRetargetAndInstantMode() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        // Out of range before reaching B
        ChainProjectileState outOfRange = new ChainProjectileState(
                ChainProjectileState.ChainMode.HOMING, "world", new Vector(0, 0, 0),
                b, new Vector(20, 0, 0), 3.0, 0.5, 30.0, 5.0, 2, true, false
        );
        var r1 = outOfRange.step(List.of(new ChainProjectileState.TargetSnapshot(b, "world", new Vector(20, 0, 0), true)));
        assertFalse(r1.finishedNow());
        var r2 = outOfRange.step(List.of(new ChainProjectileState.TargetSnapshot(b, "world", new Vector(20, 0, 0), true)));
        assertTrue(r2.finishedNow());
        assertEquals(ChainProjectileState.FinishReason.OUT_OF_RANGE, r2.finishReason());
        assertEquals(0.0, outOfRange.getRemainingDistance(), 1e-9);

        // No retarget on target loss
        ChainProjectileState noRetarget = new ChainProjectileState(
                ChainProjectileState.ChainMode.HOMING, "world", new Vector(0, 0, 0),
                a, new Vector(5, 0, 0), 2.0, 0.5, 10.0, 20.0, 2, false, false
        );
        var lost = noRetarget.step(List.of(new ChainProjectileState.TargetSnapshot(b, "world", new Vector(2, 0, 0), true)));
        assertTrue(lost.finishedNow());
        assertEquals(ChainProjectileState.FinishReason.TARGET_LOST, lost.finishReason());

        // Instant mode hits A then max hops ends cleanly
        ChainProjectileState instant = new ChainProjectileState(
                ChainProjectileState.ChainMode.INSTANT, "world", new Vector(0, 0, 0),
                a, new Vector(4, 0, 0), 1.0, 0.5, 10.0, 20.0, 1, true, false
        );
        var instHit = instant.step(List.of(new ChainProjectileState.TargetSnapshot(a, "world", new Vector(4, 0, 0), true)));
        assertTrue(instHit.hitCurrentTarget());
        assertTrue(instHit.finishedNow());
        assertEquals(ChainProjectileState.FinishReason.MAX_HOPS, instHit.finishReason());
        assertEquals(ChainProjectileState.ChainMode.HOMING, ChainProjectileState.ChainMode.parse("homing"));
        assertEquals(ChainProjectileState.ChainMode.INSTANT, ChainProjectileState.ChainMode.parse(""));
    }

    @Test
    void scalingEvaluatesLevel1PreviewsAndRecomputesAcrossWorldsWithoutStacking() {
        org.bukkit.configuration.file.YamlConfiguration yaml = new org.bukkit.configuration.file.YamlConfiguration();
        yaml.set("scaling.enabled", true);
        yaml.set("scaling.default-health-equation", "base + 10 * (level - 1)");
        yaml.set("scaling.default-damage-equation", "base + 2 * (level - 1)");
        yaml.set("scaling.min-health", 1.0);
        yaml.set("scaling.max-health", 1_000_000.0);
        yaml.set("scaling.min-damage", 0.5);
        yaml.set("scaling.max-damage", 5000.0);
        yaml.set("scaling.worlds.world_a.health-equation", "base + 20 * (level - 1)");
        yaml.set("scaling.worlds.world_a.damage-equation", "base + 5");
        yaml.set("scaling.worlds.world_b.health-equation", "base + 50 * level");
        yaml.set("scaling.worlds.world_b.damage-equation", "base + 12");
        yaml.set("scaling.worlds.world_b.armor-equation", "base + 2 * level");
        yaml.set("scaling.worlds.world_b.speed-equation", "base + 0.05");
        yaml.set("scaling.mobs.Boss.health-equation", "base * 2 + 10 * (level - 1)");
        PluginConfig cfg = PluginConfig.load(yaml, null);

        ScalingEngine engine = new ScalingEngine(ExpressionEngine.defaultEngine(), cfg);

        // Acceptance: base 100, +10 per level above 1 => lvl 1 = 100, lvl 5 = 140
        assertEquals(100.0, engine.computeScaledHealth("Goblin", 100.0, 1.0, 1.0, 10.0, 0.0), 1e-9);
        assertEquals(140.0, engine.computeScaledHealth("Goblin", 100.0, 5.0, 1.0, 10.0, 0.0), 1e-9);

        // Preview range 1..5 includes level 1
        var rows = engine.previewLevels("world_b", "Goblin", 100.0, 10.0, 4.0, 0.25, 1.0, 1, 3);
        assertEquals(3, rows.size());
        assertEquals(150.0, rows.get(0).health(), 1e-9); // 100 + 50*1 at level 1!
        assertEquals(200.0, rows.get(1).health(), 1e-9);
        assertEquals(250.0, rows.get(2).health(), 1e-9);

        // Rule precedence reporting
        var bossSrc = engine.resolveEffectiveRuleSource("world_b", "Boss");
        assertEquals(ScalingEngine.RuleSource.MOB, bossSrc.health());
        assertEquals(ScalingEngine.RuleSource.WORLD, bossSrc.damage());
        var goblinDefaultSrc = engine.resolveEffectiveRuleSource("other_world", "Goblin");
        assertEquals(ScalingEngine.RuleSource.DEFAULT, goblinDefaultSrc.health());

        // No stacking on repeated apply + cross-world switch uses immutable base stats
        MobScalingListener listener = new MobScalingListener(engine, ExpressionEngine.defaultEngine());
        UUID mobId = UUID.randomUUID();
        double[] stats = {100.0, 10.0, 2.0, 0.25}; // hp, dmg, armor, speed
        java.util.function.Consumer<ScalingEngine.ScaledStats> writer = s -> {
            stats[0] = s.health();
            stats[1] = s.damage();
            stats[2] = s.armor();
            stats[3] = s.speed();
        };

        var first = listener.applyWithSnapshot(mobId, "Goblin", 3.0, 1.0, "world_a", stats[0], stats[1], stats[2], stats[3], writer);
        var second = listener.applyWithSnapshot(mobId, "Goblin", 3.0, 1.0, "world_a", stats[0], stats[1], stats[2], stats[3], writer);
        assertEquals(140.0, first.health(), 1e-9);  // 100 + 20*(3-1)
        assertEquals(140.0, second.health(), 1e-9); // repeated apply does NOT stack!
        assertEquals(140.0, stats[0], 1e-9);

        // Switching to world_b applies world_b formula strictly against immutable base (100), not 140!
        var switched = listener.applyWithSnapshot(mobId, "Goblin", 3.0, 1.0, "world_b", stats[0], stats[1], stats[2], stats[3], writer);
        assertEquals(250.0, switched.health(), 1e-9); // 100 + 50*3
        assertEquals(22.0, switched.damage(), 1e-9);  // 10 + 12
        assertEquals(8.0, switched.armor(), 1e-9);    // 2 + 2*3
        assertEquals(0.30, switched.speed(), 1e-9);   // 0.25 + 0.05
        listener.clearCache();
    }
}
