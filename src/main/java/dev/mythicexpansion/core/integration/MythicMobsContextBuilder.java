package dev.mythicexpansion.core.integration;

import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Extracts a {@link VariableContext} from official MythicMobs {@link SkillMetadata} and targets.
 */
public final class MythicMobsContextBuilder {

    public static final String PARAMETER_SCOPE_METADATA_KEY = "mythicexpansion.parameter_scope";

    private MythicMobsContextBuilder() {}

    public static VariableContext fromSkillMetadata(SkillMetadata data, AbstractEntity target) {
        VariableContext.Builder builder = VariableContext.builder();

        if (data != null) {
            ParameterScope scope = data.getMetadata(ParameterScope.class, PARAMETER_SCOPE_METADATA_KEY)
                    .orElseGet(() -> ParameterScope.root(data.getParameters()));
            builder.parameterScope(scope);

            builder.skillVar("power", data.getPower());
            AbstractLocation origin = data.getOrigin();
            if (origin != null) {
                builder.skillVar("origin.x", origin.getX());
                builder.skillVar("origin.y", origin.getY());
                builder.skillVar("origin.z", origin.getZ());
                builder.skillVar("origin.yaw", origin.getYaw());
                builder.skillVar("origin.pitch", origin.getPitch());
            }

            SkillCaster caster = data.getCaster();
            if (caster != null) {
                builder.casterVar("level", caster.getLevel());
                builder.casterVar("power", caster.getPower());
                builder.casterVar("name", caster.getName());
                if (caster instanceof ActiveMob activeMob) {
                    builder.casterVar("damage", activeMob.getDamage());
                    builder.casterVar("armor", activeMob.getArmor());
                    builder.casterVar("stance", activeMob.getStance() == null ? "" : activeMob.getStance());
                    builder.casterVar("faction", activeMob.getFaction() == null ? "" : activeMob.getFaction());
                    builder.casterVar("mobtype", activeMob.getMobType());
                }
                AbstractEntity casterEntity = caster.getEntity();
                if (casterEntity != null) {
                    builder.casterId(casterEntity.getUniqueId());
                    populateEntityVars(builder, casterEntity, true);
                    Entity bukkit = casterEntity.getBukkitEntity();
                    if (bukkit instanceof OfflinePlayer op) {
                        builder.placeholderPlayer(op);
                    }
                }
            }
        }

        if (target != null) {
            builder.targetId(target.getUniqueId());
            populateEntityVars(builder, target, false);
            if (target.getBukkitEntity() instanceof Player p) {
                builder.placeholderPlayer(p);
            }
            if (data != null && data.getCaster() != null && data.getCaster().getEntity() != null) {
                AbstractLocation casterLoc = data.getCaster().getEntity().getLocation();
                AbstractLocation targetLoc = target.getLocation();
                if (casterLoc != null && targetLoc != null
                        && casterLoc.getWorld() != null && casterLoc.getWorld().equals(targetLoc.getWorld())) {
                    double dist = casterLoc.distance(targetLoc);
                    builder.skillVar("distance", dist);
                    builder.targetVar("distance", dist);
                }
            }
        }

        return builder.build();
    }

    private static void populateEntityVars(VariableContext.Builder builder, AbstractEntity entity, boolean isCaster) {
        if (entity.isLiving()) {
            double hp = entity.getHealth();
            double maxHp = entity.getMaxHealth();
            double pct = maxHp > 0 ? (hp / maxHp) * 100.0 : 0.0;
            if (isCaster) {
                builder.casterVar("hp", hp)
                        .casterVar("health", hp)
                        .casterVar("mhp", maxHp)
                        .casterVar("maxhealth", maxHp)
                        .casterVar("hppct", pct);
            } else {
                builder.targetVar("hp", hp)
                        .targetVar("health", hp)
                        .targetVar("mhp", maxHp)
                        .targetVar("maxhealth", maxHp)
                        .targetVar("hppct", pct);
            }
        }
        AbstractLocation loc = entity.getLocation();
        if (loc != null) {
            if (isCaster) {
                builder.casterVar("x", loc.getX())
                        .casterVar("y", loc.getY())
                        .casterVar("z", loc.getZ());
            } else {
                builder.targetVar("x", loc.getX())
                        .targetVar("y", loc.getY())
                        .targetVar("z", loc.getZ());
            }
        }
        Entity bukkit = entity.getBukkitEntity();
        if (bukkit instanceof LivingEntity living) {
            if (isCaster) {
                builder.casterVar("absorption", living.getAbsorptionAmount());
            } else {
                builder.targetVar("absorption", living.getAbsorptionAmount());
            }
        }
    }
}
