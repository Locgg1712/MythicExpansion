package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.integration.SyncMechanic;
import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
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
import java.util.concurrent.ThreadLocalRandom;

/**
 * Advanced bouncing/homing/piercing projectile mechanic ({@code mxProjectile}) supporting
 * familiar MythicMobs parameter aliases including {@code bounces}/{@code bounce},
 * {@code onBounceSkill}/{@code onbounce}, {@code hitConditions}/{@code conditions}/{@code cond},
 * {@code hitPlayers}/{@code hp}, {@code hitNonPlayers}/{@code hnp}, {@code hitSelf},
 * {@code hitArmorStands}/{@code ha}, {@code hitTargetOnly}/{@code hto},
 * {@code startYOffset}/{@code syo}, {@code startFOffset}/{@code sfo}, {@code startSOffset}/{@code sso},
 * {@code targetYOffset}/{@code tyo}, {@code accuracy}/{@code ac}, {@code horizontalNoise}/{@code hn},
 * {@code verticalNoise}/{@code vn}, {@code hugSurface}, and {@code immuneDelay}/{@code id}.
 */
public final class MxProjectileMechanic implements SyncMechanic, ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {

    private final ProjectileEngine projectileEngine;
    private final VariableResolver variableResolver;

    private final boolean hitAsTrigger;
    private final String model;
    private final String animation;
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
    private final double maxTurnDegPerTick;
    private final boolean targetSwitch;
    private final double hitRadius;
    private final String damageExpr;
    private final String elementExpr;
    private final Particle trailParticle;
    private final boolean stopAtBlock;
    private final boolean fromOrigin;
    private final boolean useEyeDirection;
    private final boolean hitPlayers;
    private final boolean hitNonPlayers;
    private final boolean hitSelf;
    private final boolean hitArmorStands;
    private final boolean hitTargetOnly;
    private final boolean hugSurface;
    private final int immuneDelayTicks;
    private final String startYOffsetExpr;
    private final String startFOffsetExpr;
    private final String startSOffsetExpr;
    private final String targetYOffsetExpr;
    private final double accuracy;
    private final double horizontalNoise;
    private final double verticalNoise;
    private final ConditionExpressionParser.ConditionNode hitConditions;
    private final ConditionExpressionParser.ConditionNode stopConditions;
    private final ConditionExpressionParser.ConditionNode blockConditions;
    private final String onBounceSkill;
    private final String onHitSkill;
    private final String onHitBlockSkill;
    private final String onTickSkill;
    private final String onEndSkill;

