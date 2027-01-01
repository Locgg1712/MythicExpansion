package dev.mythicexpansion.core.debug;

import io.lumine.mythic.api.skills.SkillMetadata;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Bounded, TTL-expiring per-player skill cast tracer correlating delayed and child-skill
 * execution steps under a single {@code castId} to pinpoint the first failing mechanic.
 */
public final class SkillTraceEngine {

    public static final String CAST_ID_METADATA_KEY = "mx_cast_id";
    public static final int DEFAULT_MAX_TRACES_PER_PLAYER = 20;
    public static final int DEFAULT_MAX_STEPS_PER_TRACE = 64;
    public static final long DEFAULT_TTL_MILLIS = 120_000L;

    public enum StepStatus {
        OK,
        SKIPPED,
        FAILED
    }

    public record TraceStep(
            int index,
            long timestampMillis,
            String mechanic,
            StepStatus status,
            String detail
    ) {}

    public record CastTrace(
            String castId,
            UUID playerId,
            String playerName,
            String weaponId,
            String skillName,
            long startedAtMillis,
            long expiresAtMillis,
            List<TraceStep> steps
    ) {
        public Optional<TraceStep> firstFailure() {
            for (TraceStep step : steps) {
                if (step.status() == StepStatus.FAILED) {
                    return Optional.of(step);
                }
            }
            return Optional.empty();
        }

        public boolean isExpired(long nowMillis) {
            return expiresAtMillis > 0L && nowMillis >= expiresAtMillis;
        }
    }

    @FunctionalInterface
    public interface LateFailureListener {
        void onLateFailure(String castId, String mechanic, String detail);
    }

    private static final class MutableTrace {
        final String castId;
        final UUID playerId;
        final String playerName;
        final String weaponId;
        final String skillName;
        final long startedAtMillis;
        final long expiresAtMillis;
        final List<TraceStep> steps = new ArrayList<>();

        MutableTrace(
                String castId,
                UUID playerId,
                String playerName,
                String weaponId,
                String skillName,
                long startedAtMillis,
                long expiresAtMillis
        ) {
            this.castId = castId;
            this.playerId = playerId;
            this.playerName = playerName;
            this.weaponId = weaponId;
            this.skillName = skillName;
            this.startedAtMillis = startedAtMillis;
            this.expiresAtMillis = expiresAtMillis;
        }

        CastTrace snapshot() {
            return new CastTrace(
                    castId, playerId, playerName, weaponId, skillName,
                    startedAtMillis, expiresAtMillis, List.copyOf(steps)
            );
        }
    }

    private final LongSupplier clockMillis;
    private final int maxTracesPerPlayer;
    private final int maxStepsPerTrace;
    private final long ttlMillis;
    private final Set<UUID> enabledPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Deque<String>> playerTraceOrder = new ConcurrentHashMap<>();
    private final Map<String, MutableTrace> tracesById = new LinkedHashMap<>();
    private volatile LateFailureListener lateFailureListener;

    public SkillTraceEngine() {
        this(System::currentTimeMillis, DEFAULT_MAX_TRACES_PER_PLAYER, DEFAULT_MAX_STEPS_PER_TRACE, DEFAULT_TTL_MILLIS);
    }

    public SkillTraceEngine(
            LongSupplier clockMillis,
            int maxTracesPerPlayer,
            int maxStepsPerTrace,
            long ttlMillis
    ) {
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
        this.maxTracesPerPlayer = Math.max(1, maxTracesPerPlayer);
        this.maxStepsPerTrace = Math.max(1, maxStepsPerTrace);
        this.ttlMillis = Math.max(1_000L, ttlMillis);
    }

    public void setLateFailureListener(LateFailureListener lateFailureListener) {
        this.lateFailureListener = lateFailureListener;
    }

    public void setTracingEnabled(UUID playerId, boolean enabled) {
        if (playerId == null) {
            return;
        }
        if (enabled) {
            enabledPlayers.add(playerId);
        } else {
            enabledPlayers.remove(playerId);
        }
    }

    public boolean isTracingEnabled(UUID playerId) {
        return playerId != null && enabledPlayers.contains(playerId);
    }

    public synchronized boolean hasAnyActiveTrace() {
        return !tracesById.isEmpty();
    }

    public synchronized void beginCast(
            String castId,
            UUID playerId,
            String playerName,
            String weaponId,
            String skillName
    ) {
        if (castId == null || castId.isBlank()) {
            return;
        }
        long now = clockMillis.getAsLong();
        pruneExpiredLocked(now);
        MutableTrace trace = new MutableTrace(
                castId,
                playerId,
                playerName != null ? playerName : "<unknown>",
                weaponId != null ? weaponId : "<none>",
                skillName != null ? skillName : "<unknown>",
                now,
                now + ttlMillis
        );
        tracesById.put(castId, trace);
        if (playerId != null) {
            Deque<String> deque = playerTraceOrder.computeIfAbsent(playerId, k -> new ArrayDeque<>());
            deque.addLast(castId);
            while (deque.size() > maxTracesPerPlayer) {
                String evicted = deque.removeFirst();
                tracesById.remove(evicted);
            }
        }
    }

