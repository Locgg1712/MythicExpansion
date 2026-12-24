package dev.mythicexpansion.modules.math;

import java.util.Locale;

/**
 * Pure-math 3D vector, angle, and directional basis utilities closing the
 * MythicMobs 5.14.0 Premium {@code PlaceholderVector} / {@code PlaceholderAngle} / {@code PlaceholderBoolean}
 * math gap for skills and placeholders.
 */
public final class VectorMathEngine {

    public record Vec3(double x, double y, double z) {
        public double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }

        public Vec3 normalize() {
            double len = length();
            if (len < 1e-12) {
                return new Vec3(0.0, 0.0, 0.0);
            }
            return new Vec3(x / len, y / len, z / len);
        }

        public Vec3 scale(double factor) {
            return new Vec3(x * factor, y * factor, z * factor);
        }

        public Vec3 add(Vec3 other) {
            return new Vec3(x + other.x, y + other.y, z + other.z);
        }

        public Vec3 cross(Vec3 other) {
            return new Vec3(
                    y * other.z - z * other.y,
                    z * other.x - x * other.z,
                    x * other.y - y * other.x
            );
        }

        public double dot(Vec3 other) {
            return x * other.x + y * other.y + z * other.z;
        }

        public String format() {
            return formatDouble(x) + "," + formatDouble(y) + "," + formatDouble(z);
        }
    }

    public VectorMathEngine() {}

    /**
     * Minecraft convention unit forward vector for given yaw/pitch in degrees.
     */
    public static Vec3 forward(double yawDeg, double pitchDeg) {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double cosPitch = Math.cos(pitch);
        double x = -Math.sin(yaw) * cosPitch;
        double y = -Math.sin(pitch);
        double z = Math.cos(yaw) * cosPitch;
        return new Vec3(x, y, z).normalize();
    }

    /**
     * Horizontal right unit vector perpendicular to the given yaw (degrees).
     */
    public static Vec3 right(double yawDeg) {
        double yaw = Math.toRadians(yawDeg);
        return new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw)).normalize();
    }

    /**
     * Local up unit vector orthonormal to {@link #forward(double, double)} and {@link #right(double)}.
     */
    public static Vec3 up(double yawDeg, double pitchDeg) {
        return right(yawDeg).cross(forward(yawDeg, pitchDeg)).normalize();
    }

    /**
     * Rotates a 3D vector around the Y axis by {@code angleDeg} degrees (right-handed).
     */
    public static Vec3 rotateY(double x, double y, double z, double angleDeg) {
        double rad = Math.toRadians(angleDeg);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        return new Vec3(x * c + z * s, y, -x * s + z * c);
    }

    public static Vec3 normalize(double x, double y, double z) {
        return new Vec3(x, y, z).normalize();
    }

    public static double length(double x, double y, double z) {
        return new Vec3(x, y, z).length();
    }

    public static String formatVec(double x, double y, double z) {
        return new Vec3(x, y, z).format();
    }

    public static Vec3 parseVec(String raw, Vec3 fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String[] parts = raw.trim().split(",");
        if (parts.length != 3) return fallback;
        try {
            return new Vec3(
                    Double.parseDouble(parts[0].trim()),
                    Double.parseDouble(parts[1].trim()),
                    Double.parseDouble(parts[2].trim())
            );
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    /**
     * Normalizes an angle in degrees into {@code [-180, 180)}.
     */
    public static double normalizeAngle(double degrees) {
        double r = degrees % 360.0;
        if (r >= 180.0) r -= 360.0;
        if (r < -180.0) r += 360.0;
        return r;
    }

    public static String formatDouble(double val) {
        if (!Double.isFinite(val)) return "0";
        double rounded = Math.round(val * 1000.0) / 1000.0;
        if (Math.abs(rounded) < 1e-9) return "0";
        if (rounded == Math.rint(rounded)) return String.valueOf((long) rounded);
        return String.format(Locale.ROOT, "%.3f", rounded).replaceAll("0+$", "").replaceAll("\\.$", "");
    }
}
