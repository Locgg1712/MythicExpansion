package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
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
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.Locale;

/**
 * Advanced bouncing/homing/piercing projectile mechanic ({@code mxProjectile}) supporting
 * all specified parameter aliases: {@code bounces}/{@code bounce}, {@code onBounceSkill}/{@code onbounce},
 * {@code hitConditions}/{@code conditions}/{@code cond}.
 */
public final class MxProjectileMechanic implements ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {

    private final ProjectileEngine projectileEngine;
    private final VariableResolver variableResolver;

    private final String velocityExpr;
    private final String gravityExpr;
    private final String bouncesExpr;
    private final double restitution;
    private final double velocityRetention;
    private final boolean bounceEntities;
    private final int lifetimeTicks;
    private final double maxRange;
    private final int piercing;
    private final boolean homing;
    private final double homingStrength;
    private final double homingRadius;
    private final boolean targetSwitch;
    private final double hitRadius;
    private final String damageExpr;
    private final String elementExpr;
    private final Particle trailParticle;
    private final ConditionExpressionParser.ConditionNode hitConditions;
    private final String onBounceSkill;
    private final String onHitSkill;
    private final String onTickSkill;
    private final String onEndSkill;

    public MxProjectileMechanic(
            ProjectileEngine projectileEngine,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this.projectileEngine = projectileEngine;
        this.variableResolver = variableResolver;
        this.velocityExpr = config.getString(new String[]{"velocity", "v", "speed"}, "1.5");
        this.gravityExpr = config.getString(new String[]{"gravity", "g"}, "0.03");
        this.bouncesExpr = config.getString(new String[]{"bounces", "bounce"}, "0");
        double bv = config.getDouble(new String[]{"bounceVelocity", "bv"}, -1.0);
        this.restitution = bv >= 0.0
                ? bv
                : config.getDouble(new String[]{"restitution", "elasticity", "bounceCoeff"}, 0.9);
        this.velocityRetention = bv >= 0.0
                ? 1.0
                : config.getDouble(new String[]{"velocityRetention", "retention"}, 1.0);
        this.bounceEntities = config.getBoolean(new String[]{"bounceEntities", "entityBounce"}, false);
        this.lifetimeTicks = config.getInteger(new String[]{"duration", "lifetime", "maxDuration", "md", "d"}, 200);
        this.maxRange = config.getDouble(new String[]{"maxRange", "range", "mr"}, 40.0);
        boolean stopAtEntity = config.getBoolean(new String[]{"stopAtEntity", "sE"}, true);
        int configuredPierce = config.getInteger(new String[]{"pierce", "piercing"}, 0);
        this.piercing = (!stopAtEntity && configuredPierce == 0) ? 64 : configuredPierce;
        this.homing = config.getBoolean(new String[]{"homing", "h"}, false);
        this.homingStrength = config.getDouble(new String[]{"homingStrength", "hs"}, 0.2);
        this.homingRadius = config.getDouble(new String[]{"homingRadius", "hr"}, 12.0);
        this.targetSwitch = config.getBoolean(new String[]{"targetSwitch", "switchTarget"}, false);
        this.hitRadius = config.getDouble(new String[]{"horizontalRadius", "hRadius", "hR", "hitRadius", "hradius", "radius", "r"}, 0.75);
        this.damageExpr = config.getString(new String[]{"damage", "amount"}, "0");
        this.elementExpr = config.getString(new String[]{"element", "type"}, "PHYSICAL");
        this.trailParticle = parseParticle(config.getString(new String[]{"particle", "trail"}, "CRIT"));
        this.hitConditions = ConditionExpressionParser.parse(
                config.getString(new String[]{"hitConditions", "conditions", "cond", "c"}, "isLiving")
        );
        this.onBounceSkill = config.getString(new String[]{"onBounceSkill", "onBounce", "onbounce", "ob"}, "");
        this.onHitSkill = config.getString(new String[]{"onHitSkill", "onHit", "onhit", "oH", "oh"}, "");
        this.onTickSkill = config.getString(new String[]{"onTickSkill", "onTick", "ontick", "oT", "ot"}, "");
        this.onEndSkill = config.getString(new String[]{"onEndSkill", "onEnd", "onend", "oE", "oe"}, "");
    }

