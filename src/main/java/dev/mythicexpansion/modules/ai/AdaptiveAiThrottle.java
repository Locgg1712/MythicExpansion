package dev.mythicexpansion.modules.ai;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * Zero-NMS adaptive AI tick throttling (inspired by Paper/Pufferfish DAB).
 * Dynamically relaxes {@code mx*} AI goal tick intervals for mobs far from any player.
 */
public final class AdaptiveAiThrottle {

    private final boolean enabled;
    private final double nearRadius;
    private final double farRadius;
    private final int maxInterval;

    public AdaptiveAiThrottle(boolean enabled, double nearRadius, double farRadius, int maxInterval) {
        this.enabled = enabled;
        this.nearRadius = Math.max(4.0, nearRadius);
        this.farRadius = Math.max(this.nearRadius + 4.0, farRadius);
        this.maxInterval = Math.max(2, maxInterval);
    }

    public static AdaptiveAiThrottle defaults() {
        return new AdaptiveAiThrottle(true, 24.0, 48.0, 20);
    }

    /**
     * Pure testable helper computing the adaptive tick interval based on nearest player squared distance.
     */
    public static int computeAdaptiveInterval(
            double nearestPlayerDistSq,
            int baseInterval,
            double nearRadius,
            double farRadius,
            int maxInterval
    ) {
        int base = Math.max(1, baseInterval);
        int max = Math.max(base, maxInterval);
        if (!Double.isFinite(nearestPlayerDistSq) || nearestPlayerDistSq < 0.0) {
            return max;
        }
        double nearSq = nearRadius * nearRadius;
        double farSq = farRadius * farRadius;
        if (nearestPlayerDistSq <= nearSq) {
            return base;
        }
        if (nearestPlayerDistSq <= farSq) {
            return Math.min(max, base * 2);
        }
        return Math.min(max, base * 4);
    }

    public int resolveInterval(Entity mob, int baseInterval) {
        if (!enabled || mob == null || mob.getWorld() == null || Bukkit.getServer() == null) {
            return Math.max(1, baseInterval);
        }
        Location mobLoc = mob.getLocation();
        double nearestSq = Double.POSITIVE_INFINITY;
        for (Player p : mob.getWorld().getPlayers()) {
            double dSq = p.getLocation().distanceSquared(mobLoc);
            if (dSq < nearestSq) {
                nearestSq = dSq;
            }
        }
        return computeAdaptiveInterval(nearestSq, baseInterval, nearRadius, farRadius, maxInterval);
    }

    public boolean isEnabled() { return enabled; }
    public double getNearRadius() { return nearRadius; }
    public double getFarRadius() { return farRadius; }
    public int getMaxInterval() { return maxInterval; }
}
