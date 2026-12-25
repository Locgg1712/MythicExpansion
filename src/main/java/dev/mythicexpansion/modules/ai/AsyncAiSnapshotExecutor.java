package dev.mythicexpansion.modules.ai;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToDoubleFunction;

/**
 * Zero-NMS Snapshot -> Async Compute -> Sync Apply executor for expensive AI candidate scoring.
 * Never touches Bukkit/Paper entities from worker threads; callers capture immutable snapshots on
 * the owning thread and apply the selected target UUID back on the owning thread.
 */
public final class AsyncAiSnapshotExecutor {

    public record CandidateSnapshot(
            UUID id,
            double x,
            double y,
            double z,
            double health,
            double maxHealth,
            boolean player
    ) {
        public double distanceSquared(double ox, double oy, double oz) {
            double dx = x - ox;
            double dy = y - oy;
            double dz = z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private final ExecutorService executor;
    private final int workerThreads;

    public AsyncAiSnapshotExecutor(int workerThreads) {
        this.workerThreads = Math.max(1, Math.min(8, workerThreads));
        AtomicInteger idx = new AtomicInteger(1);
        this.executor = Executors.newFixedThreadPool(this.workerThreads, r -> {
            Thread t = new Thread(r, "mx-ai-snapshot-" + idx.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
    }

    public CompletableFuture<Optional<UUID>> selectBestAsync(
            List<CandidateSnapshot> snapshots,
            ToDoubleFunction<CandidateSnapshot> scorer
    ) {
        if (snapshots == null || snapshots.isEmpty() || scorer == null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        List<CandidateSnapshot> copy = List.copyOf(snapshots);
        return CompletableFuture.supplyAsync(() -> {
            CandidateSnapshot best = null;
            double bestScore = Double.POSITIVE_INFINITY;
            for (CandidateSnapshot s : copy) {
                double score = scorer.applyAsDouble(s);
                if (Double.isFinite(score) && score < bestScore) {
                    bestScore = score;
                    best = s;
                }
            }
            return best != null ? Optional.of(best.id()) : Optional.empty();
        }, executor);
    }

    public CompletableFuture<Optional<UUID>> selectNearestAsync(
            List<CandidateSnapshot> snapshots,
            double originX,
            double originY,
            double originZ
    ) {
        return selectBestAsync(snapshots, s -> s.distanceSquared(originX, originY, originZ));
    }

    public int getWorkerThreads() {
        return workerThreads;
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