    public MxProjectileMechanic(
            ProjectileEngine projectileEngine,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this.projectileEngine = projectileEngine;
        this.variableResolver = variableResolver;
        this.hitAsTrigger = config.getBoolean(new String[]{"hitAsTrigger"}, false);
        this.model = config.getString(new String[]{"model"}, "");
        this.animation = config.getString(new String[]{"anim"}, "");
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
        this.maxTurnDegPerTick = Math.max(0.0, Math.min(180.0,
                config.getDouble(new String[]{"maxTurnDeg", "maxTurnRate", "turnLimit"}, 0.0)));
        this.targetSwitch = config.getBoolean(new String[]{"targetSwitch", "switchTarget"}, false);
        this.hitRadius = config.getDouble(new String[]{"horizontalRadius", "hRadius", "hR", "hitRadius", "hradius", "radius", "r"}, 0.75);
        this.damageExpr = config.getString(new String[]{"damage", "amount"}, "0");
        this.elementExpr = config.getString(new String[]{"element", "type"}, "PHYSICAL");
        this.trailParticle = parseParticle(config.getString(new String[]{"particle", "trail"}, "CRIT"));
        this.stopAtBlock = config.getBoolean(new String[]{"stopAtBlock", "sB"}, true);
        this.useEyeDirection = config.getBoolean(new String[]{"useEyeDirection"}, false);
        this.fromOrigin = config.getBoolean(new String[]{"fromOrigin", "fo", "sourceIsOrigin"}, false);
        this.hitPlayers = config.getBoolean(new String[]{"hitPlayers", "hp"}, true);
        this.hitNonPlayers = config.getBoolean(new String[]{"hitNonPlayers", "hnp"}, true);
        this.hitSelf = config.getBoolean(new String[]{"hitSelf"}, false);
        this.hitArmorStands = config.getBoolean(new String[]{"hitArmorStands", "ha"}, false);
        this.hitTargetOnly = config.getBoolean(new String[]{"hitTargetOnly", "hto"}, false);
        this.hugSurface = config.getBoolean(new String[]{"hugSurface", "hug"}, false);
        this.immuneDelayTicks = Math.max(0, config.getInteger(new String[]{"immuneDelay", "immune", "id"}, 2000));
        this.startYOffsetExpr = config.getString(new String[]{"startYOffset", "syo"}, "0");
        this.startFOffsetExpr = config.getString(new String[]{"startFOffset", "sfo"}, "0");
        this.startSOffsetExpr = config.getString(new String[]{"startSOffset", "sso"}, "0");
        this.targetYOffsetExpr = config.getString(new String[]{"targetYOffset", "targetty", "tyo"}, "0");
        this.accuracy = config.getDouble(new String[]{"accuracy", "ac", "a"}, 1.0);
        this.horizontalNoise = config.getDouble(new String[]{"horizontalNoise", "hn"}, -1.0);
        this.verticalNoise = config.getDouble(new String[]{"verticalNoise", "vn"}, -1.0);
        this.hitConditions = ConditionExpressionParser.parse(
                config.getString(new String[]{"hitConditions", "conditions", "cond", "c"}, "isLiving")
        );
        String stopCondRaw = config.getString(new String[]{"stopConditions", "stopCond", "sc"}, "");
        this.stopConditions = stopCondRaw.isBlank() ? null : ConditionExpressionParser.parse(stopCondRaw);
        String blockCondRaw = config.getString(new String[]{"blockConditions", "blockCond", "bc"}, "");
        this.blockConditions = blockCondRaw.isBlank() ? null : ConditionExpressionParser.parse(blockCondRaw);
        this.onBounceSkill = config.getString(new String[]{"onBounceSkill", "onBounce", "onbounce", "ob"}, "");
        this.onHitSkill = config.getString(new String[]{"onHitSkill", "onHit", "onhit", "oH", "oh"}, "");
        this.onHitBlockSkill = config.getString(new String[]{"onHitBlockSkill", "onBlockHit", "onBlock", "obh", "ohb"}, "");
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
        Location start = MythicMobsContextBuilder.resolveExecutionStartLocation(data, fromOrigin);
        if (start == null || start.getWorld() == null) {
            return SkillResult.INVALID_TARGET;
        }
        AbstractEntity absTarget = targetEntity != null ? BukkitAdapter.adapt(targetEntity) : null;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, absTarget);

        double syo = variableResolver.resolveDouble(startYOffsetExpr, ctx, 0.0);
        double sfo = variableResolver.resolveDouble(startFOffsetExpr, ctx, 0.0);
        double sso = variableResolver.resolveDouble(startSOffsetExpr, ctx, 0.0);
        if (syo != 0.0 || sfo != 0.0 || sso != 0.0) {
            OriginSpec offsetSpec = new OriginSpec(OriginSpec.OriginType.CURRENT, null, 0, syo, 0, sfo, sso, 0, null, null);
            start = OriginResolver.applyOffsets(start.clone(), offsetSpec);
        }

        // Delayed volleys often inherit @self as a target. Never aim back at the launch point.
        Location adjustedTarget = !useEyeDirection && targetLoc != null ? targetLoc.clone() : null;
        if (adjustedTarget != null) {
            double tyo = variableResolver.resolveDouble(targetYOffsetExpr, ctx, 0.0);
            if (tyo != 0.0) {
                adjustedTarget.add(0, tyo, 0);
            }
        }

        Vector direction = adjustedTarget != null && start.getWorld().equals(adjustedTarget.getWorld())
                ? adjustedTarget.toVector().subtract(start.toVector())
                : start.getDirection();
        if (direction.lengthSquared() < 1e-8) {
            direction = start.getDirection();
        }
        direction = BouncePhysics.applyAccuracyNoise(
                direction,
                accuracy,
                horizontalNoise,
                verticalNoise,
                ThreadLocalRandom.current().nextDouble(-1.0, 1.0),
                ThreadLocalRandom.current().nextDouble(-1.0, 1.0)
        );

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
                onHitBlockSkill,
                onTickSkill,
                onEndSkill,
                stopAtBlock,
                hitPlayers,
                hitNonPlayers,
                hitSelf,
                hitArmorStands,
                hitTargetOnly,
                hugSurface,
                immuneDelayTicks,
                stopConditions,
                blockConditions,
                maxTurnDegPerTick
        );

        boolean launched = projectileEngine.launch(data, start, direction, targetEntity, projCfg,
                model, animation, hitAsTrigger);
        return launched ? SkillResult.SUCCESS : SkillResult.ERROR;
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
