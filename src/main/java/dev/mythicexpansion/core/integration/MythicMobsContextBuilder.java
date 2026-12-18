package dev.mythicexpansion.core.integration;

import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Extracts a {@link VariableContext} from official MythicMobs {@link SkillMetadata} and targets.
 */
public final class MythicMobsContextBuilder {

    public static final String PARAMETER_SCOPE_METADATA_KEY = "mythicexpansion.parameter_scope";
    public static final String CUSTOM_ORIGIN_SET_KEY = "mythicexpansion.custom_origin_set";

    private MythicMobsContextBuilder() {}

    /**
     * Adapts a MythicMobs {@link AbstractLocation} to a Bukkit {@link Location}, falling back safely
     * when running outside a booted Paper server (e.g., offline unit tests).
     */
    public static Location adaptLocation(AbstractLocation abs) {
        if (abs == null) {
            return null;
        }
        if (org.bukkit.Bukkit.getServer() != null) {
            return BukkitAdapter.adapt(abs);
        }
        return new Location(null, abs.getX(), abs.getY(), abs.getZ(), abs.getYaw(), abs.getPitch());
    }

    /**
     * Resolves the effective start location for projectile, raytrace, and chain mechanics.
     * Honors explicitly overridden skill origins (set by {@code mxOrigin} or {@code mxSkill{origin=...}})
     * as well as explicit {@code fromOrigin=true} flags before falling back to caster eye location.
     */
    public static Location resolveExecutionStartLocation(SkillMetadata data, boolean forceFromOrigin) {
        if (data == null) {
            return null;
        }
        boolean customOrigin = forceFromOrigin || Boolean.TRUE.equals(
                data.getMetadata(Boolean.class, CUSTOM_ORIGIN_SET_KEY).orElse(Boolean.FALSE)
        );
        if (customOrigin && data.getOrigin() != null) {
            return adaptLocation(data.getOrigin());
        }
        if (data.getCaster() != null && data.getCaster().getEntity() != null) {
            Entity bukkit = data.getCaster().getEntity().getBukkitEntity();
            if (bukkit instanceof LivingEntity living) {
                return living.getEyeLocation();
            }
            if (bukkit != null) {
                return bukkit.getLocation();
            }
        }
        return adaptLocation(data.getOrigin());
    }

    /**
     * Builds a populated {@link VariableContext} directly from Bukkit entities (used by AI goals and listeners
     * where no {@link SkillMetadata} is present). Gracefully handles offline/test environments without MythicBukkit.
     */
    public static VariableContext fromEntities(Entity caster, Entity target, Location origin) {
        VariableContext.Builder builder = VariableContext.builder();
        if (origin != null) {
            builder.skillVar("origin.x", origin.getX())
                    .skillVar("origin.y", origin.getY())
                    .skillVar("origin.z", origin.getZ())
                    .skillVar("origin.yaw", origin.getYaw())
                    .skillVar("origin.pitch", origin.getPitch());
        }
        if (caster != null) {
            builder.casterId(caster.getUniqueId());
            populateBukkitEntityVars(builder, caster, true);
            populateMythicMobVarsSafe(builder, caster);
            if (caster instanceof OfflinePlayer op) {
                builder.placeholderPlayer(op);
            }
        }
        if (target != null) {
            builder.targetId(target.getUniqueId());
            populateBukkitEntityVars(builder, target, false);
            if (target instanceof Player p) {
                builder.placeholderPlayer(p);
            }
            Location ref = caster != null ? caster.getLocation() : origin;
            Location targetLoc = target.getLocation();
            if (ref != null && targetLoc != null
                    && (ref.getWorld() == null || targetLoc.getWorld() == null || ref.getWorld().equals(targetLoc.getWorld()))) {
                double dist = ref.toVector().distance(targetLoc.toVector());
                builder.skillVar("distance", dist);
                builder.targetVar("distance", dist);
            }
        }
        return builder.build();
    }

    private static void populateMythicMobVarsSafe(VariableContext.Builder builder, Entity caster) {
        try {
            if (MythicBukkit.inst() == null || MythicBukkit.inst().getMobManager() == null) {
                return;
            }
            MythicBukkit.inst().getMobManager().getActiveMob(caster.getUniqueId()).ifPresent(activeMob -> {
                builder.casterVar("level", activeMob.getLevel())
                        .casterVar("power", activeMob.getPower())
                        .casterVar("damage", activeMob.getDamage())
                        .casterVar("armor", activeMob.getArmor())
                        .casterVar("stance", activeMob.getStance() == null ? "" : activeMob.getStance())
                        .casterVar("faction", activeMob.getFaction() == null ? "" : activeMob.getFaction())
                        .casterVar("mobtype", activeMob.getMobType());
            });
        } catch (Throwable ignored) {
            // Safe fallback when MythicBukkit is not initialized (e.g., unit tests)
        }
    }