    public void recordStep(String castId, String mechanic, StepStatus status, String detail) {
        if (castId == null || castId.isBlank()) {
            return;
        }
        StepStatus effectiveStatus = status != null ? status : StepStatus.OK;
        String effectiveMech = mechanic != null ? mechanic : "<unknown>";
        String effectiveDetail = detail != null ? detail : "";
        boolean recorded;
        synchronized (this) {
            long now = clockMillis.getAsLong();
            MutableTrace trace = tracesById.get(castId);
            if (trace == null || now >= trace.expiresAtMillis) {
                if (trace != null) {
                    tracesById.remove(castId);
                }
                return;
            }
            if (trace.steps.size() < maxStepsPerTrace) {
                trace.steps.add(new TraceStep(trace.steps.size() + 1, now, effectiveMech, effectiveStatus, effectiveDetail));
            }
            recorded = true;
        }
        if (recorded && effectiveStatus == StepStatus.FAILED) {
            LateFailureListener listener = this.lateFailureListener;
            if (listener != null) {
                listener.onLateFailure(castId, effectiveMech, effectiveDetail);
            }
        }
    }

    public void recordStepForMetadata(SkillMetadata data, String mechanic, StepStatus status, String detail) {
        if (data == null) {
            return;
        }
        data.getMetadata(String.class, CAST_ID_METADATA_KEY)
                .filter(id -> !id.isBlank())
                .ifPresent(castId -> recordStep(castId, mechanic, status, detail));
    }

    public synchronized Optional<String> getActiveCastId(UUID playerId) {
        return getLastTrace(playerId).map(CastTrace::castId);
    }

    public synchronized Optional<CastTrace> getLastTrace(UUID playerId) {
        if (playerId == null) {
            return Optional.empty();
        }
        long now = clockMillis.getAsLong();
        pruneExpiredLocked(now);
        Deque<String> deque = playerTraceOrder.get(playerId);
        if (deque == null || deque.isEmpty()) {
            return Optional.empty();
        }
        while (!deque.isEmpty()) {
            String lastId = deque.peekLast();
            MutableTrace trace = tracesById.get(lastId);
            if (trace != null && now < trace.expiresAtMillis) {
                return Optional.of(trace.snapshot());
            }
            deque.removeLast();
        }
        return Optional.empty();
    }

    public synchronized List<CastTrace> getRecentTraces(UUID playerId) {
        if (playerId == null) {
            return List.of();
        }
        long now = clockMillis.getAsLong();
        pruneExpiredLocked(now);
        Deque<String> deque = playerTraceOrder.get(playerId);
        if (deque == null || deque.isEmpty()) {
            return List.of();
        }
        List<CastTrace> out = new ArrayList<>(deque.size());
        for (String id : deque) {
            MutableTrace trace = tracesById.get(id);
            if (trace != null && now < trace.expiresAtMillis) {
                out.add(trace.snapshot());
            }
        }
        return List.copyOf(out);
    }

    public synchronized Optional<CastTrace> getTraceById(String castId) {
        if (castId == null || castId.isBlank()) {
            return Optional.empty();
        }
        long now = clockMillis.getAsLong();
        pruneExpiredLocked(now);
        MutableTrace trace = tracesById.get(castId);
        return trace != null ? Optional.of(trace.snapshot()) : Optional.empty();
    }

    public synchronized int pruneExpired() {
        return pruneExpiredLocked(clockMillis.getAsLong());
    }

    private int pruneExpiredLocked(long now) {
        int[] removed = {0};
        tracesById.entrySet().removeIf(entry -> {
            if (now >= entry.getValue().expiresAtMillis) {
                removed[0]++;
                return true;
            }
            return false;
        });
        if (removed[0] > 0) {
            playerTraceOrder.entrySet().removeIf(entry -> {
                entry.getValue().removeIf(id -> !tracesById.containsKey(id));
                return entry.getValue().isEmpty();
            });
        }
        return removed[0];
    }

    public synchronized void clearPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        enabledPlayers.remove(playerId);
        Deque<String> deque = playerTraceOrder.remove(playerId);
        if (deque != null) {
            for (String id : deque) {
                tracesById.remove(id);
            }
        }
    }

    public synchronized void clearAll() {
        enabledPlayers.clear();
        playerTraceOrder.clear();
        tracesById.clear();
    }

    public String formatSummary(CastTrace trace) {
        if (trace == null) {
            return "No trace found.";
        }
        String failurePart = trace.firstFailure()
                .map(f -> "firstFailure=" + f.mechanic() + " (" + f.detail() + ")")
                .orElse("firstFailure=none");
        return trace.castId() + " player=" + trace.playerName()
                + " weapon=" + trace.weaponId()
                + " skill=" + trace.skillName()
                + " steps=" + trace.steps().size()
                + " " + failurePart;
    }

    public List<String> formatDetailed(CastTrace trace) {
        if (trace == null) {
            return List.of("No trace found.");
        }
        List<String> lines = new ArrayList<>();
        lines.add("Trace " + formatSummary(trace));
        Optional<TraceStep> firstFail = trace.firstFailure();
        for (TraceStep s : trace.steps()) {
            String marker = firstFail.isPresent() && firstFail.get().index() == s.index()
                    ? " [FIRST FAILURE]" : "";
            lines.add("#" + s.index() + " [" + s.status() + "] " + s.mechanic() + ": " + s.detail() + marker);
        }
        return lines;
    }
}
