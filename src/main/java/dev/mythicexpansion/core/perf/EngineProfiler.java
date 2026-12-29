package dev.mythicexpansion.core.perf;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Lightweight zero-allocation ring-buffer profiler tracking tick execution times
 * (average, p50, p95, p99, max in microseconds) across MythicExpansion engines and skills,
 * MSPT snapshots, active resource counts, benchmark comparison, and pure TPS Guard helpers.
 */
public final class EngineProfiler {

    public static final int RING_SIZE = 64;
    public static final int MAX_TRACKED_SKILLS = 512;

    public record EngineMetrics(
            String engine,
            long totalSamples,
            double avgMicros,
            double p50Micros,
            double p95Micros,
            double p99Micros,
            double maxMicros,
            long targetsScanned,
            long allocatedBytes
    ) {
        public EngineMetrics(
                String engine,
                long totalSamples,
                double avgMicros,
                double p99Micros,
                double maxMicros
        ) {
            this(engine, totalSamples, avgMicros, avgMicros, p99Micros, p99Micros, maxMicros, 0L, 0L);
        }
    }

    public record MsptSnapshot(
            long samples,
            double avgMspt,
            double p50Mspt,
            double p95Mspt,
            double p99Mspt,
            double maxMspt
    ) {}

    public record ResourceSnapshot(
            int activeProjectiles,
            int activeBullets,
            int activeTasks,
            int activeModels,
            int activeHitboxSessions
    ) {
        public static final ResourceSnapshot EMPTY = new ResourceSnapshot(0, 0, 0, 0, 0);
    }

    public record BenchmarkReport(
            String label,
            String jdkVersion,
            boolean profilingEnabled,
            MsptSnapshot mspt,
            Map<String, EngineMetrics> engines,
            Map<String, EngineMetrics> skills,
            ResourceSnapshot resources
    ) {}

    private static final class RingBuffer {
        final long[] samples = new long[RING_SIZE];
        int writeIdx;
        int filled;
        long totalCount;
        long maxNanos;
        long targetsScanned;
        long allocatedBytes;

        synchronized void add(long nanos) {
            long val = Math.max(0L, nanos);
            samples[writeIdx] = val;
            writeIdx = (writeIdx + 1) % RING_SIZE;
            if (filled < RING_SIZE) filled++;
            totalCount++;
            if (val > maxNanos) maxNanos = val;
        }

        synchronized void addTargets(long count) {
            if (count > 0L) targetsScanned += count;
        }

        synchronized void addBytes(long bytes) {
            if (bytes > 0L) allocatedBytes += bytes;
        }

        synchronized void clear() {
            Arrays.fill(samples, 0L);
            writeIdx = 0;
            filled = 0;
            totalCount = 0L;
            maxNanos = 0L;
            targetsScanned = 0L;
            allocatedBytes = 0L;
        }

        synchronized EngineMetrics snapshot(String name) {
            if (filled == 0) {
                return new EngineMetrics(name, 0L, 0.0, 0.0, 0.0, 0.0, 0.0, targetsScanned, allocatedBytes);
            }
            long[] copy = Arrays.copyOf(samples, filled);
            long sum = 0L;
            for (long v : copy) sum += v;
            Arrays.sort(copy);
            int p50Index = percentileIndex(filled, 0.50);
            int p95Index = percentileIndex(filled, 0.95);
            int p99Index = percentileIndex(filled, 0.99);
            double avgUs = (sum / (double) filled) / 1000.0;
            return new EngineMetrics(
                    name,
                    totalCount,
                    avgUs,
                    copy[p50Index] / 1000.0,
                    copy[p95Index] / 1000.0,
                    copy[p99Index] / 1000.0,
                    maxNanos / 1000.0,
                    targetsScanned,
                    allocatedBytes
            );
        }

        private static int percentileIndex(int n, double pct) {
            return Math.min(n - 1, Math.max(0, (int) Math.ceil(n * pct) - 1));
        }
    }

