package dev.mythicexpansion.core.context;

import java.util.Locale;

/**
 * Specification for custom skill execution origin resolution.
 */
public record OriginSpec(
        OriginType type,
        String worldName,
        double x,
        double y,
        double z,
        double forward,
        double side,
        double up,
        Float yaw,
        Float pitch
) {
    public enum OriginType {
        CASTER,
        CASTER_EYE,
        TARGET,
        TARGET_EYE,
        EXPLICIT,
        CURRENT
    }

    public static OriginSpec defaultCaster() {
        return new OriginSpec(OriginType.CASTER, null, 0, 0, 0, 0, 0, 0, null, null);
    }

    public static OriginType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return OriginType.CASTER;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "CASTER", "SELF" -> OriginType.CASTER;
            case "CASTER_EYE", "CASTEREYE", "EYE" -> OriginType.CASTER_EYE;
            case "TARGET" -> OriginType.TARGET;
            case "TARGET_EYE", "TARGETEYE" -> OriginType.TARGET_EYE;
            case "EXPLICIT", "LOCATION", "LOC", "COORDS" -> OriginType.EXPLICIT;
            case "CURRENT", "ORIGIN" -> OriginType.CURRENT;
            default -> throw new IllegalArgumentException("Unknown origin type: " + raw);
        };
    }
}
