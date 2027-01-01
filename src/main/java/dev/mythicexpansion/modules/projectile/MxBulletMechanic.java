package dev.mythicexpansion.modules.projectile;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.UUID;

/**
 * MythicMobs mechanic {@code mxBullet} backed by {@link BulletEngine}.
 */
public final class MxBulletMechanic implements INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {

    private final BulletEngine engine;
    private final BulletEngine.BulletConfig config;

    public MxBulletMechanic(BulletEngine engine, MythicLineConfig mlc) {
        this.engine = engine;
        String rawType = mlc.getString(new String[]{"display", "type", "d"}, "ITEM");
        BulletEngine.DisplayType displayType = "TEXT".equalsIgnoreCase(rawType.trim())
                ? BulletEngine.DisplayType.TEXT
                : BulletEngine.DisplayType.ITEM;
        this.config = new BulletEngine.BulletConfig(
                displayType,
                mlc.getString(new String[]{"material", "item", "mat", "m"}, "ARROW"),
                mlc.getString(new String[]{"text", "label"}, "•"),
                mlc.getDouble(new String[]{"speed", "velocity", "v"}, 1.5),
                mlc.getDouble(new String[]{"gravity", "g"}, 0.0),
                mlc.getDouble(new String[]{"maxDistance", "range", "dist", "r"}, 48.0),
                mlc.getInteger(new String[]{"maxTicks", "duration", "md"}, 100),
                mlc.getDouble(new String[]{"hitRadius", "radius", "hr"}, 0.45),
                mlc.getDouble(new String[]{"scale", "size", "s"}, 0.5),
                mlc.getInteger(new String[]{"customModelData", "model", "cmd"}, 0),
                mlc.getString(new String[]{"onTickSkill", "onTick", "ot"}, ""),
                mlc.getString(new String[]{"onHitSkill", "onHit", "onHitEntity", "oh"}, ""),
                mlc.getString(new String[]{"onHitBlockSkill", "onHitBlock", "ohb"}, ""),
                mlc.getString(new String[]{"onEndSkill", "onEnd", "oe"}, ""),
                mlc.getString(new String[]{"hitConditions", "hc"}, ""),
                mlc.getString(new String[]{"stopConditions", "sc"}, ""),
                mlc.getString(new String[]{"blockConditions", "bc"}, ""),
                mlc.getString(new String[]{"betterModel", "modelId", "bm"}, "")
        );
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        if (engine == null || data == null || data.getCaster() == null || data.getCaster().getEntity() == null) {
            return SkillResult.INVALID_TARGET;
        }
        Entity shooter = data.getCaster().getEntity().getBukkitEntity();
        Location origin = shooter instanceof LivingEntity le ? le.getEyeLocation() : shooter.getLocation();
        engine.spawnBullet(origin, origin.getDirection(), config, data, shooter.getUniqueId());
        return SkillResult.SUCCESS;
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        if (engine == null || data == null || target == null) {
            return SkillResult.INVALID_TARGET;
        }
        Entity shooter = data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getBukkitEntity() : null;
        Location origin = shooter instanceof LivingEntity le ? le.getEyeLocation()
                : (shooter != null ? shooter.getLocation() : BukkitAdapter.adapt(data.getOrigin()));
        Location targetLoc = target.getBukkitEntity() instanceof LivingEntity le
                ? le.getEyeLocation() : BukkitAdapter.adapt(target.getLocation());
        if (origin == null || targetLoc == null || origin.getWorld() == null) {
            return SkillResult.INVALID_TARGET;
        }
        Vector dir = targetLoc.toVector().subtract(origin.toVector());
        UUID shooterId = shooter != null ? shooter.getUniqueId() : null;
        engine.spawnBullet(origin, dir, config, data, shooterId);
        return SkillResult.SUCCESS;
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        if (engine == null || data == null || target == null) {
            return SkillResult.INVALID_TARGET;
        }
        Entity shooter = data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getBukkitEntity() : null;
        Location origin = shooter instanceof LivingEntity le ? le.getEyeLocation()
                : (shooter != null ? shooter.getLocation() : BukkitAdapter.adapt(data.getOrigin()));
        Location targetLoc = BukkitAdapter.adapt(target);
        if (origin == null || targetLoc == null || origin.getWorld() == null) {
            return SkillResult.INVALID_TARGET;
        }
        Vector dir = targetLoc.toVector().subtract(origin.toVector());
        UUID shooterId = shooter != null ? shooter.getUniqueId() : null;
        engine.spawnBullet(origin, dir, config, data, shooterId);
        return SkillResult.SUCCESS;
    }
}