    /**
     * Parses MythicMobs {@code bounces} attribute supporting both boolean ({@code bounces=true})
     * and numeric expressions ({@code bounces=5} or {@code bounces=<caster.level>}).
     */
    public static int parseBouncesValue(String rawExpr, VariableResolver resolver, VariableContext ctx) {
        if (rawExpr == null || rawExpr.isBlank()) {
            return 0;
        }
        String resolved = resolver.resolveString(rawExpr, ctx).trim();
        if (resolved.equalsIgnoreCase("true")) {
            return 5;
        }
        if (resolved.equalsIgnoreCase("false")) {
            return 0;
        }
        return Math.max(0, resolver.resolveInt(resolved, ctx, 0));
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        return launchInternal(data, null, null);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        Location targetLoc = target != null ? BukkitAdapter.adapt(target.getLocation()) : null;
        Entity targetEntity = target != null ? target.getBukkitEntity() : null;
        if (targetEntity instanceof LivingEntity living) {
            targetLoc = living.getEyeLocation();
        }
        return launchInternal(data, targetLoc, targetEntity);
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        Location targetLoc = target != null ? BukkitAdapter.adapt(target) : null;
        return launchInternal(data, targetLoc, null);
    }

    private SkillResult launchInternal(SkillMetadata data, Location targetLoc, Entity targetEntity) {
        Location start = resolveStartLocation(data);
        if (start == null || start.getWorld() == null) {
            return SkillResult.INVALID_TARGET;
        }
        Vector direction = targetLoc != null && start.getWorld().equals(targetLoc.getWorld())
                ? targetLoc.toVector().subtract(start.toVector())
                : start.getDirection();
        if (direction.lengthSquared() < 1e-8) {
            direction = start.getDirection();
        }

        AbstractEntity absTarget = targetEntity != null ? BukkitAdapter.adapt(targetEntity) : null;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, absTarget);
        ProjectileConfig projCfg = new ProjectileConfig(
                Math.max(0.05, variableResolver.resolveDouble(velocityExpr, ctx, 1.5)),
                variableResolver.resolveDouble(gravityExpr, ctx, 0.03),
                parseBouncesValue(bouncesExpr, variableResolver, ctx),
                restitution,
                velocityRetention,
                bounceEntities,
                lifetimeTicks,
                maxRange,
                piercing,
                homing,
                homingStrength,
                homingRadius,
                targetSwitch,
                hitRadius,
                Math.max(0.0, variableResolver.resolveDouble(damageExpr, ctx, 0.0)),
                DamageElement.of(variableResolver.resolveString(elementExpr, ctx)),
                trailParticle,
                hitConditions,
                onBounceSkill,
                onHitSkill,
                onTickSkill,
                onEndSkill
        );

        boolean launched = projectileEngine.launch(data, start, direction, targetEntity, projCfg);
        return launched ? SkillResult.SUCCESS : SkillResult.ERROR;
    }

    private static Location resolveStartLocation(SkillMetadata data) {
        if (data == null) return null;
        if (data.getCaster() != null && data.getCaster().getEntity() != null) {
            Entity bukkit = data.getCaster().getEntity().getBukkitEntity();
            if (bukkit instanceof LivingEntity living) {
                return living.getEyeLocation();
            }
            if (bukkit != null) {
                return bukkit.getLocation();
            }
        }
        return data.getOrigin() != null ? BukkitAdapter.adapt(data.getOrigin()) : null;
    }

    public static Particle parseParticle(String name) {
        if (name == null || name.isBlank() || name.equalsIgnoreCase("none")) {
            return null;
        }
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Particle.CRIT;
        }
    }
}
