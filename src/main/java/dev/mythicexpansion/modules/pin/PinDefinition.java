package dev.mythicexpansion.modules.pin;

import java.util.Locale;

/**
 * Immutable data records for persistent pinned locations and spherical/cubic regions.
 */
public final class PinDefinition {

    private PinDefinition() {}

    public record PinLocation(
            String id,
            String worldName,
            double x,
            double y,
            double z
    ) {
        public PinLocation {
            id = normalize(id);
            worldName = worldName == null ? "world" : worldName.trim();
        }

        public double distanceSquared(double tx, double ty, double tz) {
            double dx = x - tx;
            double dy = y - ty;
            double dz = z - tz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public record PinRegion(
            String id,
            String worldName,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ
    ) {
        public PinRegion {
            id = normalize(id);
            worldName = worldName == null ? "world" : worldName.trim();
            if (minX > maxX) { double t = minX; minX = maxX; maxX = t; }
            if (minY > maxY) { double t = minY; minY = maxY; maxY = t; }
            if (minZ > maxZ) { double t = minZ; minZ = maxZ; maxZ = t; }
        }

        public static PinRegion fromCenter(String id, String worldName, double cx, double cy, double cz, double radius) {
            double r = Math.max(0.0, radius);
            return new PinRegion(id, worldName, cx - r, cy - r, cz - r, cx + r, cy + r, cz + r);
        }

        public boolean contains(String world, double x, double y, double z) {
            if (world == null || !worldName.equalsIgnoreCase(world)) {
                return false;
            }
            return x >= minX && x <= maxX
                    && y >= minY && y <= maxY
                    && z >= minZ && z <= maxZ;
        }

        public long volumeBlocks() {
            long dx = Math.max(1L, Math.round(maxX - minX) + 1L);
            long dy = Math.max(1L, Math.round(maxY - minY) + 1L);
            long dz = Math.max(1L, Math.round(maxZ - minZ) + 1L);
            return dx * dy * dz;
        }
    }

    public static String normalize(String id) {
        return (id == null || id.isBlank()) ? "pin" : id.trim().toLowerCase(Locale.ROOT);
    }
}
