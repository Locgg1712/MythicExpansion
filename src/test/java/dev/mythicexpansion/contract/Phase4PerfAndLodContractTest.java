package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.compat.SafeParticleSpawner;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.modules.ai.AsyncAiSnapshotExecutor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class Phase4PerfAndLodContractTest {

    @Test
    void profilerTracksP50P95P99TargetsAndAllocatedBytes() {
        EngineProfiler profiler = new EngineProfiler();
        for (int i = 1; i <= 20; i++) {
            profiler.recordNanos("aura", i * 1_000L);
        }
        profiler.recordTargetsScanned("aura", 120L);
        profiler.recordTargetsScanned("aura", 80L);
        profiler.recordAllocatedBytes("aura", 4096L);

        EngineProfiler.EngineMetrics m = profiler.snapshot("aura");
        assertEquals(20L, m.totalSamples());
        assertEquals(10.0, m.p50Micros(), 1e-6);
        assertEquals(19.0, m.p95Micros(), 1e-6);
        assertEquals(20.0, m.p99Micros(), 1e-6);
        assertEquals(20.0, m.maxMicros(), 1e-6);
        assertEquals(200L, m.targetsScanned());
        assertEquals(4096L, m.allocatedBytes());

        String summary = profiler.formatSummary();
        assertTrue(summary.contains("p50=10.0us"));
        assertTrue(summary.contains("p95=19.0us"));
        assertTrue(summary.contains("targets=200"));
        assertTrue(summary.contains("alloc=4096B"));

        profiler.reset();
        assertEquals("No engine samples recorded.", profiler.formatSummary());
    }

    @Test
    void asyncAiGuardRejectsDeadMobWorldChangeStaleTickAndInvalidTarget() {
        UUID target = UUID.randomUUID();

        assertEquals("MOB_DEAD", AsyncAiSnapshotExecutor.validateResult(
                Optional.of(target), false, "world", "world", 10, 11, 5, id -> true).reason());
        assertEquals("WORLD_CHANGED", AsyncAiSnapshotExecutor.validateResult(
                Optional.of(target), true, "world", "dungeon", 10, 11, 5, id -> true).reason());
        assertEquals("STALE_RESULT", AsyncAiSnapshotExecutor.validateResult(
                Optional.of(target), true, "world", "world", 10, 20, 5, id -> true).reason());
        assertEquals("EMPTY_CANDIDATE", AsyncAiSnapshotExecutor.validateResult(
                Optional.empty(), true, "world", "world", 10, 12, 5, id -> true).reason());
        assertEquals("TARGET_INVALID", AsyncAiSnapshotExecutor.validateResult(
                Optional.of(target), true, "world", "world", 10, 12, 5, id -> false).reason());

        var ok = AsyncAiSnapshotExecutor.validateResult(
                Optional.of(target), true, "world", "world", 10, 12, 5, id -> true);
        assertTrue(ok.accepted());
        assertEquals(Optional.of(target), ok.targetId());
        assertEquals("OK", ok.reason());
    }

    @Test
    void particleLodAttenuatesDistantDecorationsButNeverCriticalWarnings() {
        // Near distance: 100% preserved
        assertEquals(20, SafeParticleSpawner.computeLodParticleCount(20, 4.0 * 4.0, 12.0, 48.0, false));
        // Mid distance (halfway between 12 and 48 => 30): ~50%
        int mid = SafeParticleSpawner.computeLodParticleCount(20, 30.0 * 30.0, 12.0, 48.0, false);
        assertEquals(10, mid);
        // Far distance >= 48: culled to 0
        assertEquals(0, SafeParticleSpawner.computeLodParticleCount(20, 60.0 * 60.0, 12.0, 48.0, false));
        // Critical warning telegraph: NEVER attenuated even at 100 blocks
        assertEquals(20, SafeParticleSpawner.computeLodParticleCount(20, 100.0 * 100.0, 12.0, 48.0, true));
        // Zero base count stays 0
        assertEquals(0, SafeParticleSpawner.computeLodParticleCount(0, 1.0, 12.0, 48.0, true));
    }
}
