package dev.mythicexpansion.v3;

import dev.mythicexpansion.core.integration.MythicMobsComponentRegistrar;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.cinematic.CameraPath;
import dev.mythicexpansion.modules.cinematic.CameraPoint;
import dev.mythicexpansion.modules.cinematic.CinematicEngine;
import dev.mythicexpansion.modules.cinematic.Easing;
import dev.mythicexpansion.modules.pin.PinDefinition;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.projectile.BulletEngine;
import org.bukkit.util.Vector;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class V3BulletCameraPinFoliaTest {

    @Test
    void bulletPhysicsAndDisplayScaleClampProperly() {
        Vector next = BulletEngine.stepPosition(new Vector(0, 10, 0), new Vector(2, 0, 0), 0.1);
        assertEquals(2.0, next.getX(), 1e-6);
        assertEquals(9.9, next.getY(), 1e-6);

        Vector3f clampedHigh = BulletEngine.computeDisplayScale(50.0);
        assertEquals(8.0f, clampedHigh.x, 1e-6f);
        Vector3f clampedLow = BulletEngine.computeDisplayScale(0.0);
        assertEquals(0.05f, clampedLow.x, 1e-6f);
    }

    @Test
    void cinematicEasingAngleWrapAndPathSamplingWork(@TempDir Path tempDir) {
        assertEquals(0.0, Easing.LINEAR.apply(0.0), 1e-6);
        assertEquals(0.25, Easing.EASE_IN.apply(0.5), 1e-6);
        assertEquals(0.75, Easing.EASE_OUT.apply(0.5), 1e-6);
        assertEquals(0.5, Easing.EASE_IN_OUT.apply(0.5), 1e-6);

        // Shortest-arc wrap from 350 -> 10 passes through 0
        float midYaw = CameraPoint.lerpAngle(350.0f, 10.0f, 0.5);
        assertEquals(0.0f, ((midYaw % 360.0f) + 360.0f) % 360.0f, 1e-3f);

        CameraPath path = new CameraPath("intro", "world", List.of(
                new CameraPoint(0, 10, 0, 0, 0, 20, Easing.LINEAR),
                new CameraPoint(20, 30, 0, 90, 10, 20, Easing.LINEAR)
        ), true, true);
        assertEquals(20, path.totalDurationTicks());
        CameraPoint mid = path.sampleAtTick(10);
        assertEquals(10.0, mid.x(), 1e-6);
        assertEquals(20.0, mid.y(), 1e-6);
        assertEquals(45.0f, mid.yaw(), 1e-3f);

        CinematicEngine engine = new CinematicEngine(null, Logger.getAnonymousLogger());
        int loaded = engine.loadFromDirectory(tempDir.resolve("cinematics"), true);
        assertEquals(1, loaded);
        assertTrue(engine.getPath("example_cinematic").isPresent());
    }

    @Test
    void pinDefinitionsAndPersistenceRoundTripWork(@TempDir Path tempDir) {
        PinDefinition.PinLocation loc = new PinDefinition.PinLocation("BossSpawn", "world", 10, 64, 20);
        assertEquals("bossspawn", loc.id());
        assertEquals(25.0, loc.distanceSquared(13, 68, 20), 1e-6);

        PinDefinition.PinRegion region = PinDefinition.PinRegion.fromCenter("Arena", "world", 0, 64, 0, 10);
        assertTrue(region.contains("world", 5, 70, -5));
        assertFalse(region.contains("world_nether", 0, 64, 0));
        assertFalse(region.contains("world", 15, 64, 0));

        Path pinsFile = tempDir.resolve("pins.yml");
        PinEngine writer = new PinEngine(Logger.getAnonymousLogger());
        writer.load(pinsFile);
        writer.setLocation(loc);
        writer.setRegion(region);
        writer.save();

        PinEngine reader = new PinEngine(Logger.getAnonymousLogger());
        int loaded = reader.load(pinsFile);
        assertEquals(2, loaded);
        assertTrue(reader.getLocation("bossspawn").isPresent());
        assertTrue(reader.getRegion("arena").isPresent());
    }

    @Test
    void schedulerAdapterSupportsPaperAndFoliaModes() {
        assertFalse(SchedulerAdapter.detectFolia());
        assertEquals("PAPER_SINGLE_MAIN", new SchedulerAdapter(false).modeName());
        assertEquals("FOLIA_REGIONIZED", new SchedulerAdapter(true).modeName());
        assertSame(SchedulerAdapter.CancellableTask.NOOP,
                new SchedulerAdapter(false).runGlobalRepeating(null, () -> {}, 1L, 1L));
    }

    @Test
    void componentRegistryRegistersAllV3ComponentsWithoutCollisions() {
        ComponentRegistry registry = new ComponentRegistry(Logger.getAnonymousLogger());
        new MythicMobsComponentRegistrar(null).populateDescriptors(registry);

        for (String mech : List.of(
                "mxMeleeIf", "mxArrowIf", "mxBowIf", "mxCrossbowIf", "mxMoveWithinIf",
                "mxHeal", "mxPotion", "mxParticle", "mxSound", "mxTeleport", "mxVelocity",
                "mxBullet", "mxCamera", "mxPin", "mxDash"
        )) {
            assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, mech).isPresent(),
                    "Missing mechanic descriptor: " + mech);
        }

        // Verify mxVelocity maps to mxVelocity (not mxDash)
        var vel = registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxVelocity").orElseThrow();
        assertEquals("mxVelocity", vel.canonicalName());

        for (String tgt : List.of("mxFilter", "mxEntitiesNearPin", "mxBlocksInPinRegion")) {
            assertTrue(registry.find(ComponentDescriptor.ComponentType.TARGETER, tgt).isPresent(),
                    "Missing targeter descriptor: " + tgt);
        }
    }
}
