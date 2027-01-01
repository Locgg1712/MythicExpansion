package dev.mythicexpansion.modules.combat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

/**
 * Tick-deterministic combat state coordinator for combo windows, charge-and-release skills,
 * parry windows, and weapon-swap cancellation with strict single-deduction resource guards.
 */
public final class CombatStateEngine {

    @FunctionalInterface
    public interface ResourceConsumer {
        boolean tryConsume(UUID playerId, double amount);
    }

    public record ComboResult(int step, int maxStep, boolean continued, String weaponId, long tick) {}

    public enum ChargeOutcome {
        NOT_CHARGING,
        TOO_EARLY,
        INSUFFICIENT_RESOURCE,
        CHARGED,
        FULL_CHARGE
    }

    public record ChargeResult(ChargeOutcome outcome, double progress, double resourceConsumed, long elapsedTicks) {}

    public enum ParryOpenOutcome {
        OPENED,
        ON_COOLDOWN,
        INSUFFICIENT_RESOURCE
    }

    public enum ParryHitOutcome {
        PARRIED,
        MISSED
    }

    public record SwapCancelReport(boolean cancelledCharge, boolean cancelledParry, boolean resetCombo) {}

    private record ComboState(String weaponId, int step, long lastTick) {}

    private static final class ChargeState {
        final String weaponId;
        final long startTick;
        final long minTicks;
        final long maxTicks;
        final double resourceCost;
        final AtomicBoolean released = new AtomicBoolean(false);

        ChargeState(String weaponId, long startTick, long minTicks, long maxTicks, double resourceCost) {
            this.weaponId = weaponId;
            this.startTick = startTick;
            this.minTicks = Math.max(0L, minTicks);
            this.maxTicks = Math.max(Math.max(1L, this.minTicks), maxTicks);
            this.resourceCost = Math.max(0.0, resourceCost);
        }
    }

    private static final class ParryState {
        final String weaponId;
        final long startTick;
        final long windowTicks;
        final long cooldownUntilTick;
        final AtomicBoolean consumed = new AtomicBoolean(false);

        ParryState(String weaponId, long startTick, long windowTicks, long cooldownTicks) {
            this.weaponId = weaponId;
            this.startTick = startTick;
            this.windowTicks = Math.max(0L, windowTicks);
            this.cooldownUntilTick = startTick + Math.max(0L, cooldownTicks);
        }
    }

    private final LongSupplier tickClock;
    private final ResourceConsumer resourceConsumer;
    private final Map<UUID, ComboState> combos = new ConcurrentHashMap<>();
    private final Map<UUID, ChargeState> charges = new ConcurrentHashMap<>();
    private final Map<UUID, ParryState> parries = new ConcurrentHashMap<>();

    public CombatStateEngine() {
        this(() -> System.currentTimeMillis() / 50L, (playerId, cost) -> true);
    }

    public CombatStateEngine(LongSupplier tickClock, ResourceConsumer resourceConsumer) {
        this.tickClock = tickClock != null ? tickClock : () -> System.currentTimeMillis() / 50L;
        this.resourceConsumer = resourceConsumer != null ? resourceConsumer : (playerId, cost) -> true;
    }

    public ComboResult advanceCombo(UUID playerId, String weaponId, long windowTicks, int maxStep) {
        int safeMax = Math.max(1, maxStep);
        long safeWindow = Math.max(0L, windowTicks);
        String normWeapon = normalizeWeaponId(weaponId);
        long now = tickClock.getAsLong();

        ComboState prev = combos.get(playerId);
        int nextStep;
        boolean continued;
        if (prev != null && prev.weaponId().equals(normWeapon) && (now - prev.lastTick()) <= safeWindow) {
            nextStep = (prev.step() % safeMax) + 1;
            continued = true;
        } else {
            nextStep = 1;
            continued = false;
        }
        combos.put(playerId, new ComboState(normWeapon, nextStep, now));
        return new ComboResult(nextStep, safeMax, continued, normWeapon, now);
    }

    public void startCharge(UUID playerId, String weaponId, long minChargeTicks, long maxChargeTicks, double resourceCost) {
        if (playerId == null) {
            return;
        }
        charges.put(playerId, new ChargeState(
                normalizeWeaponId(weaponId),
                tickClock.getAsLong(),
                minChargeTicks,
                maxChargeTicks,
                resourceCost
        ));
    }

