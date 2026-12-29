package dev.mythicexpansion.modules.weapon;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Pure Java cooldown, double-shift, and hold-shift state tracker with injectable clock for unit tests.
 */
public final class WeaponCooldownManager {

    private record CooldownKey(UUID playerId, String weaponId, WeaponTriggerType trigger, String group) {}
    private record SneakPress(String weaponId, long timestamp) {}

    public record HoldShiftState(String weaponId, int ticksHeld, boolean fired) {}

    private final LongSupplier clockMillis;
    private final Map<CooldownKey, Long> cooldownEnds = new ConcurrentHashMap<>();
    private final Map<UUID, SneakPress> lastSneakPress = new ConcurrentHashMap<>();
    private final Map<UUID, HoldShiftState> holdStates = new ConcurrentHashMap<>();

    public WeaponCooldownManager() {
        this(System::currentTimeMillis);
    }

    public WeaponCooldownManager(LongSupplier clockMillis) {
        this.clockMillis = clockMillis;
    }

    public boolean isOnCooldown(UUID playerId, String weaponId, WeaponTriggerType trigger) {
        return getRemainingSeconds(playerId, weaponId, trigger) > 0.0;
    }

    public double getRemainingSeconds(UUID playerId, String weaponId, WeaponTriggerType trigger) {
        return getRemainingSeconds(playerId, weaponId, trigger, "");
    }

    public double getRemainingSeconds(UUID playerId, String weaponId, WeaponTriggerType trigger, String group) {
        if (playerId == null || weaponId == null || trigger == null) {
            return 0.0;
        }
        CooldownKey key = new CooldownKey(playerId, weaponId, trigger, group);
        Long endsAt = cooldownEnds.get(key);
        if (endsAt == null) {
            return 0.0;
        }
        long rem = endsAt - clockMillis.getAsLong();
        if (rem <= 0L) {
            cooldownEnds.remove(key, endsAt);
            return 0.0;
        }
        return rem / 1000.0;
    }

    public void setCooldown(UUID playerId, String weaponId, WeaponTriggerType trigger, double seconds) {
        setCooldown(playerId, weaponId, trigger, "", seconds);
    }

    public void setCooldown(UUID playerId, String weaponId, WeaponTriggerType trigger, String group, double seconds) {
        if (playerId == null || weaponId == null || trigger == null || seconds <= 0.0) {
            return;
        }
        long expiresAt = clockMillis.getAsLong() + Math.round(seconds * 1000.0);
        cooldownEnds.put(new CooldownKey(playerId, weaponId, trigger, group), expiresAt);
    }

    /**
     * Records a sneak press timestamp. Returns true if it completes a double-shift within {@code windowMillis}.
     */
    public boolean recordSneakPress(UUID playerId, long windowMillis) {
        return recordSneakPress(playerId, "", windowMillis);
    }

    public void cancelGestures(UUID playerId) {
        lastSneakPress.remove(playerId);
        cancelHoldShift(playerId);
    }

    public boolean recordSneakPress(UUID playerId, String weaponId, long windowMillis) {
        if (playerId == null) {
            return false;
        }
        long now = clockMillis.getAsLong();
        SneakPress prev = lastSneakPress.put(playerId, new SneakPress(weaponId, now));
        if (prev != null && prev.weaponId().equals(weaponId)
                && now >= prev.timestamp() && now - prev.timestamp() <= windowMillis) {
            lastSneakPress.remove(playerId);
            return true;
        }
        return false;
    }

    public void startHoldShift(UUID playerId, String weaponId) {
        if (playerId == null || weaponId == null || weaponId.isBlank()) {
            return;
        }
        holdStates.put(playerId, new HoldShiftState(weaponId, 0, false));
    }

    public void cancelHoldShift(UUID playerId) {
        if (playerId != null) {
            holdStates.remove(playerId);
        }
    }

    public HoldShiftState getHoldState(UUID playerId) {
        return playerId == null ? null : holdStates.get(playerId);
    }

    /**
     * Advances a player's hold-shift timer by {@code deltaTicks}.
     * Returns progress in [0.0..1.0], or -1.0 if inactive or already fired.
     */
    public double tickHoldShift(UUID playerId, int deltaTicks, int requiredTicks) {
        if (playerId == null || requiredTicks <= 0) {
            return -1.0;
        }
        HoldShiftState cur = holdStates.get(playerId);
        if (cur == null || cur.fired()) {
            return -1.0;
        }
        int nextTicks = cur.ticksHeld() + Math.max(1, deltaTicks);
        boolean completed = nextTicks >= requiredTicks;
        holdStates.put(playerId, new HoldShiftState(cur.weaponId(), nextTicks, completed));
        return Math.min(1.0, (double) nextTicks / requiredTicks);
    }

    public void clearPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        cooldownEnds.keySet().removeIf(k -> k.playerId().equals(playerId));
        lastSneakPress.remove(playerId);
        holdStates.remove(playerId);
    }

    public void clearAll() {
        cooldownEnds.clear();
        clearGestures();
    }

    public void clearGestures() {
        lastSneakPress.clear();
        holdStates.clear();
    }
}
