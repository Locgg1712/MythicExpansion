package dev.mythicexpansion.modules.worldedit;

import dev.mythicexpansion.core.config.PluginConfig;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Abuse protection and safety validator for WorldEdit / FAWE operations.
 * Enforces enabled state, radius bounds, max block volume, and per-caster cooldowns.
 */
public final class WorldEditOperationLimiter {

    public record ValidationResult(boolean allowed, String reason) {
        public static ValidationResult ok() { return new ValidationResult(true, ""); }
        public static ValidationResult deny(String reason) { return new ValidationResult(false, reason); }
    }

    private volatile PluginConfig config;
    private final LongSupplier clockMillis;
    private final Map<UUID, Long> lastOperationByCaster = new ConcurrentHashMap<>();

    public WorldEditOperationLimiter(PluginConfig config) {
        this(config, System::currentTimeMillis);
    }

    public WorldEditOperationLimiter(PluginConfig config, LongSupplier clockMillis) {
        this.config = config;
        this.clockMillis = clockMillis;
    }

    public void reload(PluginConfig newConfig) {
        this.config = newConfig;
    }

    public ValidationResult validateAndAcquire(UUID casterId, int radius, long estimatedBlocks) {
        if (!config.isWorldEditEnabled()) {
            return ValidationResult.deny("WorldEdit integration is disabled in config.yml");
        }
        if (radius < 0 || radius > config.getMaxWorldEditRadius()) {
            return ValidationResult.deny("Requested radius " + radius + " exceeds max-radius " + config.getMaxWorldEditRadius());
        }
        if (estimatedBlocks <= 0 || estimatedBlocks > config.getMaxBlocksPerOperation()) {
            return ValidationResult.deny("Estimated block volume " + estimatedBlocks
                    + " exceeds max-blocks-per-operation " + config.getMaxBlocksPerOperation());
        }
        long now = clockMillis.getAsLong();
        long cooldown = config.getMinWorldEditCooldownMillis();
        if (casterId != null && cooldown > 0L) {
            Long prev = lastOperationByCaster.get(casterId);
            if (prev != null && (now - prev) < cooldown) {
                return ValidationResult.deny("WorldEdit operation cooldown active (" + (cooldown - (now - prev)) + "ms remaining)");
            }
            lastOperationByCaster.put(casterId, now);
        }
        return ValidationResult.ok();
    }

    public void clearCooldowns() {
        lastOperationByCaster.clear();
    }
}