    public ChargeResult releaseCharge(UUID playerId, String weaponId) {
        if (playerId == null) {
            return new ChargeResult(ChargeOutcome.NOT_CHARGING, 0.0, 0.0, 0L);
        }
        ChargeState state = charges.remove(playerId);
        if (state == null || !state.released.compareAndSet(false, true)) {
            return new ChargeResult(ChargeOutcome.NOT_CHARGING, 0.0, 0.0, 0L);
        }
        String normWeapon = normalizeWeaponId(weaponId);
        if (!state.weaponId.equals(normWeapon)) {
            return new ChargeResult(ChargeOutcome.NOT_CHARGING, 0.0, 0.0, 0L);
        }
        long elapsed = Math.max(0L, tickClock.getAsLong() - state.startTick);
        double progress = Math.max(0.0, Math.min(1.0, (double) elapsed / (double) state.maxTicks));
        if (elapsed < state.minTicks) {
            return new ChargeResult(ChargeOutcome.TOO_EARLY, progress, 0.0, elapsed);
        }
        if (state.resourceCost > 0.0 && !resourceConsumer.tryConsume(playerId, state.resourceCost)) {
            return new ChargeResult(ChargeOutcome.INSUFFICIENT_RESOURCE, progress, 0.0, elapsed);
        }
        ChargeOutcome outcome = elapsed >= state.maxTicks ? ChargeOutcome.FULL_CHARGE : ChargeOutcome.CHARGED;
        return new ChargeResult(outcome, progress, state.resourceCost, elapsed);
    }

    public ParryOpenOutcome openParryWindow(
            UUID playerId,
            String weaponId,
            long windowTicks,
            long cooldownTicks,
            double resourceCost
    ) {
        if (playerId == null) {
            return ParryOpenOutcome.INSUFFICIENT_RESOURCE;
        }
        long now = tickClock.getAsLong();
        ParryState existing = parries.get(playerId);
        if (existing != null && now < existing.cooldownUntilTick) {
            return ParryOpenOutcome.ON_COOLDOWN;
        }
        double cost = Math.max(0.0, resourceCost);
        if (cost > 0.0 && !resourceConsumer.tryConsume(playerId, cost)) {
            return ParryOpenOutcome.INSUFFICIENT_RESOURCE;
        }
        parries.put(playerId, new ParryState(normalizeWeaponId(weaponId), now, windowTicks, cooldownTicks));
        return ParryOpenOutcome.OPENED;
    }

    public ParryHitOutcome tryParryIncomingHit(UUID playerId) {
        if (playerId == null) {
            return ParryHitOutcome.MISSED;
        }
        ParryState state = parries.get(playerId);
        if (state == null) {
            return ParryHitOutcome.MISSED;
        }
        long now = tickClock.getAsLong();
        if (now > state.startTick + state.windowTicks) {
            return ParryHitOutcome.MISSED;
        }
        return state.consumed.compareAndSet(false, true) ? ParryHitOutcome.PARRIED : ParryHitOutcome.MISSED;
    }

    public SwapCancelReport onWeaponSwap(UUID playerId, String newWeaponId) {
        if (playerId == null) {
            return new SwapCancelReport(false, false, false);
        }
        ChargeState removedCharge = charges.remove(playerId);
        if (removedCharge != null) {
            removedCharge.released.set(true);
        }
        ParryState removedParry = parries.remove(playerId);
        if (removedParry != null) {
            removedParry.consumed.set(true);
        }
        ComboState removedCombo = combos.remove(playerId);
        return new SwapCancelReport(removedCharge != null, removedParry != null, removedCombo != null);
    }

    public int activeChargeCount() {
        return charges.size();
    }

    public int activeParryCount() {
        return (int) parries.values().stream()
                .filter(p -> !p.consumed.get() && tickClock.getAsLong() <= p.startTick + p.windowTicks)
                .count();
    }

    public void clearPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        combos.remove(playerId);
        charges.remove(playerId);
        parries.remove(playerId);
    }

    public void clearAll() {
        combos.clear();
        charges.clear();
        parries.clear();
    }

    private static String normalizeWeaponId(String weaponId) {
        return weaponId == null ? "" : weaponId.trim();
    }
}
