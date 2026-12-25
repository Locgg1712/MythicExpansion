package dev.mythicexpansion.modules.pin;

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

/**
 * MythicMobs mechanic {@code mxPin} for setting, updating, or removing persistent pins and regions.
 */
public final class MxPinMechanic implements INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {

    private final PinEngine engine;
    private final String id;
    private final boolean remove;
    private final double regionRadius;

    public MxPinMechanic(PinEngine engine, MythicLineConfig mlc) {
        this.engine = engine;
        this.id = mlc.getString(new String[]{"id", "pin", "name", "n"}, "");
        this.remove = mlc.getBoolean(new String[]{"remove", "delete", "clear"}, false);
        this.regionRadius = mlc.getDouble(new String[]{"radius", "regionRadius", "r"}, 0.0);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        if (remove) {
            return doRemove();
        }
        AbstractLocation loc = data != null ? data.getOrigin() : null;
        return pinAt(loc);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        if (remove) {
            return doRemove();
        }
        return target != null ? pinAt(target.getLocation()) : SkillResult.INVALID_TARGET;
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        if (remove) {
            return doRemove();
        }
        return pinAt(target);
    }

    private SkillResult doRemove() {
        if (engine == null || id.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        boolean ok = engine.remove(id);
        engine.save();
        return ok ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
    }

    private SkillResult pinAt(AbstractLocation absLoc) {
        if (engine == null || id.isBlank() || absLoc == null) {
            return SkillResult.INVALID_CONFIG;
        }
        Location loc = BukkitAdapter.adapt(absLoc);
        if (loc == null || loc.getWorld() == null) {
            return SkillResult.INVALID_TARGET;
        }
        String worldName = loc.getWorld().getName();
        engine.setLocation(id, worldName, loc.getX(), loc.getY(), loc.getZ());
        if (regionRadius > 0.0) {
            engine.setRegion(PinDefinition.PinRegion.fromCenter(
                    id, worldName, loc.getX(), loc.getY(), loc.getZ(), regionRadius
            ));
        }
        engine.save();
        return SkillResult.SUCCESS;
    }
}
