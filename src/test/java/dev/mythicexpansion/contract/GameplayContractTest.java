package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.damage.*;
import dev.mythicexpansion.modules.damage.DamageModifierProfile.ModifierRule;
import dev.mythicexpansion.modules.drop.DropAmountEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.BouncePhysics;
import dev.mythicexpansion.modules.variable.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static dev.mythicexpansion.modules.damage.DamageModifierProfile.ModifierOperation.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class GameplayContractTest {
    private final VariableResolver resolver = new VariableResolver(
            ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false));
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), PLAYER = new UUID(0, 3);

    @ParameterizedTest
    @CsvSource({"0.249999, true, 45", "0.25, false, 28", "0.8, false, 28"})
    void orderedDamageAndBonus(double roll, boolean critical, double expected) {
        // Base 20. Add before multiply regardless of declaration order: (20+4)*2*0.5 = 24.
        // Crit doubles, absorb 3, cap at 38, then add ICE 7. VOID is immune.
        var profile = new DamageModifierProfile(Map.of("fire", .5, "ICE", .5), Set.of("VOID"),
                Map.of("FIRE", 3.0), List.of(new ModifierRule("*", MULTIPLY, 2),
                new ModifierRule("fire", ADD, 4), new ModifierRule("ICE", ADD, 99),
                new ModifierRule("*", MAX, 38)));
        var request = new DamageCalculationRequest(10, DamageElement.FIRE, 2, .25, 2,
                false, false, false, PLAYER, A, "hit",
                Map.of(DamageElement.ICE, 7.0, DamageElement.VOID, 100.0),
                Map.of(DamageElement.ICE, 2.0), Set.of(" Boss "));
        var result = new DamageEngine(PluginConfig.defaults()).calculate(request, profile, () -> roll);
        assertEquals(20, result.rawDamage());
        assertEquals(3, result.absorbedAmount());
        assertEquals(critical, result.critical());
        assertEquals(expected, result.finalDamage());
        assertEquals(Map.of(DamageElement.ICE, 7.0), result.bonusBreakdown());
        assertEquals(Set.of("boss"), result.tags());
        assertEquals(PLAYER, result.attackerId());
        assertEquals(A, result.victimId());
    }

    @Test
    void stormLordPhasesAndThreatAreIsolatedAcrossFights() {
        var clock = new AtomicLong(1000);
        var engine = new AiAndBossEngine(null, PluginConfig.defaults(), null, null, clock::get);
        var phases = AiAndBossEngine.parsePhasesSpec("phase1:100,phase2:60:StormLordPhase2,phase3:25:StormLordEnrage");
        for (UUID boss : List.of(A, B)) engine.configureBossPhases(boss, phases);
        assertTrue(engine.evaluateBossPhase(A, 60.001).isEmpty());
        assertEquals(new AiAndBossEngine.PhaseTransition("phase1", "phase2", "StormLordPhase2"),
                engine.evaluateBossPhase(A, 60).orElseThrow());
        clock.addAndGet(1250);
        assertTrue(engine.evaluateBossPhase(A, 59).isEmpty());
        assertEquals(1.25, engine.getPhaseElapsedSeconds(A));
        assertEquals("StormLordEnrage", engine.evaluateBossPhase(A, 25).orElseThrow().transitionSkill());
        assertEquals(0, engine.getPhaseElapsedSeconds(A));
        assertEquals("phase1", engine.getCurrentPhase(B));
        engine.addThreat(A, PLAYER, 10);
        engine.addThreat(B, PLAYER, 7);
        engine.clearEntity(A);
        assertTrue(engine.getTopThreat(A).isEmpty());
        assertEquals("none", engine.getCurrentPhase(A));
        assertEquals(7, engine.getThreat(B, PLAYER));
        engine.clearEntity(PLAYER);
        assertTrue(engine.getTopThreat(B).isEmpty());
    }

    @Test
    void siblingsNeverShareValuesEvenWhenAnExpressionIsCached() {
        var root = ParameterScope.root(Map.of("Damage", "20"));
        var defaults = Map.of("damage", "5");
        var child = root.createChild(Map.of("damage", "35"), defaults, true);
        var inherited = root.createChild(Map.of(), defaults, true);
        var detached = root.createChild(Map.of(), defaults, false);
        for (var scope : List.of(child, inherited, detached, root, child)) {
            var ctx = VariableContext.builder().parameterScope(scope).build();
            int expected = scope == child ? 70 : scope == detached ? 10 : 40;
            assertEquals(expected, resolver.resolveDouble("<param.damage> * 2", ctx, -1));
        }
    }

    @ParameterizedTest
    @CsvSource({"-3,-1,64,0", "2.49,1,64,2", "2.5,1,64,3", "200,1,64,64",
            "1,7,3,7", "9000,0,9000,6400", "9999,8000,9000,6400"})
    void dropBoundsAreEnforced(String expr, int min, int max, int expected) {
        assertEquals(expected, new DropAmountEngine(resolver).evaluateAmount(
                expr, VariableContext.builder().build(), min, max, 0));
    }

    @Test
    void chanceBoundariesDoNotConsumeUnnecessaryRandomNumbers() {
        var drops = new DropAmountEngine(resolver);
        var ctx = VariableContext.builder().build();
        assertEquals(2, DropAmountEngine.clampAmount(Double.NaN, 2, 3));
        assertEquals(6400, DropAmountEngine.clampAmount(1e25, 1, 9999));
        assertTrue(drops.rollChance(" ", ctx, () -> fail("blank consumes RNG")));
        assertFalse(drops.rollChance("0", ctx, () -> fail("zero consumes RNG")));
        assertTrue(drops.rollChance("1", ctx, () -> fail("one consumes RNG")));
        assertFalse(drops.rollChance("0.5", ctx, () -> .5));
        assertTrue(drops.rollChance("0.5", ctx, () -> Math.nextDown(.5)));
    }

    @Test
    void projectileInvariantsAcrossSeededTrajectories() {
        var random = new Random(5140);
        for (int i = 0; i < 512; i++) {
            var v = vector(random);
            var n = vector(random);
            var original = v.clone();
            var normal = n.clone();
            String label = "seed=5140 i=" + i + " v=" + v + " n=" + n;
            var reflected = BouncePhysics.reflect(v, n, .8, .75);
            assertEquals(v.length() * .6, reflected.length(), 1e-9, label);
            assertEquals(-.6 * v.dot(n), reflected.dot(n), 1e-9, label);
            var twice = BouncePhysics.reflect(reflected, n, 1, 1);
            assertEquals(0, twice.distance(v.clone().multiply(.6)), 1e-9, label);
            var homing = BouncePhysics.steerHoming(v, new Vector(), n, random.nextDouble());
            assertEquals(v.length(), homing.length(), 1e-9, label);
            assertEquals(original, v, label);
            assertEquals(normal, n, label);
        }
    }

    private static Vector vector(Random r) {
        return new Vector(r.nextDouble(-4, 4), r.nextDouble(-4, 4), r.nextDouble(-4, 4));
    }
}