    @SuppressWarnings("deprecation")
    private static void populateBukkitEntityVars(VariableContext.Builder builder, Entity entity, boolean isCaster) {
        if (entity instanceof LivingEntity living) {
            double hp = living.getHealth();
            double maxHp = Math.max(20.0, hp);
            try {
                if (org.bukkit.Bukkit.getServer() != null) {
                    var attr = living.getAttribute(Attribute.MAX_HEALTH);
                    if (attr != null) {
                        maxHp = attr.getValue();
                    }
                } else {
                    double deprecatedMax = living.getMaxHealth();
                    if (deprecatedMax > 0.0) {
                        maxHp = deprecatedMax;
                    }
                }
            } catch (Throwable ignored) {
                double deprecatedMax = living.getMaxHealth();
                if (deprecatedMax > 0.0) {
                    maxHp = deprecatedMax;
                }
            }
            double pct = maxHp > 0 ? (hp / maxHp) * 100.0 : 0.0;
            if (isCaster) {
                builder.casterVar("hp", hp)
                        .casterVar("health", hp)
                        .casterVar("mhp", maxHp)
                        .casterVar("maxhealth", maxHp)
                        .casterVar("hppct", pct)
                        .casterVar("absorption", living.getAbsorptionAmount());
            } else {
                builder.targetVar("hp", hp)
                        .targetVar("health", hp)
                        .targetVar("mhp", maxHp)
                        .targetVar("maxhealth", maxHp)
                        .targetVar("hppct", pct)
                        .targetVar("absorption", living.getAbsorptionAmount());
            }
        }
        Location loc = entity.getLocation();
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
    }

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
            if (data.getTrigger() != null) {
                AbstractEntity trig = data.getTrigger();
                builder.triggerId(trig.getUniqueId());
                populateTriggerEntityVars(builder, trig);
                if (trig.getBukkitEntity() instanceof OfflinePlayer op && builder.build().getPlaceholderPlayer() == null) {
                    builder.placeholderPlayer(op);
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

    /**
     * Builds a populated {@link VariableContext} from a MythicMobs {@link io.lumine.mythic.api.drops.DropMetadata}
     * and optional {@link io.lumine.mythic.core.items.MythicItem} for item attribute and drop table expressions.
     */
    public static VariableContext fromDropMetadata(
            io.lumine.mythic.api.drops.DropMetadata dropMeta,
            io.lumine.mythic.core.items.MythicItem item
    ) {
        VariableContext.Builder builder = VariableContext.builder();
        if (item != null) {
            builder.itemVar("name", item.getInternalName())
                    .itemVar("display", item.getDisplayName() != null ? item.getDisplayName() : item.getInternalName())
                    .itemVar("amount", item.getAmount());
        }
        if (dropMeta != null) {
            double level = dropMeta.getLevel();
            builder.dropVar("level", level)
                    .dropVar("amount", dropMeta.getAmount())
                    .dropVar("bias", dropMeta.getBias())
                    .dropVar("generations", dropMeta.getGenerations())
                    .itemVar("droplevel", level);

            SkillCaster caster = dropMeta.getCaster();
            if (caster == null && dropMeta.getDropper() != null) {
                caster = dropMeta.getDropper().orElse(null);
            }
            if (caster != null) {
                builder.casterVar("level", caster.getLevel())
                        .casterVar("power", caster.getPower())
                        .casterVar("name", caster.getName());
                if (caster instanceof ActiveMob activeMob) {
                    builder.casterVar("damage", activeMob.getDamage())
                            .casterVar("armor", activeMob.getArmor())
                            .casterVar("mobtype", activeMob.getMobType());
                }
                AbstractEntity casterEntity = caster.getEntity();
                if (casterEntity != null) {
                    builder.casterId(casterEntity.getUniqueId());
                    populateEntityVars(builder, casterEntity, true);
                    if (casterEntity.getBukkitEntity() instanceof OfflinePlayer op) {
                        builder.placeholderPlayer(op);
                    }
                }
            }

            AbstractEntity trigger = dropMeta.getTrigger();
            if (trigger == null && dropMeta.getCause() != null) {
                trigger = dropMeta.getCause().orElse(null);
            }
            if (trigger != null) {
                builder.triggerId(trigger.getUniqueId());
                builder.targetId(trigger.getUniqueId());
                populateTriggerEntityVars(builder, trigger);
                populateEntityVars(builder, trigger, false);
                if (trigger.getBukkitEntity() instanceof Player p) {
                    builder.placeholderPlayer(p);
                }
            }
        }
        return builder.build();
    }

    private static void populateTriggerEntityVars(VariableContext.Builder builder, AbstractEntity entity) {
        if (entity == null) return;
        if (entity.getName() != null) {
            builder.triggerVar("name", entity.getName());
        }
        if (entity.isLiving()) {
            double hp = entity.getHealth();
            double maxHp = entity.getMaxHealth();
            double pct = maxHp > 0 ? (hp / maxHp) * 100.0 : 0.0;
            builder.triggerVar("hp", hp)
                    .triggerVar("health", hp)
                    .triggerVar("mhp", maxHp)
                    .triggerVar("maxhealth", maxHp)
                    .triggerVar("hppct", pct);
        }
        AbstractLocation loc = entity.getLocation();
        if (loc != null) {
            builder.triggerVar("x", loc.getX())
                    .triggerVar("y", loc.getY())
                    .triggerVar("z", loc.getZ());
        }
        Entity bukkit = entity.getBukkitEntity();
        if (bukkit instanceof LivingEntity living) {
            builder.triggerVar("absorption", living.getAbsorptionAmount());
        }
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
