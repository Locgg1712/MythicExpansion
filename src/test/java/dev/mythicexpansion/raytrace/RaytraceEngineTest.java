package dev.mythicexpansion.raytrace;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.worldedit.MxWorldEditMechanics;
import dev.mythicexpansion.modules.worldedit.WorldEditOperationLimiter;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class RaytraceEngineTest {

    @Test
    void detectsRayAabbIntersectionDistanceAndMisses() {
        BoundingBox targetBox = new BoundingBox(5.0, 0.0, -1.0, 7.0, 2.0, 1.0);
        double hitDist = RaytraceEngine.intersectRayAabb(new Vector(0, 1, 0), new Vector(1, 0, 0), targetBox, 20.0);
        assertEquals(5.0, hitDist, 1e-6);

        double missDist = RaytraceEngine.intersectRayAabb(new Vector(0, 1, 0), new Vector(0, 1, 0), targetBox, 20.0);
        assertEquals(-1.0, missDist, 1e-6);

        double outOfRange = RaytraceEngine.intersectRayAabb(new Vector(0, 1, 0), new Vector(1, 0, 0), targetBox, 3.0);
        assertEquals(-1.0, outOfRange, 1e-6);

        // Headshot detection: upper 25% of [0.0, 2.0] is Y >= 1.5
        assertTrue(RaytraceEngine.isHeadshot(1.75, targetBox));
        assertFalse(RaytraceEngine.isHeadshot(1.0, targetBox));

        // Entity-vs-block priority along the same ray
        BoundingBox wallBehind = new BoundingBox(8.0, 0.0, -1.0, 9.0, 3.0, 1.0);
        BoundingBox wallInFront = new BoundingBox(2.0, 0.0, -1.0, 3.0, 3.0, 1.0);
        assertTrue(RaytraceEngine.isEntityBeforeBlock(new Vector(0, 1, 0), new Vector(1, 0, 0), targetBox, wallBehind, 20.0));
        assertFalse(RaytraceEngine.isEntityBeforeBlock(new Vector(0, 1, 0), new Vector(1, 0, 0), targetBox, wallInFront, 20.0));

        // FluidCollisionMode parsing
        assertEquals(RaytraceEngine.FluidCollisionMode.NEVER, RaytraceEngine.FluidCollisionMode.parse("NEVER"));
        assertEquals(RaytraceEngine.FluidCollisionMode.SOURCE_ONLY, RaytraceEngine.FluidCollisionMode.parse("source_only"));
        assertEquals(RaytraceEngine.FluidCollisionMode.ALWAYS, RaytraceEngine.FluidCollisionMode.parse("always"));
    }

    @Test
    void enforcesWorldEditLimitsAndPreventsPathTraversal(@TempDir Path tempDir) throws Exception {
        AtomicLong now = new AtomicLong(10_000L);
        WorldEditOperationLimiter limiter = new WorldEditOperationLimiter(PluginConfig.defaults(), now::get);
        UUID caster = UUID.randomUUID();

        assertTrue(limiter.validateAndAcquire(caster, 8, 4913).allowed());
        // Cooldown active immediately after
        assertFalse(limiter.validateAndAcquire(caster, 4, 100).allowed());
        // Advance clock past cooldown
        now.addAndGet(2_000L);
        assertTrue(limiter.validateAndAcquire(caster, 4, 100).allowed());
        // Oversized radius rejected
        now.addAndGet(2_000L);
        assertFalse(limiter.validateAndAcquire(caster, 100, 100).allowed());
        // Oversized block volume rejected
        assertFalse(limiter.validateAndAcquire(caster, 5, 999_999).allowed());

        // Path traversal check
        Files.writeString(tempDir.resolve("arena.schem"), "dummy");
        File valid = MxWorldEditMechanics.MxPasteSchematicMechanic.resolveSchematicFile(tempDir.toString(), "arena");
        assertNotNull(valid);
        assertNull(MxWorldEditMechanics.MxPasteSchematicMechanic.resolveSchematicFile(tempDir.toString(), "../../etc/passwd"));
    }
}
