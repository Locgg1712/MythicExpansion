package dev.mythicexpansion.core.context;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/**
 * Resolves custom execution origins from caster, target, explicit coordinates,
 * Cartesian offsets, and directional (forward/side/up) offsets.
 */
public final class OriginResolver {

    private OriginResolver() {}

    public static Location resolve(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity
    ) {
        Location base = resolveBase(spec, currentOrigin, casterEntity, targetEntity);
        if (base == null) {
            return null;
        }
        return applyOffsets(base.clone(), spec);
    }

    private static Location resolveBase(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity
    ) {
        return switch (spec.type()) {
            case CASTER -> casterEntity != null ? casterEntity.getLocation() : currentOrigin;
            case CASTER_EYE -> {
                if (casterEntity instanceof LivingEntity living) {
                    yield living.getEyeLocation();
                }
                yield casterEntity != null ? casterEntity.getLocation() : currentOrigin;
            }
            case TARGET -> targetEntity != null ? targetEntity.getLocation() : currentOrigin;
            case TARGET_EYE -> {
                if (targetEntity instanceof LivingEntity living) {
                    yield living.getEyeLocation();
                }
                yield targetEntity != null ? targetEntity.getLocation() : currentOrigin;
            }
            case EXPLICIT -> {
                World world = null;
                if (spec.worldName() != null && !spec.worldName().isBlank()) {
                    world = Bukkit.getWorld(spec.worldName());
                }
                if (world == null && currentOrigin != null) {
                    world = currentOrigin.getWorld();
                }
                if (world == null && casterEntity != null) {
                    world = casterEntity.getWorld();
                }
                if (world == null) {
                    yield null;
                }
                float yaw = spec.yaw() != null ? spec.yaw() : (currentOrigin != null ? currentOrigin.getYaw() : 0f);
                float pitch = spec.pitch() != null ? spec.pitch() : (currentOrigin != null ? currentOrigin.getPitch() : 0f);
                yield new Location(world, spec.x(), spec.y(), spec.z(), yaw, pitch);
            }
            case CURRENT -> currentOrigin != null ? currentOrigin : (casterEntity != null ? casterEntity.getLocation() : null);
        };
    }

    /**
     * Applies world offsets and directional basis offsets (forward, right/side, up).
     * Pure geometric helper testable without a running server.
     */
    public static Location applyOffsets(Location base, OriginSpec spec) {
        if (spec.yaw() != null) {
            base.setYaw(spec.yaw());
        }
        if (spec.pitch() != null) {
            base.setPitch(spec.pitch());
        }

        if (spec.type() != OriginSpec.OriginType.EXPLICIT) {
            base.add(spec.x(), spec.y(), spec.z());
        }

        if (spec.forward() != 0.0 || spec.side() != 0.0 || spec.up() != 0.0) {
            Vector forwardVec = base.getDirection();
            if (forwardVec.lengthSquared() < 1e-8) {
                forwardVec = new Vector(0, 0, 1);
            } else {
                forwardVec.normalize();
            }

            Vector worldUp = new Vector(0, 1, 0);
            Vector rightVec = forwardVec.clone().crossProduct(worldUp);
            if (rightVec.lengthSquared() < 1e-8) {
                // Looking straight up/down: derive right vector from yaw
                double yawRad = Math.toRadians(base.getYaw());
                rightVec = new Vector(-Math.cos(yawRad), 0, -Math.sin(yawRad));
            } else {
                rightVec.normalize();
            }
            Vector localUp = rightVec.clone().crossProduct(forwardVec).normalize();

            Vector delta = new Vector()
                    .add(forwardVec.multiply(spec.forward()))
                    .add(rightVec.multiply(spec.side()))
                    .add(localUp.multiply(spec.up()));
            base.add(delta);
        }
        return base;
    }
}
