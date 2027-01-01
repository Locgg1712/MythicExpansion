package dev.mythicexpansion.core.encounter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Isolates concurrent combat encounters so delayed tasks, telegraphs/visual effects, projectiles,
 * auras, displays, threat, and rewards never leak across adjacent encounter groups or persist
 * after participant death, quit, world change, or encounter reset.
 */
public final class EncounterManager {

    public enum LeaveReason {
        DEATH,
        QUIT,
        WORLD_CHANGE,
        MANUAL
    }

    public static final class EncounterContext {
        private final String encounterId;
        private final String worldName;
        private final Set<UUID> participants = ConcurrentHashMap.newKeySet();
        private final Set<UUID> audience = ConcurrentHashMap.newKeySet();
        private final List<Runnable> globalCleanups = new CopyOnWriteArrayList<>();
        private final Map<UUID, List<Runnable>> entityCleanups = new ConcurrentHashMap<>();
        private volatile boolean active = true;

        EncounterContext(String encounterId, String worldName) {
            this.encounterId = encounterId;
            this.worldName = worldName != null ? worldName : "world";
        }

        public String encounterId() { return encounterId; }
        public String worldName() { return worldName; }
        public boolean isActive() { return active; }
        public Set<UUID> participants() { return Set.copyOf(participants); }
        public Set<UUID> audience() { return Set.copyOf(audience); }

        public void addParticipant(UUID entityId) {
            if (active && entityId != null) {
                participants.add(entityId);
                audience.add(entityId);
            }
        }

        public void addAudienceViewer(UUID viewerId) {
            if (active && viewerId != null) {
                audience.add(viewerId);
            }
        }

        public void registerCleanup(Runnable cleanup) {
            if (cleanup != null) {
                if (active) {
                    globalCleanups.add(cleanup);
                } else {
                    cleanup.run();
                }
            }
        }

        public void registerEntityCleanup(UUID entityId, Runnable cleanup) {
            if (entityId == null || cleanup == null) return;
            if (active) {
                entityCleanups.computeIfAbsent(entityId, k -> new CopyOnWriteArrayList<>()).add(cleanup);
            } else {
                cleanup.run();
            }
        }

        public boolean canSeeEffect(UUID viewerId) {
            return active && viewerId != null && audience.contains(viewerId);
        }

        public boolean isEligibleForReward(UUID playerId) {
            return active && playerId != null && participants.contains(playerId);
        }

        int removeEntity(UUID entityId) {
            if (entityId == null) return 0;
            participants.remove(entityId);
            audience.remove(entityId);
            List<Runnable> tasks = entityCleanups.remove(entityId);
            if (tasks == null) return 0;
            int ran = 0;
            for (Runnable r : tasks) {
                safeRun(r);
                ran++;
            }
            return ran;
        }

        int end() {
            if (!active) return 0;
            active = false;
            int ran = 0;
            for (Runnable r : globalCleanups) {
                safeRun(r);
                ran++;
            }
            globalCleanups.clear();
            for (List<Runnable> list : entityCleanups.values()) {
                for (Runnable r : list) {
                    safeRun(r);
                    ran++;
                }
            }
            entityCleanups.clear();
            participants.clear();
            audience.clear();
            return ran;
        }

        private static void safeRun(Runnable r) {
            try {
                r.run();
            } catch (Throwable ignored) {
                // Keep cleanup idempotent across remaining hooks
            }
        }
    }

    private final Map<String, EncounterContext> encounters = new ConcurrentHashMap<>();

    public EncounterContext createEncounter(String encounterId, String worldName) {
        if (encounterId == null || encounterId.isBlank()) {
            throw new IllegalArgumentException("encounterId cannot be blank");
        }
        String key = encounterId.trim();
        EncounterContext previous = encounters.remove(key);
        if (previous != null) {
            previous.end();
        }
        EncounterContext ctx = new EncounterContext(key, worldName);
        encounters.put(key, ctx);
        return ctx;
    }

    public Optional<EncounterContext> getEncounter(String encounterId) {
        if (encounterId == null || encounterId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(encounters.get(encounterId.trim()));
    }

    public boolean canSeeEffect(String encounterId, UUID viewerId) {
        return getEncounter(encounterId).map(c -> c.canSeeEffect(viewerId)).orElse(false);
    }

    public boolean isEligibleForReward(String encounterId, UUID playerId) {
        return getEncounter(encounterId).map(c -> c.isEligibleForReward(playerId)).orElse(false);
    }

    public int onEntityLeave(UUID entityId, LeaveReason reason) {
        if (entityId == null) return 0;
        int cleaned = 0;
        for (EncounterContext ctx : encounters.values()) {
            cleaned += ctx.removeEntity(entityId);
        }
        return cleaned;
    }

    public int endEncounter(String encounterId) {
        if (encounterId == null || encounterId.isBlank()) return 0;
        EncounterContext ctx = encounters.remove(encounterId.trim());
        return ctx != null ? ctx.end() : 0;
    }

    public int endAll() {
        List<EncounterContext> all = new ArrayList<>(encounters.values());
        encounters.clear();
        int ran = 0;
        for (EncounterContext ctx : all) {
            ran += ctx.end();
        }
        return ran;
    }

    public int activeEncounterCount() {
        return encounters.size();
    }

    public Collection<String> listActiveEncounterIds() {
        return List.copyOf(encounters.keySet());
    }
}
