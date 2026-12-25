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
        Easing easing,
        String lookAt,
        String sound,
        String title,
        String subtitle,
        String skill
) {
    public CameraPoint {
        durationTicks = Math.max(1, durationTicks);
        easing = easing == null ? Easing.LINEAR : easing;
        lookAt = lookAt == null ? "" : lookAt.trim();
        sound = sound == null ? "" : sound.trim();
        title = title == null ? "" : title.trim();
        subtitle = subtitle == null ? "" : subtitle.trim();
        skill = skill == null ? "" : skill.trim();
    }

    public CameraPoint(double x, double y, double z, float yaw, float pitch, int durationTicks, Easing easing) {
        this(x, y, z, yaw, pitch, durationTicks, easing, "", "", "", "", "");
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
