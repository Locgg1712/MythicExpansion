package dev.mythicexpansion.modules.pin;

import java.util.Locale;
import java.util.UUID;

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
            double z,
            UUID ownerId,
            long expiresAtMillis
    ) {
        public PinLocation(String id, String worldName, double x, double y, double z) {
            this(id, worldName, x, y, z, null, 0L);
        }

        public PinLocation {
            id = normalize(id);
            worldName = worldName == null ? "world" : worldName.trim();
        }

        public boolean isExpired(long nowMillis) {
            return expiresAtMillis > 0L && nowMillis >= expiresAtMillis;
        }

        public double distanceSquared(double tx, double ty, double tz) {
            double dx = x - tx;
            double dy = y - ty;
            double dz = z - tz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public enum PinShape {
        CUBOID,
        SPHERE,
        CYLINDER;

        public static PinShape parse(String raw) {
            if (raw == null || raw.isBlank()) return CUBOID;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "SPHERE", "BALL" -> SPHERE;
                case "CYLINDER", "CYL", "TUBE" -> CYLINDER;
                default -> CUBOID;
            };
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
            double maxZ,
            PinShape shape
    ) {
        public PinRegion {
            id = normalize(id);
            worldName = worldName == null ? "world" : worldName.trim();
            if (minX > maxX) { double t = minX; minX = maxX; maxX = t; }
            if (minY > maxY) { double t = minY; minY = maxY; maxY = t; }
            if (minZ > maxZ) { double t = minZ; minZ = maxZ; maxZ = t; }
            shape = shape == null ? PinShape.CUBOID : shape;
        }

        public PinRegion(String id, String worldName, double minX, double minY, double minZ,
                         double maxX, double maxY, double maxZ) {
            this(id, worldName, minX, minY, minZ, maxX, maxY, maxZ, PinShape.CUBOID);
        }

        public static PinRegion fromCenter(String id, String worldName, double cx, double cy, double cz, double radius) {
            double r = Math.max(0.0, radius);
            return new PinRegion(id, worldName, cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, PinShape.CUBOID);
        }

        public static PinRegion fromSphere(String id, String worldName, double cx, double cy, double cz, double radius) {
            double r = Math.max(0.0, radius);
            return new PinRegion(id, worldName, cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, PinShape.SPHERE);
        }

        public static PinRegion fromCylinder(String id, String worldName, double cx, double minY, double cz, double radius, double height) {
            double r = Math.max(0.0, radius);
            double h = Math.max(0.0, height);
            return new PinRegion(id, worldName, cx - r, minY, cz - r, cx + r, minY + h, cz + r, PinShape.CYLINDER);
        }

        public boolean contains(String world, double x, double y, double z) {
            if (world == null || !worldName.equalsIgnoreCase(world)) {
                return false;
            }
            if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
                return false;
            }
            if (shape == PinShape.CUBOID) {
                return true;
            }
            double cx = (minX + maxX) * 0.5;
            double cy = (minY + maxY) * 0.5;
            double cz = (minZ + maxZ) * 0.5;
            double rx = Math.max(1e-6, (maxX - minX) * 0.5);
            double rz = Math.max(1e-6, (maxZ - minZ) * 0.5);
            if (shape == PinShape.SPHERE) {
                double ry = Math.max(1e-6, (maxY - minY) * 0.5);
                double nx = (x - cx) / rx;
                double ny = (y - cy) / ry;
                double nz = (z - cz) / rz;
                return (nx * nx + ny * ny + nz * nz) <= 1.0 + 1e-9;
            }
            // CYLINDER
            double nx = (x - cx) / rx;
            double nz = (z - cz) / rz;
            return (nx * nx + nz * nz) <= 1.0 + 1e-9;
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
