package dev.mythicexpansion.modules.cinematic;

import java.util.Locale;

/**
 * Interpolation easing curves used by {@link CameraPath}.
 */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    CATMULL_ROM;

    public double apply(double t) {
        double x = Math.max(0.0, Math.min(1.0, t));
        return switch (this) {
            case LINEAR, CATMULL_ROM -> x;
            case EASE_IN -> x * x;
            case EASE_OUT -> 1.0 - (1.0 - x) * (1.0 - x);
            case EASE_IN_OUT -> x < 0.5 ? 2.0 * x * x : 1.0 - Math.pow(-2.0 * x + 2.0, 2.0) / 2.0;
        };
    }

    public static Easing parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return LINEAR;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT).replace('-', '_')) {
            case "EASE_IN", "IN" -> EASE_IN;
            case "EASE_OUT", "OUT" -> EASE_OUT;
            case "EASE_IN_OUT", "IN_OUT", "SMOOTH" -> EASE_IN_OUT;
            case "CATMULL_ROM", "CATMULL", "SPLINE" -> CATMULL_ROM;
            default -> LINEAR;
        };
    }
}
