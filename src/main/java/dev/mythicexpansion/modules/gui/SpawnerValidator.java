package dev.mythicexpansion.modules.gui;

import java.util.Locale;

/**
 * Validates spawner fields supported by MythicMobs 5.14.0's {@code MythicSpawner} runtime schema
 * before persisting edits from the MythicExpansion Spawner Editor GUI (Section 3.7).
 */
public final class SpawnerValidator {

    private SpawnerValidator() {}

    public static String validateField(String fieldName, Object value) {
        if (fieldName == null || fieldName.isBlank()) {
            return "Spawner field name cannot be blank";
        }
        String key = fieldName.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "mobtype", "type", "mobname" -> {
                if (value == null || value.toString().isBlank()) {
                    yield "Mob type cannot be blank";
                }
                yield null;
            }
            case "moblevel", "level" -> validateIntRange(value, 1, 10_000, "MobLevel");
            case "cooldown", "cooldownseconds" -> validateIntRange(value, 0, 86_400, "Cooldown");
            case "warmup", "warmupseconds" -> validateIntRange(value, 0, 86_400, "Warmup");
            case "maxmobs" -> validateIntRange(value, 1, 1_000, "MaxMobs");
            case "mobsperspawn" -> validateIntRange(value, 1, 100, "MobsPerSpawn");
            case "chance" -> validateDoubleRange(value, 0.0, 1.0, "Chance");
            case "spawnradius", "radius" -> validateDoubleRange(value, 0.0, 256.0, "SpawnRadius");
            case "spawnradiusy", "radiusy" -> validateDoubleRange(value, 0.0, 128.0, "SpawnRadiusY");
            case "activationrange" -> validateDoubleRange(value, 0.0, 512.0, "ActivationRange");
            case "leashrange" -> validateDoubleRange(value, -1.0, 512.0, "LeashRange");
            case "group" -> null; // nullable / clearable string
            case "usetimer", "checkforplayers", "breakable", "healonleash", "randomrotation", "useworldscaling" -> {
                if (!(value instanceof Boolean)) {
                    yield fieldName + " must be a boolean";
                }
                yield null;
            }
            default -> "Unsupported spawner field: " + fieldName;
        };
    }

    private static String validateIntRange(Object value, int min, int max, String label) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue())) {
            return label + " must be a valid integer";
        }
        int iv = n.intValue();
        if (iv < min || iv > max) {
            return label + " must be between " + min + " and " + max;
        }
        return null;
    }

    private static String validateDoubleRange(Object value, double min, double max, String label) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue())) {
            return label + " must be a valid finite number";
        }
        double dv = n.doubleValue();
        if (dv < min || dv > max) {
            return label + " must be between " + min + " and " + max;
        }
        return null;
    }
}
