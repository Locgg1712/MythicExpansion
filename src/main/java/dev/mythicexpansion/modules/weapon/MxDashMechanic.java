package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

/**
 * {@code mxDash} / {@code mxLeap} / {@code mxVelocity} mechanic for crisp directional dashes,
 * backdashes, aerial leaps, and knockback impulses using math expressions.
 */
public final class MxDashMechanic implements INoTargetSkill, ITargetedEntitySkill {

    private final VariableResolver variableResolver;
    private final String forwardExpr;
    private final String upExpr;
    private final String sideExpr;
    private final String maxSpeedExpr;
    private final boolean resetFall;
    private final boolean addMode;
    private final boolean lookFacing;

    public MxDashMechanic(VariableResolver variableResolver, MythicLineConfig config) {
        this.variableResolver = variableResolver;
        this.forwardExpr = config.getString(new String[]{"forward", "f", "speed", "s"}, "1.2");
        this.upExpr = config.getString(new String[]{"up", "y", "vertical"}, "0.1");
        this.sideExpr = config.getString(new String[]{"side", "strafe", "x"}, "0.0");
        this.maxSpeedExpr = config.getString(new String[]{"maxSpeed", "max", "clamp"}, "3.5");
        this.resetFall = config.getBoolean(new String[]{"resetFall", "noFall"}, true);
        String mode = config.getString(new String[]{"mode", "m"}, "SET");
        this.addMode = "ADD".equalsIgnoreCase(mode);
        String facing = config.getString(new String[]{"facing", "dir"}, "HORIZONTAL");
        this.lookFacing = "LOOK".equalsIgnoreCase(facing) || "3D".equalsIgnoreCase(facing);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return applyDash(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return applyDash(data, target);
    }

    private SkillResult applyDash(SkillMetadata data, AbstractEntity target) {
        if (target == null || target.getBukkitEntity() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        Entity entity = target.getBukkitEntity();
        Location loc = entity.getLocation();
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);

        double forward = variableResolver.resolveDouble(forwardExpr, ctx, 1.2);
        double up = variableResolver.resolveDouble(upExpr, ctx, 0.1);
        double side = variableResolver.resolveDouble(sideExpr, ctx, 0.0);
        double maxSpeed = Math.max(0.1, variableResolver.resolveDouble(maxSpeedExpr, ctx, 3.5));

        Vector impulse = computeVelocity(loc.getYaw(), loc.getPitch(), forward, up, side, maxSpeed, lookFacing);
        if (resetFall) {
            entity.setFallDistance(0.0f);
        }
        if (addMode) {
            Vector combined = entity.getVelocity().add(impulse);
            if (combined.lengthSquared() > maxSpeed * maxSpeed) {
                combined.normalize().multiply(maxSpeed);
            }
            entity.setVelocity(combined);
        } else {
            entity.setVelocity(impulse);
        }
        return SkillResult.SUCCESS;
    }

    /**
     * Computes a directional velocity vector in Minecraft yaw/pitch coordinates.
     * Exposed as a pure static helper for deterministic unit testing.
     */
    public static Vector computeVelocity(
            double yawDeg,
            double pitchDeg,
            double forward,
            double up,
            double side,
            double maxSpeed,
            boolean lookFacing
    ) {
        double yawRad = Math.toRadians(yawDeg);
        double fx, fy, fz;
        if (lookFacing) {
            double pitchRad = Math.toRadians(pitchDeg);
            double cosP = Math.cos(pitchRad);
            fx = -Math.sin(yawRad) * cosP;
            fy = -Math.sin(pitchRad);
            fz = Math.cos(yawRad) * cosP;
        } else {
            fx = -Math.sin(yawRad);
            fy = 0.0;
            fz = Math.cos(yawRad);
        }
        // Right-hand lateral vector perpendicular to horizontal forward
        double rx = -Math.cos(yawRad);
        double rz = -Math.sin(yawRad);

        Vector vel = new Vector(
                fx * forward + rx * side,
                fy * forward + up,
                fz * forward + rz * side
        );
        double clamp = Math.max(0.0, maxSpeed);
        if (clamp > 0.0 && vel.lengthSquared() > clamp * clamp) {
            vel.normalize().multiply(clamp);
        }
        return vel;
    }
}
