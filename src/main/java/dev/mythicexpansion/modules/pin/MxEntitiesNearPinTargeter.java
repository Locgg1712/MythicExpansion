package dev.mythicexpansion.modules.pin;

import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.IEntityTargeter;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * MythicMobs targeter {@code @mxEntitiesNearPin{pin=id;radius=8}} with sync/region thread safety.
 */
public final class MxEntitiesNearPinTargeter implements IEntityTargeter {

    private final Plugin plugin;
    private final SchedulerAdapter schedulerAdapter;
    private final PinEngine engine;
    private final String pinId;
    private final double radius;

    public MxEntitiesNearPinTargeter(PinEngine engine, MythicLineConfig mlc) {
        this(null, new SchedulerAdapter(), engine, mlc);
    }

    public MxEntitiesNearPinTargeter(Plugin plugin, SchedulerAdapter schedulerAdapter, PinEngine engine, MythicLineConfig mlc) {
        this.plugin = plugin;
        this.schedulerAdapter = schedulerAdapter != null ? schedulerAdapter : new SchedulerAdapter();
        this.engine = engine;
        this.pinId = mlc.getString(new String[]{"pin", "id", "name", "p"}, "");
        this.radius = Math.max(0.5, mlc.getDouble(new String[]{"radius", "r", "distance"}, 8.0));
    }

    @Override
    public Collection<AbstractEntity> getEntities(SkillMetadata data) {
        if (engine == null || pinId.isBlank()) {
            return Set.of();
        }
        Optional<PinDefinition.PinLocation> opt = engine.getLocation(pinId);
        if (opt.isEmpty() || Bukkit.getServer() == null) {
            return Set.of();
        }
        PinDefinition.PinLocation pin = opt.get();
        World world = Bukkit.getWorld(pin.worldName());
        if (world == null) {
            return Set.of();
        }
        Location center = new Location(world, pin.x(), pin.y(), pin.z());
        return schedulerAdapter.callAtLocationSync(plugin, center, () -> {
            Set<AbstractEntity> result = new HashSet<>();
            for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
                if (entity != null && entity.isValid()) {
                    result.add(BukkitAdapter.adapt(entity));
                }
            }
            return result;
        }, Set.of());
    }
}
