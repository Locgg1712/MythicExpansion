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
        if (speed < 1e-8 || homingStrength <= 0.0) {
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
            // The blend scaled desired in place. Opposite vectors can cancel exactly.
            return targetPos.clone().subtract(currentPos).normalize().multiply(speed);
        }
        return blended.normalize().multiply(speed);
    }

    /**
     * Applies horizontal (yaw) and vertical (pitch) angular spread to a direction vector.
     *
     * @param direction           initial direction vector
     * @param accuracy            1.0 = exact, 0.0 = max default spread (45 deg horizontal, 4.5 deg vertical)
     * @param horizontalNoiseDeg  optional explicit horizontal spread in degrees ({@code < 0} uses accuracy formula)
     * @param verticalNoiseDeg    optional explicit vertical spread in degrees ({@code < 0} uses accuracy formula)
     * @param randYawUnit         random sample in {@code [-1.0, 1.0]}
     * @param randPitchUnit       random sample in {@code [-1.0, 1.0]}
     */
    public static Vector applyAccuracyNoise(
            Vector direction,
            double accuracy,
            double horizontalNoiseDeg,
            double verticalNoiseDeg,
            double randYawUnit,
            double randPitchUnit
    ) {
        if (direction == null || direction.lengthSquared() < 1e-12) {
            return direction == null ? new Vector(0, 0, 1) : direction.clone();
        }
        double clampedAcc = Math.max(0.0, Math.min(1.0, accuracy));
        double hDeg = horizontalNoiseDeg >= 0.0 ? horizontalNoiseDeg : (1.0 - clampedAcc) * 45.0;
        double vDeg = verticalNoiseDeg >= 0.0 ? verticalNoiseDeg : (1.0 - clampedAcc) * 4.5;
        if (hDeg <= 1e-6 && vDeg <= 1e-6) {
            return direction.clone();
        }
        double speed = direction.length();
        Vector unit = direction.clone().normalize();

        double yawRad = Math.toRadians(hDeg * Math.max(-1.0, Math.min(1.0, randYawUnit)));
        double cosY = Math.cos(yawRad);
        double sinY = Math.sin(yawRad);
        double rx = unit.getX() * cosY - unit.getZ() * sinY;
        double rz = unit.getX() * sinY + unit.getZ() * cosY;

        double pitchRad = Math.toRadians(vDeg * Math.max(-1.0, Math.min(1.0, randPitchUnit)));
        double horizLen = Math.hypot(rx, rz);
        double currentPitch = Math.atan2(unit.getY(), horizLen);
        double nextPitch = Math.max(-Math.PI * 0.49, Math.min(Math.PI * 0.49, currentPitch + pitchRad));
        double cosP = Math.cos(nextPitch);
        double sinP = Math.sin(nextPitch);

        Vector rotated;
        if (horizLen > 1e-8) {
            rotated = new Vector((rx / horizLen) * cosP, sinP, (rz / horizLen) * cosP);
        } else {
            rotated = new Vector(0.0, sinP, cosP);
        }
        return rotated.normalize().multiply(speed);
    }
}
