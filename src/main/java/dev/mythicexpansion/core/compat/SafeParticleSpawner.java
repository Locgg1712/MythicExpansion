package dev.mythicexpansion.core.compat;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Vibration;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Constructor;

/**
 * Paper {@code 26.x} safe particle spawner that automatically supplies valid default data payloads
 * for typed particles (such as {@code Float} for {@code DRAGON_BREATH} / {@code SCULK_CHARGE},
 * {@code Particle.Spell} for {@code EFFECT} / {@code INSTANT_EFFECT}, {@code Particle.Trail} for
 * {@code TRAIL}, {@code DustOptions} for {@code DUST}, etc.) while keeping compile compatibility
 * across Paper {@code 26.1.2}–{@code 26.4.1+}.
 */
public final class SafeParticleSpawner {

    private SafeParticleSpawner() {}

    /**
     * Resolves a safe non-null default data instance matching {@code particle.getDataType()},
     * or {@code null} when the particle takes {@link Void} data or requires a live server registry
     * that is currently unavailable.
     */
    public static Object defaultDataFor(Particle particle, Location location) {
        if (particle == null) {
            return null;
        }
        Class<?> dataType = particle.getDataType();
        if (dataType == null || dataType == Void.class) {
            return null;
        }
        if (dataType == Float.class) {
            return 1.0f;
        }
        if (dataType == Integer.class) {
            return 0;
        }
        if (dataType == Color.class) {
            return Color.WHITE;
        }
        if (dataType == Particle.DustOptions.class) {
            return new Particle.DustOptions(Color.WHITE, 1.0f);
        }
        if (dataType == Particle.DustTransition.class) {
            return new Particle.DustTransition(Color.WHITE, Color.AQUA, 1.0f);
        }
        String typeName = dataType.getName();
        if ("org.bukkit.Particle$Spell".equals(typeName)) {
            return instantiate(dataType, new Class<?>[]{Color.class, float.class}, new Object[]{Color.WHITE, 1.0f});
        }
        if ("org.bukkit.Particle$Trail".equals(typeName)) {
            Location target = location != null ? location.clone() : null;
            return target != null
                    ? instantiate(dataType, new Class<?>[]{Location.class, Color.class, int.class}, new Object[]{target, Color.WHITE, 20})
                    : null;
        }
        if ("org.bukkit.Particle$Geyser".equals(typeName)) {
            return instantiate(dataType, new Class<?>[]{int.class}, new Object[]{1});
        }
        if ("org.bukkit.Particle$GeyserBase".equals(typeName)) {
            return instantiate(dataType, new Class<?>[]{int.class, float.class}, new Object[]{1, 1.0f});
        }
        if (dataType == Vibration.class) {
            return location != null
                    ? new Vibration(location, new Vibration.Destination.BlockDestination(location), 20)
                    : null;
        }
        if (dataType == BlockData.class) {
            return Bukkit.getServer() != null ? Material.STONE.createBlockData() : null;
        }
        if (dataType == ItemStack.class) {
            return Bukkit.getServer() != null ? new ItemStack(Material.STONE) : null;
        }
        return null;
    }

    public static boolean spawn(
            World world,
            Particle particle,
            Location loc,
            int count,
            double ox,
            double oy,
            double oz,
            double extra
    ) {
        return spawn(world, particle, loc, count, ox, oy, oz, extra, null);
    }

    public static boolean spawn(
            World world,
            Particle particle,
            Location loc,
            int count,
            double ox,
            double oy,
            double oz,
            double extra,
            Object explicitData
    ) {
        if (world == null || particle == null || loc == null) {
            return false;
        }
        try {
            Class<?> dataType = particle.getDataType();
            if (dataType == null || dataType == Void.class) {
                world.spawnParticle(particle, loc, count, ox, oy, oz, extra);
                return true;
            }
            Object data = (explicitData != null && dataType.isInstance(explicitData))
                    ? explicitData
                    : defaultDataFor(particle, loc);
            if (data == null) {
                return false;
            }
            world.spawnParticle(particle, loc, count, ox, oy, oz, extra, data);
            return true;
        } catch (IllegalArgumentException | UnsupportedOperationException ignored) {
            return false;
        }
    }

    /**
     * Distance LOD for decorative particles. Critical warning telegraphs ({@code criticalWarning == true})
     * are never attenuated; decorative particles linearly attenuate between {@code nearRadius} and
     * {@code farRadius} and drop to {@code 0} beyond {@code farRadius}.
     */
    public static int computeLodParticleCount(
            int baseCount,
            double distanceSq,
            double nearRadius,
            double farRadius,
            boolean criticalWarning
    ) {
        if (baseCount <= 0) {
            return 0;
        }
        if (criticalWarning) {
            return baseCount;
        }
        double near = Math.max(0.0, nearRadius);
        double far = Math.max(near + 0.001, farRadius);
        double dist = Math.sqrt(Math.max(0.0, distanceSq));
        if (dist <= near) {
            return baseCount;
        }
        if (dist >= far) {
            return 0;
        }
        double ratio = 1.0 - ((dist - near) / (far - near));
        return Math.max(1, (int) Math.round(baseCount * ratio));
    }

    public static boolean spawnWithLod(
            World world,
            Particle particle,
            Location loc,
            Location viewerLocation,
            int baseCount,
            double ox,
            double oy,
            double oz,
            double extra,
            double nearRadius,
            double farRadius,
            boolean criticalWarning
    ) {
        if (world == null || particle == null || loc == null) {
            return false;
        }
        double distSq = (viewerLocation != null && viewerLocation.getWorld() != null
                && viewerLocation.getWorld().equals(loc.getWorld()))
                ? viewerLocation.distanceSquared(loc)
                : 0.0;
        int effectiveCount = computeLodParticleCount(baseCount, distSq, nearRadius, farRadius, criticalWarning);
        if (effectiveCount <= 0) {
            return false;
        }
        return spawn(world, particle, loc, effectiveCount, ox, oy, oz, extra, null);
    }

    private static Object instantiate(Class<?> type, Class<?>[] paramTypes, Object[] args) {
        try {
            Constructor<?> ctor = type.getConstructor(paramTypes);
            return ctor.newInstance(args);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
