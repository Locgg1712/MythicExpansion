package dev.mythicexpansion.core.integration;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Synchronizes animated BetterModel bone positions with keyframe-scoped hitbox windows.
 * Guarantees each hit keyframe damages each target at most once and purges hitboxes
 * immediately on animation cancel, handle close, model loss, or owner cleanup.
 */
public final class ModelHitboxSyncEngine {

    public record BoneHitboxKeyframe(
            String keyframeId,
            String boneName,
            int startTick,
            int endTick,
            double radius,
            double damage,
            Consumer<LivingEntity> onHit
    ) {
        public BoneHitboxKeyframe {
            if (keyframeId == null || keyframeId.isBlank()) {
                throw new IllegalArgumentException("keyframeId must not be blank");
            }
            if (boneName == null || boneName.isBlank()) {
                throw new IllegalArgumentException("boneName must not be blank");
            }
            if (startTick < 0) {
                throw new IllegalArgumentException("startTick must be >= 0");
            }
            if (endTick < startTick) {
                throw new IllegalArgumentException("endTick must be >= startTick");
            }
            if (!Double.isFinite(radius) || radius <= 0.0) {
                throw new IllegalArgumentException("radius must be positive and finite");
            }
            if (!Double.isFinite(damage) || damage < 0.0) {
                throw new IllegalArgumentException("damage must be non-negative and finite");
            }
            Objects.requireNonNull(onHit, "onHit");
        }
    }

    @FunctionalInterface
    public interface BonePositionResolver {
        Optional<Location> resolve(String boneName);
    }

    @FunctionalInterface
    public interface TargetFinder {
        Collection<LivingEntity> findNearby(Location center, double radius);
    }

    public record SessionSummary(
            String sessionId,
            UUID ownerId,
            String modelId,
            String animation,
            int currentTick,
            int totalHits,
            boolean active
    ) {}

    private static final class HitboxSession {
        final String sessionId;
        final UUID ownerId;
        final String modelId;
        final String animation;
        final List<BoneHitboxKeyframe> keyframes;
        final int maxEndTick;
        final BonePositionResolver boneResolver;
        final TargetFinder targetFinder;
        final BooleanSupplier modelAliveCheck;
        final Map<String, Set<UUID>> hitTargetsByKeyframe = new ConcurrentHashMap<>();
        int currentTick;
        int totalHits;
        volatile boolean active = true;

        HitboxSession(
                String sessionId,
                UUID ownerId,
                String modelId,
                String animation,
                List<BoneHitboxKeyframe> keyframes,
                BonePositionResolver boneResolver,
                TargetFinder targetFinder,
                BooleanSupplier modelAliveCheck
        ) {
            this.sessionId = sessionId;
            this.ownerId = ownerId;
            this.modelId = modelId == null ? "" : modelId;
            this.animation = animation == null ? "" : animation;
            this.keyframes = List.copyOf(keyframes);
            int maxTick = 0;
            for (BoneHitboxKeyframe kf : this.keyframes) {
                if (kf.endTick() > maxTick) {
                    maxTick = kf.endTick();
                }
                hitTargetsByKeyframe.put(kf.keyframeId(), ConcurrentHashMap.newKeySet());
            }
            this.maxEndTick = maxTick;
            this.boneResolver = boneResolver;
            this.targetFinder = targetFinder;
            this.modelAliveCheck = modelAliveCheck;
        }

        int countActiveWindows() {
            if (!active) {
                return 0;
            }
            int count = 0;
            for (BoneHitboxKeyframe kf : keyframes) {
                if (currentTick >= kf.startTick() && currentTick <= kf.endTick()) {
                    count++;
                }
            }
            return count;
        }

        SessionSummary summary() {
            return new SessionSummary(sessionId, ownerId, modelId, animation, currentTick, totalHits, active);
        }
    }

    private final Logger logger;
    private final AtomicLong idSequence = new AtomicLong(1L);
    private final Map<String, HitboxSession> sessions = new ConcurrentHashMap<>();

    public ModelHitboxSyncEngine() {
        this(null);
    }

    public ModelHitboxSyncEngine(Logger logger) {
        this.logger = logger;
    }

    public String startSession(
            UUID ownerId,
            String modelId,
            String animation,
            List<BoneHitboxKeyframe> keyframes,
            BonePositionResolver boneResolver,
            TargetFinder targetFinder,
            BooleanSupplier modelAliveCheck,
            BetterModelBridge.VfxHandle boundHandle
    ) {
        if (keyframes == null || keyframes.isEmpty() || boneResolver == null) {
            return "";
        }
        if (modelAliveCheck != null && !safeCheck(modelAliveCheck)) {
            return "";
        }
        String sessionId = "mhs-" + idSequence.getAndIncrement();
        HitboxSession session = new HitboxSession(
                sessionId, ownerId, modelId, animation, keyframes, boneResolver, targetFinder, modelAliveCheck
        );
        sessions.put(sessionId, session);
        if (boundHandle != null) {
            boundHandle.onClose(() -> cancelSession(sessionId));
        }
        return sessionId;
    }

