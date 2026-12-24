package dev.mythicexpansion.aura;

import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.projectile.MissileEngine;
import dev.mythicexpansion.modules.projectile.OrbitalEngine;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class AuraOrbitalMissileTest {

    private static World fakeWorld() {
        Object[] self = new Object[1];
        self[0] = Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> args != null && args.length == 1 && args[0] == self[0];
                    case "hashCode" -> System.identityHashCode(self[0]);
                    case "toString" -> "FakeWorld";
                    case "getName" -> "world";
                    default -> null;
                }
        );
        return (World) self[0];
    }

    @Test
    void auraStacksRefreshDurationAndExpiresWithFakeClock() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID target = UUID.randomUUID();

        AuraEngine.AuraConfig cfg = new AuraEngine.AuraConfig(
                "AmethystMark",
                40, // 2.0s
                10,
                3,
                0,
                "", "", "", "", "",
                true, false, false
        );

        AuraEngine.ActiveAura a1 = engine.applyAura(target, cfg, null, null);
        assertNotNull(a1);
        assertTrue(engine.hasAura(target, "amethystmark"));
        assertEquals(1, engine.getStacks(target, "AMETHYSTMARK"));
        assertEquals(2.0, engine.getRemainingSeconds(target, "amethystmark"), 1e-6);

        // Advance 1s, stack to 2 and verify duration refreshes to 2.0s from new time
        clock.addAndGet(1_000L);
        engine.applyAura(target, cfg, null, null);
        assertEquals(2, engine.getStacks(target, "amethystmark"));
        assertEquals(2.0, engine.getRemainingSeconds(target, "amethystmark"), 1e-6);

        // Stack twice more — clamped at maxStacks=3
        engine.applyAura(target, cfg, null, null);
        engine.applyAura(target, cfg, null, null);
        assertEquals(3, engine.getStacks(target, "amethystmark"));
        assertEquals(1, engine.getActiveCount());

        // Advance past expiration -> auto-removed on read
        clock.addAndGet(2_000L);
        assertFalse(engine.hasAura(target, "amethystmark"));
        assertEquals(0, engine.getStacks(target, "amethystmark"));
        assertEquals(0.0, engine.getRemainingSeconds(target, "amethystmark"), 1e-6);
        assertEquals(0, engine.getActiveCount());
    }

    @Test
    void auraChargesDepleteAndAutoRemove() {
        AtomicLong clock = new AtomicLong(5_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID target = UUID.randomUUID();

        AuraEngine.AuraConfig cfg = new AuraEngine.AuraConfig(
                "shield_charges", 200, 10, 1, 2,
                "", "", "", "", "",
                true, false, false
        );

        engine.applyAura(target, cfg, null, null);
        assertTrue(engine.hasAura(target, "shield_charges"));
        assertTrue(engine.consumeCharge(target, "shield_charges"));
        assertTrue(engine.hasAura(target, "shield_charges"));
        assertTrue(engine.consumeCharge(target, "shield_charges"));
        assertFalse(engine.hasAura(target, "shield_charges"));
        assertFalse(engine.consumeCharge(target, "shield_charges"));
    }

    @Test
    void auraCancelsOnDamageAndMoveAndManualRemove() {
        AtomicLong clock = new AtomicLong(0L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID target = UUID.randomUUID();
        World world = fakeWorld();
        Location start = new Location(world, 0.0, 64.0, 0.0);

        AuraEngine.AuraConfig dmgCfg = new AuraEngine.AuraConfig(
                "channel_dmg", 200, 5, 1, 0,
                "", "", "", "", "",
                true, true, false
        );
        AuraEngine.AuraConfig moveCfg = new AuraEngine.AuraConfig(
                "channel_move", 200, 5, 1, 0,
                "", "", "", "", "",
                true, false, true
        );
        AuraEngine.AuraConfig steadyCfg = new AuraEngine.AuraConfig(
                "steady", 200, 5, 1, 0,
                "", "", "", "", "",
                true, false, false
        );

        engine.applyAura(target, dmgCfg, null, start);
        engine.applyAura(target, moveCfg, null, start);
        engine.applyAura(target, steadyCfg, null, start);
        assertEquals(3, engine.getActiveCount());

        // Tiny jitter (<= 0.2 blocks) should NOT cancel move aura
        engine.onEntityMoved(target, new Location(world, 0.1, 64.0, 0.1));
        assertTrue(engine.hasAura(target, "channel_move"));

        // Moving 1 block cancels only channel_move
        engine.onEntityMoved(target, new Location(world, 1.0, 64.0, 0.0));
        assertFalse(engine.hasAura(target, "channel_move"));
        assertTrue(engine.hasAura(target, "channel_dmg"));
        assertTrue(engine.hasAura(target, "steady"));

        // Damage cancels only channel_dmg
        engine.onEntityDamaged(target);
        assertFalse(engine.hasAura(target, "channel_dmg"));
        assertTrue(engine.hasAura(target, "steady"));

        // Manual removal clears steady
        assertTrue(engine.removeAura(target, "steady", false));
        assertFalse(engine.removeAura(target, "steady", false));
        assertEquals(0, engine.getActiveCount());
    }

    @Test
    void auraEvaluateTickReturnsAllOutcomes() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID target = UUID.randomUUID();
        AuraEngine.AuraConfig cfg = new AuraEngine.AuraConfig(
                "eval_test", 20, 5, 1, 2,
                "", "", "", "", "",
                true, false, false
        );
        AuraEngine.ActiveAura aura = engine.applyAura(target, cfg, null, null);

        assertEquals(AuraEngine.TickOutcome.CONTINUE, AuraEngine.evaluateTick(aura, 1_500L, false));
        assertEquals(AuraEngine.TickOutcome.TERMINATED, AuraEngine.evaluateTick(aura, 1_500L, true));
        assertEquals(AuraEngine.TickOutcome.TERMINATED, AuraEngine.evaluateTick(null, 1_500L, false));
        assertEquals(AuraEngine.TickOutcome.EXPIRED, AuraEngine.evaluateTick(aura, 2_000L, false));

        aura.remainingCharges = 0;
        assertEquals(AuraEngine.TickOutcome.CHARGES_DEPLETED, AuraEngine.evaluateTick(aura, 1_500L, false));
    }

    @Test
    void orbitalGeometryComputesExpectedOffsetsAndAngleSteps() {
        Vector east = OrbitalEngine.computeOrbitOffset(3.0, 0.0, 1.5);
        assertEquals(3.0, east.getX(), 1e-9);
        assertEquals(1.5, east.getY(), 1e-9);
        assertEquals(0.0, east.getZ(), 1e-9);

        Vector south = OrbitalEngine.computeOrbitOffset(3.0, Math.PI / 2.0, -0.5);
        assertEquals(0.0, south.getX(), 1e-9);
        assertEquals(-0.5, south.getY(), 1e-9);
        assertEquals(3.0, south.getZ(), 1e-9);

        assertEquals(Math.PI, OrbitalEngine.angleStepPerTick(3600.0), 1e-9);
    }

    @Test
    void missileSteeringSnapsAtZeroInertiaAndCurvesAtHighInertia() {
        Vector current = new Vector(1.0, 0.0, 0.0);
        Vector toTarget = new Vector(0.0, 0.0, 10.0);

        Vector snapped = MissileEngine.steerVelocity(current, toTarget, 2.0, 0.0);
        assertEquals(0.0, snapped.getX(), 1e-9);
        assertEquals(0.0, snapped.getY(), 1e-9);
        assertEquals(2.0, snapped.getZ(), 1e-9);

        Vector curved = MissileEngine.steerVelocity(current, toTarget, 2.0, 0.9);
        assertEquals(2.0, curved.length(), 1e-9);
        assertTrue(curved.getX() > curved.getZ(), "High inertia should stay mostly along current heading");
        assertTrue(curved.getZ() > 0.0, "High inertia should still curve toward target");
    }
}
