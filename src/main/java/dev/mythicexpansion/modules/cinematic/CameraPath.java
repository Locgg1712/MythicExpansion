package dev.mythicexpansion.modules.cinematic;

import java.util.List;
import java.util.Locale;

/**
 * Ordered sequence of {@link CameraPoint} keyframes defining a camera flythrough.
 */
public record CameraPath(
        String id,
        String worldName,
        List<CameraPoint> points,
        boolean restoreLocation,
        boolean restoreGameMode
) {
    public CameraPath {
        id = id == null || id.isBlank() ? "cinematic" : id.trim().toLowerCase(Locale.ROOT);
        worldName = worldName == null ? "" : worldName.trim();
        points = points == null ? List.of() : List.copyOf(points);
    }

    public int totalDurationTicks() {
        if (points.size() < 2) {
            return points.isEmpty() ? 0 : points.get(0).durationTicks();
        }
        int total = 0;
        for (int i = 0; i < points.size() - 1; i++) {
            total += points.get(i).durationTicks();
        }
        return total;
    }

    /**
     * Pure testable sampler returning the interpolated {@link CameraPoint} at {@code elapsedTick}.
     */
    public CameraPoint sampleAtTick(int elapsedTick) {
        if (points.isEmpty()) {
            return new CameraPoint(0, 64, 0, 0, 0, 1, Easing.LINEAR);
        }
        if (points.size() == 1 || elapsedTick <= 0) {
            return points.get(0);
        }
        int remaining = elapsedTick;
        for (int i = 0; i < points.size() - 1; i++) {
            CameraPoint a = points.get(i);
            CameraPoint b = points.get(i + 1);
            int segTicks = Math.max(1, a.durationTicks());
            if (remaining < segTicks) {
                double rawT = remaining / (double) segTicks;
                double t = a.easing().apply(rawT);
                return new CameraPoint(
                        CameraPoint.lerp(a.x(), b.x(), t),
                        CameraPoint.lerp(a.y(), b.y(), t),
                        CameraPoint.lerp(a.z(), b.z(), t),
                        CameraPoint.lerpAngle(a.yaw(), b.yaw(), t),
                        (float) CameraPoint.lerp(a.pitch(), b.pitch(), t),
                        segTicks,
                        a.easing()
                );
            }
            remaining -= segTicks;
        }
        return points.get(points.size() - 1);
    }
}