    public int tickSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return 0;
        }
        HitboxSession session = sessions.get(sessionId);
        if (session == null || !session.active) {
            return 0;
        }
        synchronized (session) {
            if (!session.active) {
                return 0;
            }
            if (session.modelAliveCheck != null && !safeCheck(session.modelAliveCheck)) {
                cancelSessionInternal(session);
                return 0;
            }

            int tick = session.currentTick;
            int hitsDelivered = 0;

            for (BoneHitboxKeyframe kf : session.keyframes) {
                if (tick < kf.startTick() || tick > kf.endTick()) {
                    continue;
                }
                Optional<Location> boneLocOpt = session.boneResolver.resolve(kf.boneName());
                if (boneLocOpt == null || boneLocOpt.isEmpty()) {
                    continue;
                }
                Location boneLoc = boneLocOpt.get();
                World boneWorld = boneLoc.getWorld();
                if (boneWorld == null) {
                    continue;
                }
                Collection<LivingEntity> candidates = queryCandidates(session, boneLoc, kf.radius());
                if (candidates == null || candidates.isEmpty()) {
                    continue;
                }
                Set<UUID> alreadyHit = session.hitTargetsByKeyframe.computeIfAbsent(
                        kf.keyframeId(), k -> ConcurrentHashMap.newKeySet());
                for (LivingEntity target : candidates) {
                    if (target == null || !target.isValid() || target.isDead()) {
                        continue;
                    }
                    UUID targetId = target.getUniqueId();
                    if (targetId == null || targetId.equals(session.ownerId)) {
                        continue;
                    }
                    if (target.getWorld() == null || !boneWorld.equals(target.getWorld())) {
                        continue;
                    }
                    if (!alreadyHit.add(targetId)) {
                        continue;
                    }
                    try {
                        kf.onHit().accept(target);
                        hitsDelivered++;
                        session.totalHits++;
                    } catch (Exception ex) {
                        if (logger != null) {
                            logger.warning("Bone hitbox callback failed for session " + sessionId
                                    + " keyframe '" + kf.keyframeId() + "': " + ex.getMessage());
                        }
                    }
                }
            }

            session.currentTick = tick + 1;
            if (session.currentTick > session.maxEndTick) {
                cancelSessionInternal(session);
            }
            return hitsDelivered;
        }
    }

    public int tickAll() {
        List<String> snapshot = new ArrayList<>(sessions.keySet());
        int totalHits = 0;
        for (String id : snapshot) {
            totalHits += tickSession(id);
        }
        return totalHits;
    }

    public boolean cancelSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        HitboxSession session = sessions.remove(sessionId);
        if (session == null) {
            return false;
        }
        synchronized (session) {
            session.active = false;
            session.hitTargetsByKeyframe.clear();
        }
        return true;
    }

    public int cancelForOwner(UUID ownerId) {
        if (ownerId == null) {
            return 0;
        }
        int cancelled = 0;
        for (HitboxSession session : new ArrayList<>(sessions.values())) {
            if (ownerId.equals(session.ownerId) && cancelSession(session.sessionId)) {
                cancelled++;
            }
        }
        return cancelled;
    }

    public int onModelLost(String modelId) {
        if (modelId == null || modelId.isBlank()) {
            return 0;
        }
        int cancelled = 0;
        for (HitboxSession session : new ArrayList<>(sessions.values())) {
            if (modelId.equalsIgnoreCase(session.modelId) && cancelSession(session.sessionId)) {
                cancelled++;
            }
        }
        return cancelled;
    }

    public int activeSessionCount() {
        return sessions.size();
    }

    public int activeHitboxCount() {
        int count = 0;
        for (HitboxSession session : sessions.values()) {
            count += session.countActiveWindows();
        }
        return count;
    }

    public Optional<SessionSummary> getSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        HitboxSession session = sessions.get(sessionId);
        return session == null ? Optional.empty() : Optional.of(session.summary());
    }

    public void shutdown() {
        for (String id : new ArrayList<>(sessions.keySet())) {
            cancelSession(id);
        }
        sessions.clear();
    }

    private void cancelSessionInternal(HitboxSession session) {
        session.active = false;
        session.hitTargetsByKeyframe.clear();
        sessions.remove(session.sessionId);
    }

    private static boolean safeCheck(BooleanSupplier check) {
        try {
            return check.getAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static Collection<LivingEntity> queryCandidates(HitboxSession session, Location center, double radius) {
        if (session.targetFinder != null) {
            return session.targetFinder.findNearby(center, radius);
        }
        World world = center.getWorld();
        if (world == null) {
            return List.of();
        }
        return world.getNearbyLivingEntities(center, radius);
    }
}
