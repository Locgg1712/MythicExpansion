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
            double p99Micros,
            double maxMicros
    ) {}

    private static final class RingBuffer {
        final long[] samples = new long[RING_SIZE];
        int writeIdx;
        int filled;
        long totalCount;
        long maxNanos;

        synchronized void add(long nanos) {
            long val = Math.max(0L, nanos);
            samples[writeIdx] = val;
            writeIdx = (writeIdx + 1) % RING_SIZE;
            if (filled < RING_SIZE) filled++;
            totalCount++;
            if (val > maxNanos) maxNanos = val;
        }

        synchronized EngineMetrics snapshot(String name) {
            if (filled == 0) {
                return new EngineMetrics(name, 0L, 0.0, 0.0, 0.0);
            }
            long[] copy = Arrays.copyOf(samples, filled);
            long sum = 0L;
            for (long v : copy) sum += v;
            Arrays.sort(copy);
            int p99Index = Math.min(filled - 1, Math.max(0, (int) Math.ceil(filled * 0.99) - 1));
            double avgUs = (sum / (double) filled) / 1000.0;
            double p99Us = copy[p99Index] / 1000.0;
            double maxUs = maxNanos / 1000.0;
            return new EngineMetrics(name, totalCount, avgUs, p99Us, maxUs);
        }
    }

    private final Map<String, RingBuffer> buffers = new ConcurrentHashMap<>();

    public void recordNanos(String engine, long durationNanos) {
        if (engine == null || engine.isBlank()) {
            return;
        }
        buffers.computeIfAbsent(engine, k -> new RingBuffer()).add(durationNanos);
    }

    public EngineMetrics snapshot(String engine) {
        RingBuffer rb = buffers.get(engine);
        if (rb == null) {
            return new EngineMetrics(engine, 0L, 0.0, 0.0, 0.0);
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
