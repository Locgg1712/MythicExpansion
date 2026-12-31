package dev.mythicexpansion.modules.pin;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.IEntityTargeter;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * MythicMobs targeter {@code @mxEntitiesNearPin{pin=id;radius=8;cond=...}} with owner-scoped
 * pin lookup (falling back to global pins), spherical radius filtering, inline conditions,
 * and sync/region thread safety.
 */
public final class MxEntitiesNearPinTargeter implements IEntityTargeter {

    private final Plugin plugin;
    private final SchedulerAdapter schedulerAdapter;
    private final PinEngine engine;
    private final TargeterConditionEvaluator evaluator;
    private final String pinId;
    private final double radius;
    private final ConditionExpressionParser.ConditionNode conditionTree;
    private final boolean includeCaster;

    public MxEntitiesNearPinTargeter(PinEngine engine, MythicLineConfig mlc) {
        this(null, new SchedulerAdapter(), engine, null, mlc);
    }

    public MxEntitiesNearPinTargeter(Plugin plugin, SchedulerAdapter schedulerAdapter, PinEngine engine, MythicLineConfig mlc) {
        this(plugin, schedulerAdapter, engine, null, mlc);
    }

    public MxEntitiesNearPinTargeter(
            Plugin plugin,
            SchedulerAdapter schedulerAdapter,
            PinEngine engine,
            TargeterConditionEvaluator evaluator,
            MythicLineConfig mlc
    ) {
        this.plugin = plugin;
        this.schedulerAdapter = schedulerAdapter != null ? schedulerAdapter : new SchedulerAdapter();
        this.engine = engine;
        this.evaluator = evaluator;
        this.pinId = mlc.getString(new String[]{"pin", "id", "name", "p"}, "");
        this.radius = Math.max(0.5, mlc.getDouble(new String[]{"radius", "r", "distance"}, 8.0));
        String condRaw = mlc.getString(new String[]{"conditions", "cond", "c"}, "");
        this.conditionTree = ConditionExpressionParser.parse(condRaw);
        boolean defaultIncludeCaster = condRaw == null || condRaw.isBlank();
        this.includeCaster = mlc.getBoolean(new String[]{"includeCaster", "self"}, defaultIncludeCaster);
    }

    Optional<PinDefinition.PinLocation> resolvePin(UUID ownerId) {
        if (engine == null || pinId.isBlank()) {
            return Optional.empty();
        }
        return ownerId != null ? engine.getLocationForOwner(ownerId, pinId) : engine.getLocation(pinId);
    }

    boolean isIncludeCaster() {
        return includeCaster;
    }

    ConditionExpressionParser.ConditionNode getConditionTree() {
        return conditionTree;
    }

    @Override
    public Collection<AbstractEntity> getEntities(SkillMetadata data) {
        UUID ownerId = (data != null && data.getCaster() != null && data.getCaster().getEntity() != null)
                ? data.getCaster().getEntity().getUniqueId()
                : null;
        Optional<PinDefinition.PinLocation> opt = resolvePin(ownerId);
        if (opt.isEmpty() || Bukkit.getServer() == null) {
            return Set.of();
        }
        PinDefinition.PinLocation pin = opt.get();
        World world = Bukkit.getWorld(pin.worldName());
        if (world == null) {
            return Set.of();
        }
        Location center = new Location(world, pin.x(), pin.y(), pin.z());
        double radiusSq = radius * radius;
        return schedulerAdapter.callAtLocationSync(plugin, center, () -> {
            Set<AbstractEntity> result = new HashSet<>();
            for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
                if (entity == null || !entity.isValid()) continue;
                if (!includeCaster && ownerId != null && ownerId.equals(entity.getUniqueId())) continue;
                if (entity.getLocation().distanceSquared(center) > radiusSq) continue;
                AbstractEntity abs = BukkitAdapter.adapt(entity);
                if (conditionTree != null && evaluator != null) {
                    VariableContext entityCtx = MythicMobsContextBuilder.fromSkillMetadata(data, abs);
                    TargeterConditionEvaluator.EntityEvalContext evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                            entity,
                            center,
                            entityCtx,
                            e -> {
                                try {
                                    MythicBukkit mb = MythicBukkit.inst();
                                    return mb != null && mb.getMobManager().isMythicMob(e);
                                } catch (Throwable ignored) {
                                    return false;
                                }
                            }
                    );
                    if (!evaluator.testEntity(conditionTree, evalCtx)) continue;
                }
                result.add(abs);
            }
            return result;
        }, Set.of());
    }
}