    private volatile boolean enabled = true;
    private final Map<String, RingBuffer> buffers = new ConcurrentHashMap<>();
    private final Map<String, RingBuffer> skillBuffers = new ConcurrentHashMap<>();
    private final RingBuffer tickBuffer = new RingBuffer();
    private volatile Supplier<ResourceSnapshot> resourceSupplier = () -> ResourceSnapshot.EMPTY;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setResourceSnapshotSupplier(Supplier<ResourceSnapshot> supplier) {
        this.resourceSupplier = supplier != null ? supplier : () -> ResourceSnapshot.EMPTY;
    }

    public void recordNanos(String engine, long durationNanos) {
        if (!enabled || engine == null || engine.isBlank()) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).add(durationNanos);
    }

    public void recordTargetsScanned(String engine, long count) {
        if (!enabled || engine == null || engine.isBlank() || count <= 0L) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).addTargets(count);
    }

    public void recordAllocatedBytes(String engine, long bytes) {
        if (!enabled || engine == null || engine.isBlank() || bytes <= 0L) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).addBytes(bytes);
    }

    public void recordSkillExecution(String skillName, long durationNanos, long targetsScanned) {
        if (!enabled || skillName == null || skillName.isBlank()) {
            return;
        }
        RingBuffer rb = skillBuffers.get(skillName);
        if (rb == null) {
            if (skillBuffers.size() >= MAX_TRACKED_SKILLS) {
                return;
            }
            rb = skillBuffers.computeIfAbsent(skillName, k -> new RingBuffer());
        }
        rb.add(durationNanos);
        if (targetsScanned > 0L) {
            rb.addTargets(targetsScanned);
        }
    }

    public void recordTickDurationNanos(long durationNanos) {
        if (!enabled) {
            return;
        }
        tickBuffer.add(durationNanos);
    }

    public EngineMetrics snapshot(String engine) {
        RingBuffer rb = buffers.get(engine);
        if (rb == null) {
            return new EngineMetrics(engine, 0L, 0.0, 0.0, 0.0, 0.0, 0.0, 0L, 0L);
        }
        return rb.snapshot(engine);
    }

    public Map<String, EngineMetrics> snapshotAll() {
        Map<String, EngineMetrics> out = new TreeMap<>();
        for (Map.Entry<String, RingBuffer> entry : buffers.entrySet()) {
            out.put(entry.getKey(), entry.getValue().snapshot(entry.getKey()));
        }
        return out;
    }

    public EngineMetrics snapshotSkill(String skillName) {
        RingBuffer rb = skillBuffers.get(skillName);
        if (rb == null) {
            return new EngineMetrics(skillName, 0L, 0.0, 0.0, 0.0, 0.0, 0.0, 0L, 0L);
        }
        return rb.snapshot(skillName);
    }

    public Map<String, EngineMetrics> snapshotSkills() {
        Map<String, EngineMetrics> out = new TreeMap<>();
        for (Map.Entry<String, RingBuffer> entry : skillBuffers.entrySet()) {
            out.put(entry.getKey(), entry.getValue().snapshot(entry.getKey()));
        }
        return out;
    }

    public MsptSnapshot snapshotMspt() {
        EngineMetrics raw = tickBuffer.snapshot("tick");
        return new MsptSnapshot(
                raw.totalSamples(),
                raw.avgMicros() / 1000.0,
                raw.p50Micros() / 1000.0,
                raw.p95Micros() / 1000.0,
                raw.p99Micros() / 1000.0,
                raw.maxMicros() / 1000.0
        );
    }

    public ResourceSnapshot snapshotResources() {
        Supplier<ResourceSnapshot> sup = this.resourceSupplier;
        if (sup == null) {
            return ResourceSnapshot.EMPTY;
        }
        try {
            ResourceSnapshot snap = sup.get();
            return snap != null ? snap : ResourceSnapshot.EMPTY;
        } catch (Exception ignored) {
            return ResourceSnapshot.EMPTY;
        }
    }

    public BenchmarkReport captureBenchmarkReport(String label) {
        return new BenchmarkReport(
                label == null || label.isBlank() ? "snapshot" : label,
                System.getProperty("java.version", "unknown"),
                enabled,
                snapshotMspt(),
                Map.copyOf(snapshotAll()),
                Map.copyOf(snapshotSkills()),
                snapshotResources()
        );
    }

    public static String formatBenchmarkComparison(BenchmarkReport before, BenchmarkReport after) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "Benchmark [%s -> %s] JDK=%s (beforeEnabled=%s, afterEnabled=%s)%n",
                before.label(), after.label(), after.jdkVersion(),
                before.profilingEnabled(), after.profilingEnabled()));
        sb.append(String.format(Locale.ROOT,
                "MSPT avg: %.2fms -> %.2fms (%+.2fms) | p50: %.2fms -> %.2fms (%+.2fms) | p95: %.2fms -> %.2fms (%+.2fms)%n",
                before.mspt().avgMspt(), after.mspt().avgMspt(), after.mspt().avgMspt() - before.mspt().avgMspt(),
                before.mspt().p50Mspt(), after.mspt().p50Mspt(), after.mspt().p50Mspt() - before.mspt().p50Mspt(),
                before.mspt().p95Mspt(), after.mspt().p95Mspt(), after.mspt().p95Mspt() - before.mspt().p95Mspt()));

        appendMetricsDiff(sb, "Engine", before.engines(), after.engines());
        appendMetricsDiff(sb, "Skill", before.skills(), after.skills());
        return sb.toString().stripTrailing();
    }

    private static void appendMetricsDiff(
            StringBuilder sb,
            String kind,
            Map<String, EngineMetrics> beforeMap,
            Map<String, EngineMetrics> afterMap
    ) {
        Set<String> keys = new LinkedHashSet<>();
        keys.addAll(beforeMap.keySet());
        keys.addAll(afterMap.keySet());
        for (String key : keys) {
            EngineMetrics b = beforeMap.getOrDefault(key, new EngineMetrics(key, 0L, 0.0, 0.0, 0.0, 0.0, 0.0, 0L, 0L));
            EngineMetrics a = afterMap.getOrDefault(key, new EngineMetrics(key, 0L, 0.0, 0.0, 0.0, 0.0, 0.0, 0L, 0L));
            sb.append(String.format(Locale.ROOT,
                    "- %s %s: p50 %.1fus -> %.1fus (%+.1fus) | p95 %.1fus -> %.1fus (%+.1fus)%n",
                    kind, key,
                    b.p50Micros(), a.p50Micros(), a.p50Micros() - b.p50Micros(),
                    b.p95Micros(), a.p95Micros(), a.p95Micros() - b.p95Micros()));
        }
    }

    public String formatSummary() {
        Map<String, EngineMetrics> all = snapshotAll();
        if (all.isEmpty()) {
            return "No engine samples recorded.";
        }
        StringBuilder sb = new StringBuilder();
        for (EngineMetrics m : all.values()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(String.format(Locale.ROOT,
                    "- %s: n=%d avg=%.1fus p50=%.1fus p95=%.1fus p99=%.1fus max=%.1fus targets=%s alloc=%s",
                    m.engine(), m.totalSamples(), m.avgMicros(), m.p50Micros(), m.p95Micros(),
                    m.p99Micros(), m.maxMicros(),
                    m.targetsScanned() > 0L ? String.valueOf(m.targetsScanned()) : "n/a",
                    m.allocatedBytes() > 0L ? m.allocatedBytes() + "B" : "n/a"));
        }
        return sb.toString();
    }

    public void reset() {
        buffers.clear();
        skillBuffers.clear();
        tickBuffer.clear();
    }

    /**
     * Computes a tick-interval throttle multiplier based on current server TPS.
     */
    public static int computeThrottleMultiplier(double currentTps, double warnTps, double criticalTps) {
        if (!Double.isFinite(currentTps) || currentTps <= 0.0) {
            return 1;
        }
        if (currentTps >= warnTps) {
            return 1;
        }
        if (currentTps >= criticalTps) {
            return 2;
        }
        return 4;
    }

    /**
     * Returns true when server TPS is critically low and non-essential work should be shed.
     */
    public static boolean shouldShedLoad(double currentTps, double criticalTps) {
        return Double.isFinite(currentTps) && currentTps > 0.0 && currentTps < criticalTps;
    }
}
