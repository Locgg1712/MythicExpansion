package dev.mythicexpansion.core.perf;

import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight zero-allocation ring-buffer profiler tracking tick execution times
 * (average, p99, max in microseconds) across MythicExpansion engines, plus pure TPS Guard helpers.
 */
public final class EngineProfiler {

    public static final int RING_SIZE = 64;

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

    private final Map<String, RingBuffer> buffers = new ConcurrentHashMap<>();

    public void recordNanos(String engine, long durationNanos) {
        if (engine == null || engine.isBlank()) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).add(durationNanos);
    }

    public void recordTargetsScanned(String engine, long count) {
        if (engine == null || engine.isBlank() || count <= 0L) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).addTargets(count);
    }

    public void recordAllocatedBytes(String engine, long bytes) {
        if (engine == null || engine.isBlank() || bytes <= 0L) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).addBytes(bytes);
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

    public String formatSummary() {
        Map<String, EngineMetrics> all = snapshotAll();
        if (all.isEmpty()) {
            return "No engine samples recorded.";
        }
        StringBuilder sb = new StringBuilder();
        for (EngineMetrics m : all.values()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(String.format(java.util.Locale.ROOT,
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
