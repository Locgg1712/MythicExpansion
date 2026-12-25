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
     * Standard centripetal/uniform Catmull-Rom spline interpolation between {@code p1} and {@code p2}.
     */
    public static double catmullRom(double p0, double p1, double p2, double p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return 0.5 * ((2.0 * p1)
                + (-p0 + p2) * t
                + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t2
                + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * t3);
    }

    /**
     * Computes Minecraft {@code [yaw, pitch]} angles looking along direction {@code (dx, dy, dz)}.
     */
    public static float[] computeLookAtAngles(double dx, double dy, double dz) {
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, horiz));
        return new float[]{yaw, pitch};
    }

    public int segmentIndexAtTick(int elapsedTick) {
        if (points.size() <= 1 || elapsedTick <= 0) {
            return 0;
        }
        int remaining = elapsedTick;
        for (int i = 0; i < points.size() - 1; i++) {
            int segTicks = Math.max(1, points.get(i).durationTicks());
            if (remaining < segTicks) {
                return i;
            }
            remaining -= segTicks;
        }
        return points.size() - 1;
    }

    /**
     * Pure testable sampler returning the interpolated {@link CameraPoint} at {@code elapsedTick}.
     */
    public CameraPoint sampleAtTick(int elapsedTick) {
        if (points.isEmpty()) {
            return new CameraPoint(0, 64, 0, 0, 0, 1, Easing.LINEAR);
        }
        if (points.size() == 1 || elapsedTick <= 0) {
            return applyLookAt(points.get(0), points.get(0).lookAt());
        }
        int remaining = elapsedTick;
        for (int i = 0; i < points.size() - 1; i++) {
            CameraPoint a = points.get(i);
            CameraPoint b = points.get(i + 1);
            int segTicks = Math.max(1, a.durationTicks());
            if (remaining < segTicks) {
                double rawT = remaining / (double) segTicks;
                double t = a.easing().apply(rawT);
                double x;
                double y;
                double z;
                if (a.easing() == Easing.CATMULL_ROM) {
                    CameraPoint p0 = points.get(Math.max(0, i - 1));
                    CameraPoint p3 = points.get(Math.min(points.size() - 1, i + 2));
                    x = catmullRom(p0.x(), a.x(), b.x(), p3.x(), rawT);
                    y = catmullRom(p0.y(), a.y(), b.y(), p3.y(), rawT);
                    z = catmullRom(p0.z(), a.z(), b.z(), p3.z(), rawT);
                } else {
                    x = CameraPoint.lerp(a.x(), b.x(), t);
                    y = CameraPoint.lerp(a.y(), b.y(), t);
                    z = CameraPoint.lerp(a.z(), b.z(), t);
                }
                float yaw = CameraPoint.lerpAngle(a.yaw(), b.yaw(), t);
                float pitch = (float) CameraPoint.lerp(a.pitch(), b.pitch(), t);
                CameraPoint sampled = new CameraPoint(x, y, z, yaw, pitch, segTicks, a.easing(),
                        a.lookAt(), a.sound(), a.title(), a.subtitle(), a.skill());
                return applyLookAt(sampled, a.lookAt());
            }
            remaining -= segTicks;
        }
        CameraPoint last = points.get(points.size() - 1);
        return applyLookAt(last, last.lookAt());
    }

    private static CameraPoint applyLookAt(CameraPoint pt, String lookAt) {
        if (lookAt == null || lookAt.isBlank()) {
            return pt;
        }
        String[] parts = lookAt.split(",");
        if (parts.length != 3) {
            return pt;
        }
        try {
            double lx = Double.parseDouble(parts[0].trim());
            double ly = Double.parseDouble(parts[1].trim());
            double lz = Double.parseDouble(parts[2].trim());
            float[] angles = computeLookAtAngles(lx - pt.x(), ly - pt.y(), lz - pt.z());
            return new CameraPoint(pt.x(), pt.y(), pt.z(), angles[0], angles[1],
                    pt.durationTicks(), pt.easing(), pt.lookAt(), pt.sound(), pt.title(), pt.subtitle(), pt.skill());
        } catch (NumberFormatException ignored) {
            return pt;
        }
    }
}
