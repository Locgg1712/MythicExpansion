package dev.mythicexpansion.modules.projectile;

import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Per-leg state machine for mid-flight chain projectiles supporting both {@link ChainMode#HOMING}
 * (physical flight preserving exact configured speed with mid-flight retargeting on target loss)
 * and {@link ChainMode#INSTANT} (instantaneous hop chaining), strict visited-target exclusion,
 * remaining distance budgets, and a one-shot completion latch so {@code onEndSkill} fires at most once.
 */
public final class ChainProjectileState {

    public enum ChainMode {
        HOMING,
        INSTANT;

        public static ChainMode parse(String raw) {
            if (raw == null || raw.isBlank()) return INSTANT;
            return switch (raw.trim().toUpperCase(java.util.Locale.ROOT)) {
                case "HOMING", "PROJECTILE", "FLIGHT", "SEEK" -> HOMING;
                default -> INSTANT;
            };
        }
    }

    public enum FinishReason {
        NONE,
        MAX_HOPS,
        NO_TARGET,
        OUT_OF_RANGE,
        TARGET_LOST
    }

    public record TargetSnapshot(UUID id, String worldName, Vector position, boolean alive) {}

    public record StepResult(
            boolean hitCurrentTarget,
            UUID hitTargetId,
            boolean retargeted,
            UUID newTargetId,
            boolean finishedNow,
            FinishReason finishReason
    ) {}

    private final ChainMode mode;
    private String worldName;
    private Vector position;
    private Vector velocity;
    private final double speed;
    private final double hitRadius;
    private final double chainRadius;
    private final int maxHops;
    private final boolean allowRetargetOnTargetLoss;
    private final boolean allowRehit;
    private double remainingDistance;
    private int completedHops;
    private UUID currentTargetId;
    private final Set<UUID> visitedIds = new LinkedHashSet<>();
    private boolean ended;
    private FinishReason finishReason = FinishReason.NONE;

    public ChainProjectileState(
            ChainMode mode,
            String worldName,
            Vector startPosition,
            UUID initialTargetId,
            Vector initialTargetPosition,
            double speed,
            double hitRadius,
            double chainRadius,
            double maxTravelDistance,
            int maxHops,
            boolean allowRetargetOnTargetLoss,
            boolean allowRehit
    ) {
        this.mode = mode != null ? mode : ChainMode.HOMING;
        this.worldName = worldName != null ? worldName : "world";
        this.position = startPosition != null ? startPosition.clone() : new Vector();
        this.speed = Math.max(0.05, speed);
        this.hitRadius = Math.max(0.1, hitRadius);
        this.chainRadius = Math.max(0.5, chainRadius);
        this.remainingDistance = Math.max(0.0, maxTravelDistance);
        this.maxHops = Math.max(1, maxHops);
        this.allowRetargetOnTargetLoss = allowRetargetOnTargetLoss;
        this.allowRehit = allowRehit;
        this.currentTargetId = initialTargetId;
        this.velocity = computeVelocityToward(this.position, initialTargetPosition, this.speed);
    }

    /**
     * Advances the projectile by one simulation step against current candidate snapshots.
     * Preserves exact configured {@code speed} on steering and retargeting, never re-hits
     * already visited targets when {@code allowRehit == false}, and guarantees {@code finishedNow}
     * is {@code true} strictly once over the projectile's lifetime.
     */
    public StepResult step(Collection<TargetSnapshot> candidates) {
        return step(findById(candidates, currentTargetId), ignoredPos -> candidates);
    }

    /**
     * Advances the projectile by one simulation step using direct lookup of the currently locked target
     * and lazy candidate discovery invoked strictly when retargeting after target loss (centered at
     * current position) or selecting the next chain hop after impact (centered at the hit position).
     */
    public StepResult step(
            TargetSnapshot currentTarget,
            java.util.function.Function<Vector, Collection<TargetSnapshot>> candidateLookup
    ) {
        if (ended) {
            return new StepResult(false, null, false, null, false, finishReason);
        }

        TargetSnapshot current = currentTarget;
        boolean retargeted = false;
        UUID newTargetId = null;

        if (current == null || !current.alive() || !sameWorld(current.worldName())) {
            if (!allowRetargetOnTargetLoss) {
                return finish(false, null, false, null, FinishReason.TARGET_LOST);
            }
            Collection<TargetSnapshot> retargetCandidates = candidateLookup != null
                    ? candidateLookup.apply(position.clone())
                    : java.util.List.of();
            TargetSnapshot replacement = findNearestUnvisited(retargetCandidates, position);
            if (replacement == null) {
                return finish(false, null, false, null, FinishReason.NO_TARGET);
            }
            current = replacement;
            currentTargetId = replacement.id();
            velocity = computeVelocityToward(position, replacement.position(), speed);
            retargeted = true;
            newTargetId = replacement.id();
        }

        Vector targetPos = current.position();
        double distToTarget = position.distance(targetPos);

        if (mode == ChainMode.INSTANT) {
            if (distToTarget > remainingDistance + 1e-9) {
                return finish(false, null, retargeted, newTargetId, FinishReason.OUT_OF_RANGE);
            }
            remainingDistance = Math.max(0.0, remainingDistance - distToTarget);
            position = targetPos.clone();
            return registerImpact(current, candidateLookup, retargeted, newTargetId);
        }

        // HOMING flight mode: advance up to configured speed without exceeding remainingDistance.
        double moveDist = Math.min(speed, distToTarget);
        if (moveDist > remainingDistance + 1e-9) {
            Vector dir = computeVelocityToward(position, targetPos, 1.0);
            position = position.clone().add(dir.multiply(remainingDistance));
            remainingDistance = 0.0;
            return finish(false, null, retargeted, newTargetId, FinishReason.OUT_OF_RANGE);
        }

        velocity = computeVelocityToward(position, targetPos, speed);
        Vector stepVec = velocity.clone().normalize().multiply(moveDist);
        position = position.clone().add(stepVec);
        remainingDistance = Math.max(0.0, remainingDistance - moveDist);

        if (position.distance(targetPos) <= hitRadius) {
            return registerImpact(current, candidateLookup, retargeted, newTargetId);
        }
        if (remainingDistance <= 1e-9) {
            return finish(false, null, retargeted, newTargetId, FinishReason.OUT_OF_RANGE);
        }
        return new StepResult(false, null, retargeted, newTargetId, false, FinishReason.NONE);
    }

    private StepResult registerImpact(
            TargetSnapshot hit,
            java.util.function.Function<Vector, Collection<TargetSnapshot>> candidateLookup,
            boolean retargeted,
            UUID retargetedId
    ) {
        if (!allowRehit) {
            visitedIds.add(hit.id());
        }
        completedHops++;
        if (completedHops >= maxHops) {
            currentTargetId = null;
            return finish(true, hit.id(), retargeted, retargetedId, FinishReason.MAX_HOPS);
        }
        Vector searchCenter = hit.position() != null ? hit.position().clone() : position.clone();
        Collection<TargetSnapshot> nextCandidates = candidateLookup != null
                ? candidateLookup.apply(searchCenter.clone())
                : java.util.List.of();
        TargetSnapshot next = findNearestUnvisited(nextCandidates, searchCenter);
        if (next == null) {
            currentTargetId = null;
            return finish(true, hit.id(), retargeted, retargetedId, FinishReason.NO_TARGET);
        }
        if (remainingDistance <= 1e-9) {
            currentTargetId = null;
            return finish(true, hit.id(), retargeted, retargetedId, FinishReason.OUT_OF_RANGE);
        }
        currentTargetId = next.id();
        velocity = computeVelocityToward(position, next.position(), speed);
        return new StepResult(true, hit.id(), retargeted, retargetedId, false, FinishReason.NONE);
    }

    private StepResult finish(
            boolean hit,
            UUID hitId,
            boolean retargeted,
            UUID newTargetId,
            FinishReason reason
    ) {
        ended = true;
        finishReason = reason;
        return new StepResult(hit, hitId, retargeted, newTargetId, true, reason);
    }

    private TargetSnapshot findById(Collection<TargetSnapshot> candidates, UUID id) {
        if (candidates == null || id == null) return null;
        for (TargetSnapshot t : candidates) {
            if (t != null && id.equals(t.id())) {
                return t;
            }
        }
        return null;
    }

    private TargetSnapshot findNearestUnvisited(Collection<TargetSnapshot> candidates, Vector origin) {
        if (candidates == null || origin == null) return null;
        double maxSq = chainRadius * chainRadius;
        return candidates.stream()
                .filter(t -> t != null && t.alive() && t.position() != null && sameWorld(t.worldName()))
                .filter(t -> allowRehit || !visitedIds.contains(t.id()))
                .filter(t -> t.id() != null && !t.id().equals(currentTargetId))
                .filter(t -> origin.distanceSquared(t.position()) <= maxSq)
                .min(Comparator.comparingDouble(t -> origin.distanceSquared(t.position())))
                .orElse(null);
    }

    private boolean sameWorld(String other) {
        return worldName == null || other == null || worldName.equals(other);
    }

    private static Vector computeVelocityToward(Vector from, Vector to, double speed) {
        if (from == null || to == null) {
            return new Vector(speed, 0.0, 0.0);
        }
        Vector delta = to.clone().subtract(from);
        if (delta.lengthSquared() < 1e-12) {
            return new Vector(speed, 0.0, 0.0);
        }
        return delta.normalize().multiply(speed);
    }

    public ChainMode getMode() { return mode; }
    public Vector getPosition() { return position.clone(); }
    public Vector getVelocity() { return velocity.clone(); }
    public double getSpeed() { return speed; }
    public double getRemainingDistance() { return remainingDistance; }
    public int getCompletedHops() { return completedHops; }
    public UUID getCurrentTargetId() { return currentTargetId; }
    public Set<UUID> getVisitedIds() { return Set.copyOf(visitedIds); }
    public boolean isEnded() { return ended; }
    public FinishReason getFinishReason() { return finishReason; }
}
