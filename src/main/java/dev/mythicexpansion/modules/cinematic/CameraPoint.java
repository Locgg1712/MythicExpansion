package dev.mythicexpansion.modules.cinematic;

/**
 * A single keyframe in a {@link CameraPath}.
 */
public record CameraPoint(
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        int durationTicks,
        Easing easing
) {
    public CameraPoint {
        durationTicks = Math.max(1, durationTicks);
        easing = easing == null ? Easing.LINEAR : easing;
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /**
     * Shortest-arc angular interpolation in degrees for yaw.
     */
    public static float lerpAngle(float fromDeg, float toDeg, double t) {
        float diff = ((toDeg - fromDeg + 540.0f) % 360.0f) - 180.0f;
        return (float) (fromDeg + diff * t);
    }
}
