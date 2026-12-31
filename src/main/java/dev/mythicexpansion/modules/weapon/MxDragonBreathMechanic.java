package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.compat.SafeParticleSpawner;
import dev.mythicexpansion.core.integration.SyncMechanic;
import dev.mythicexpansion.modules.damage.MxDamageMechanic;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Comparator;

public final class MxDragonBreathMechanic implements SyncMechanic, ITargetedEntitySkill {
    private final MythicExpansionPlugin plugin;
    private final MxDamageMechanic damage;
    private final double range, halfAngle;
    private final int limit;

    public MxDragonBreathMechanic(MythicExpansionPlugin plugin, MythicLineConfig config) {
        this.plugin = plugin;
        damage = new MxDamageMechanic(plugin.getDamageEngine(), plugin.getVariableResolver(), config);
        range = Math.clamp(config.getDouble(new String[]{"range"}, 16), 2, 24);
        halfAngle = Math.toRadians(Math.clamp(config.getDouble(new String[]{"angle"}, 54), 10, 100) / 2);
        limit = Math.clamp(config.getInteger(new String[]{"maxTargets"}, 12), 1, 32);
    }

    static boolean contains(Vector axis, Vector offset, double range, double halfAngle) {
        double depth = axis.dot(offset);
        if (depth <= 0 || offset.lengthSquared() > range * range) return false;
        double radius = .65 + depth * Math.tan(halfAngle);
        return offset.lengthSquared() - depth * depth <= radius * radius;
    }

    private static double freePath(Location start, Vector unit, double length) {
        var block = start.getWorld().rayTraceBlocks(start, unit, length, FluidCollisionMode.NEVER, true);
        return block == null ? length : block.getHitPosition().distance(start.toVector());
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        if (!(target.getBukkitEntity() instanceof Player player)) return SkillResult.INVALID_TARGET;
        var ride = plugin.getWeaponSkillEngine().ride(player.getUniqueId());
        if (ride == null || player.getVehicle() != ride.body) return SkillResult.CONDITION_FAILED;
        Location look = player.getLocation();
        Vector axis = look.getDirection();
        look.setPitch(0);
        Vector facing = look.getDirection();
        Location neck = ride.body.getLocation().add(0, 1.86, 0);
        double distance = freePath(neck, facing, 2.45);
        Location mouth = neck.add(facing.clone().multiply(Math.max(0, distance - .08)));
        var world = mouth.getWorld();
        // Scan once per cast. Visual rays never multiply damage to the same victim.
        world.getNearbyLivingEntities(mouth, range).stream()
                .filter(e -> e != player && e != ride.body && !e.isDead() && !e.isInvulnerable())
                .filter(e -> {
                    Vector delta = e.getBoundingBox().getCenter().subtract(mouth.toVector());
                    if (!contains(axis, delta, range, halfAngle)) return false;
                    double d = delta.length();
                    return freePath(mouth, delta.normalize(), d) >= d;
                })
                .sorted(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(mouth)))
                .limit(limit)
                .forEach(e -> damage.castAtEntity(data, BukkitAdapter.adapt(e)));

        Vector right = facing.getCrossProduct(new Vector(0, 1, 0)).normalize();
        Vector up = right.getCrossProduct(axis).normalize();
        for (int i = -10; i <= 10; i++) {
            double x = i / 10.0;
            double y = Math.sin(i * 2.4) * Math.sqrt(1 - x*x);
            Vector dir = axis.clone().add(right.clone().multiply(x * Math.tan(halfAngle)))
                    .add(up.clone().multiply(y * Math.tan(halfAngle))).normalize();
            double end = freePath(mouth, dir, range);
            for (double d = .1; d < end; d += .75) {
                Location at = mouth.clone().add(dir.clone().multiply(d));
                SafeParticleSpawner.spawn(world, Particle.SOUL_FIRE_FLAME, at, 1, .10, .10, .10, .015);
                if (i % 4 == 0) SafeParticleSpawner.spawn(world, Particle.FLAME, at, 1, .08, .08, .08, .01);
                if (i % 5 == 0) SafeParticleSpawner.spawn(world, Particle.SMOKE, at, 1, .16, .16, .16, .02);
            }
        }
        return SkillResult.SUCCESS;
    }
}
