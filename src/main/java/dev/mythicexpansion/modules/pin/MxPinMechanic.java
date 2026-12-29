package dev.mythicexpansion.modules.pin;

import dev.mythicexpansion.core.integration.SyncMechanic;
import dev.mythicexpansion.core.context.OriginSpec;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.util.Locale;
import java.util.UUID;

/**
 * MythicMobs mechanic {@code mxPin} for setting, updating, or removing persistent global pins/regions
 * and transient owner-scoped combat pins with optional TTL.
 */
public final class MxPinMechanic implements SyncMechanic, INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {

    private final PinEngine engine;
    private final String id;
    private final boolean remove;
    private final double regionRadius;
    private final long ttlMillis;
    private final boolean globalScope;

    public MxPinMechanic(PinEngine engine, MythicLineConfig mlc) {
        this.engine = engine;
        this.id = OriginSpec.unquoteSinglePair(mlc.getString(new String[]{"id", "pin", "name", "n"}, ""));
        this.remove = mlc.getBoolean(new String[]{"remove", "delete", "clear"}, false);
        this.regionRadius = mlc.getDouble(new String[]{"radius", "regionRadius", "r"}, 0.0);
        double ttlTicks = mlc.getDouble(new String[]{"duration", "ttl", "expireTicks"}, 0.0);
        this.ttlMillis = ttlTicks > 0.0 ? Math.round(ttlTicks * 50.0) : 0L;
        String scope = mlc.getString(new String[]{"scope"}, "caster").trim().toLowerCase(Locale.ROOT);
        this.globalScope = "global".equals(scope);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        UUID owner = resolveOwner(data);
        if (remove) {
            return doRemove(owner);
        }
        AbstractLocation loc = data != null ? data.getOrigin() : null;
        return pinAt(owner, loc);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        UUID owner = resolveOwner(data);
        if (remove) {
            return doRemove(owner);
        }
        return target != null ? pinAt(owner, target.getLocation()) : SkillResult.INVALID_TARGET;
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        UUID owner = resolveOwner(data);
        if (remove) {
            return doRemove(owner);
        }
        return pinAt(owner, target);
    }

    private UUID resolveOwner(SkillMetadata data) {
        if (globalScope || data == null || data.getCaster() == null || data.getCaster().getEntity() == null) {
            return null;
        }
        return data.getCaster().getEntity().getUniqueId();
    }

    private SkillResult doRemove(UUID owner) {
        if (engine == null || id.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        if (owner != null) {
            boolean ok = engine.removeForOwner(owner, id);
            return ok ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
        }
        boolean ok = engine.remove(id);
        engine.save();
        return ok ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
    }

    private SkillResult pinAt(UUID owner, AbstractLocation absLoc) {
        if (engine == null || id.isBlank() || absLoc == null) {
            return SkillResult.INVALID_CONFIG;
        }
        String worldName;
        double x;
        double y;
        double z;
        if (Bukkit.getServer() != null) {
            Location loc = BukkitAdapter.adapt(absLoc);
            if (loc == null || loc.getWorld() == null) {
                return SkillResult.INVALID_TARGET;
            }
            worldName = loc.getWorld().getName();
            x = loc.getX();
            y = loc.getY();
            z = loc.getZ();
        } else {
            if (absLoc.getWorld() == null || absLoc.getWorld().getName() == null) {
                return SkillResult.INVALID_TARGET;
            }
            worldName = absLoc.getWorld().getName();
            x = absLoc.getX();
            y = absLoc.getY();
            z = absLoc.getZ();
        }
        if (owner != null && regionRadius <= 0.0) {
            engine.setLocationForOwner(owner, id, worldName, x, y, z, ttlMillis);
            return SkillResult.SUCCESS;
        }
        if (owner != null) {
            engine.setLocationForOwner(owner, id, worldName, x, y, z, ttlMillis);
        } else {
            engine.setLocationForOwner(null, id, worldName, x, y, z, ttlMillis);
        }
        if (regionRadius > 0.0) {
            engine.setRegion(PinDefinition.PinRegion.fromCenter(id, worldName, x, y, z, regionRadius));
        }
        engine.save();
        return SkillResult.SUCCESS;
    }
}
