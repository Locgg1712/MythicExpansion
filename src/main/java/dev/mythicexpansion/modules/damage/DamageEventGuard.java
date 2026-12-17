package dev.mythicexpansion.modules.damage;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guards against recursive damage-event loops and accidental double damage application
 * when MythicExpansion dispatches native Bukkit/Paper damage calls.
 */
public final class DamageEventGuard {

    private final Set<UUID> activeVictims = ConcurrentHashMap.newKeySet();
    private final ThreadLocal<Integer> depth = ThreadLocal.withInitial(() -> 0);

    public boolean isGuarded(UUID victimId) {
        return depth.get() > 0 || (victimId != null && activeVictims.contains(victimId));
    }

    public void runGuarded(UUID victimId, Runnable action) {
        if (victimId != null && !activeVictims.add(victimId)) {
            return;
        }
        depth.set(depth.get() + 1);
        try {
            action.run();
        } finally {
            int remaining = depth.get() - 1;
            if (remaining <= 0) {
                depth.remove();
            } else {
                depth.set(remaining);
            }
            if (victimId != null) {
                activeVictims.remove(victimId);
            }
        }
    }
}
