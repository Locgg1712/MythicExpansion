package dev.mythicexpansion.modules.pin;

import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.ILocationTargeter;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * MythicMobs targeter {@code @mxBlocksInPinRegion{pin=id;limit=512;step=1}}.
 */
public final class MxBlocksInPinRegionTargeter implements ILocationTargeter {

    private static final int HARD_CAP = 4096;

    private final PinEngine engine;
    private final String pinId;
    private final int limit;
    private final int step;

    public MxBlocksInPinRegionTargeter(PinEngine engine, MythicLineConfig mlc) {
        this.engine = engine;
        this.pinId = mlc.getString(new String[]{"pin", "id", "region", "p"}, "");
        this.limit = Math.max(1, Math.min(HARD_CAP, mlc.getInteger(new String[]{"limit", "max", "l"}, 512)));
        this.step = Math.max(1, mlc.getInteger(new String[]{"step", "stride"}, 1));
    }

    @Override
    public Collection<AbstractLocation> getLocations(SkillMetadata data) {
        if (engine == null || pinId.isBlank()) {
            return Set.of();
        }
        Optional<PinDefinition.PinRegion> opt = engine.getRegion(pinId);
        if (opt.isEmpty() || Bukkit.getServer() == null) {
            return Set.of();
        }
        PinDefinition.PinRegion reg = opt.get();
        World world = Bukkit.getWorld(reg.worldName());
        if (world == null) {
            return Set.of();
        }
        Set<AbstractLocation> out = new HashSet<>();
        int minX = (int) Math.floor(reg.minX());
        int minY = (int) Math.floor(reg.minY());
        int minZ = (int) Math.floor(reg.minZ());
        int maxX = (int) Math.floor(reg.maxX());
        int maxY = (int) Math.floor(reg.maxY());
        int maxZ = (int) Math.floor(reg.maxZ());
        outer:
        for (int x = minX; x <= maxX; x += step) {
            for (int y = minY; y <= maxY; y += step) {
                for (int z = minZ; z <= maxZ; z += step) {
                    if (!reg.contains(reg.worldName(), x + 0.5, y + 0.5, z + 0.5)) {
                        continue;
                    }
                    out.add(BukkitAdapter.adapt(new Location(world, x + 0.5, y + 0.5, z + 0.5)));
                    if (out.size() >= limit) {
                        break outer;
                    }
                }
            }
        }
        return out;
    }
}
