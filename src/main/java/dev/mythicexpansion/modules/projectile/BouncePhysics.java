package dev.mythicexpansion.modules.projectile;

import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;

/**
 * Pure geometric math for projectile reflection, velocity retention, and homing steering.
 */
public final class BouncePhysics {

    private BouncePhysics() {}

    /**
     * Reflects velocity vector {@code v} across unit normal {@code n}:
     * {@code v' = (v - 2 * (v · n) * n) * restitution * velocityRetention}.
     */
    public static Vector reflect(Vector velocity, Vector normal, double restitution, double velocityRetention) {
        if (velocity == null || normal == null || normal.lengthSquared() < 1e-12) {
            return velocity == null ? new Vector() : velocity.clone();
        }
        Vector n = normal.clone().normalize();
        double dot = velocity.dot(n);
        double scale = Math.max(0.0, restitution) * Math.max(0.0, velocityRetention);
        return velocity.clone().subtract(n.multiply(2.0 * dot)).multiply(scale);
    }

    /**
     * Computes a block-face surface normal vector.
     */
    public static Vector normalOf(BlockFace face) {
        if (face == null || face == BlockFace.SELF) {
            return new Vector(0, 1, 0);
        }
        return new Vector(face.getModX(), face.getModY(), face.getModZ());
    }

    /**
     * Infers the approximate impact face normal when stepping from {@code previousPos} into a solid block.
     */
    public static Vector inferBlockNormal(Vector previousPos, Vector blockCenter) {
        double dx = previousPos.getX() - blockCenter.getX();
        double dy = previousPos.getY() - blockCenter.getY();
        double dz = previousPos.getZ() - blockCenter.getZ();
        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);
        if (ax >= ay && ax >= az) {
            return new Vector(Math.signum(dx) == 0 ? 1 : Math.signum(dx), 0, 0);
        } else if (ay >= ax && ay >= az) {
            return new Vector(0, Math.signum(dy) == 0 ? 1 : Math.signum(dy), 0);
        } else {
            return new Vector(0, 0, Math.signum(dz) == 0 ? 1 : Math.signum(dz));
        }
    }

    /**
     * Smoothly steers velocity toward a target position while preserving current speed.
     */
    public static Vector steerHoming(Vector velocity, Vector currentPos, Vector targetPos, double homingStrength) {
        double speed = velocity.length();
        if (speed < 1e-8) {
            return velocity.clone();
        }
        Vector desired = targetPos.clone().subtract(currentPos);
        if (desired.lengthSquared() < 1e-8) {
            return velocity.clone();
        }
        desired.normalize().multiply(speed);
        double t = Math.max(0.0, Math.min(1.0, homingStrength));
        Vector blended = velocity.clone().multiply(1.0 - t).add(desired.multiply(t));
        if (blended.lengthSquared() < 1e-8) {
            return desired;
        }
        return blended.normalize().multiply(speed);
    }
}
