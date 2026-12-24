package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.integration.MythicTargeterOriginProvider;
import dev.mythicexpansion.modules.math.VectorMathEngine;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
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
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.SkillMechanic;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Universal dynamic mechanic wrapper ({@code mxExec}, aliases: {@code mxRun}, {@code mxDynamic})
 * that resolves math expressions ({@code $[...]}), vector/angle/boolean tokens ({@code <mx.vec.*>},
 * {@code <mx.angle.*>}, {@code <mx.bool.*>}), optional {@code origin=@targeter}, and inline
 * {@code conditions} BEFORE dispatching the concrete mechanic line through the public
 * {@code MythicBukkit.inst().getSkillManager().getMechanic(resolvedLine)} API.
 */
public final class MxExecMechanic implements ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {

    private static final Pattern VEC_ROTATE_PATTERN = Pattern.compile("<mx\\.vec\\.rotate\\.([^<>]+)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern BOOL_EXPR_PATTERN = Pattern.compile("<mx\\.bool\\.([^<>]+)>", Pattern.CASE_INSENSITIVE);

    private final VariableResolver variableResolver;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final String rawLine;
    private final String originRaw;
    private final String conditionsRaw;

    public MxExecMechanic(
            VariableResolver variableResolver,
            TargeterConditionEvaluator conditionEvaluator,
            MythicLineConfig mlc
    ) {
        this.variableResolver = variableResolver;
        this.conditionEvaluator = conditionEvaluator;
        this.rawLine = mlc.getString(new String[]{"line", "skillLine", "mechanic", "m"}, "");
        this.originRaw = mlc.getString(new String[]{"origin", "origintype"}, "");
        this.conditionsRaw = mlc.getString(new String[]{"conditions", "cond", "c"}, "");
    }

    /**
     * Pure testable resolver substituting inline {@code <mx.vec.*>}, {@code <mx.angle.*>},
     * {@code <mx.bool.*>}, placeholders, and {@code $[...]} math expressions.
     */
    public static String resolveLine(
            String template,
            VariableResolver resolver,
            VariableContext ctx,
            double yawDeg,
            double pitchDeg
    ) {
        if (template == null || template.isBlank()) {
            return "";
        }
        String out = template;
        // Directional vector tokens
        out = out.replace("<mx.vec.forward>", VectorMathEngine.forward(yawDeg, pitchDeg).format());
        out = out.replace("<mx.vec.right>", VectorMathEngine.right(yawDeg).format());
        out = out.replace("<mx.vec.up>", VectorMathEngine.up(yawDeg, pitchDeg).format());
        out = out.replace("<mx.angle.yaw>", VectorMathEngine.formatDouble(VectorMathEngine.normalizeAngle(yawDeg)));
        out = out.replace("<mx.angle.pitch>", VectorMathEngine.formatDouble(pitchDeg));

        // Parameterized vector rotation: <mx.vec.rotate.x,y,z,deg>
        Matcher rot = VEC_ROTATE_PATTERN.matcher(out);
        StringBuilder rotBuf = new StringBuilder();
        while (rot.find()) {
            String[] parts = rot.group(1).split(",");
            String replacement = "0,0,0";
            if (parts.length == 4) {
                try {
                    double x = resolver != null ? resolver.resolveDouble(parts[0].trim(), ctx, 0.0) : Double.parseDouble(parts[0].trim());
                    double y = resolver != null ? resolver.resolveDouble(parts[1].trim(), ctx, 0.0) : Double.parseDouble(parts[1].trim());
                    double z = resolver != null ? resolver.resolveDouble(parts[2].trim(), ctx, 0.0) : Double.parseDouble(parts[2].trim());
                    double deg = resolver != null ? resolver.resolveDouble(parts[3].trim(), ctx, 0.0) : Double.parseDouble(parts[3].trim());
                    replacement = VectorMathEngine.rotateY(x, y, z, deg).format();
                } catch (NumberFormatException ignored) {}
            }
            rot.appendReplacement(rotBuf, Matcher.quoteReplacement(replacement));
        }
        rot.appendTail(rotBuf);
        out = rotBuf.toString();

        // Boolean math token: <mx.bool.expr>
        Matcher bm = BOOL_EXPR_PATTERN.matcher(out);
        StringBuilder boolBuf = new StringBuilder();
        while (bm.find()) {
            double val = resolver != null ? resolver.resolveDouble(bm.group(1).trim(), ctx, 0.0) : 0.0;
            bm.appendReplacement(boolBuf, Math.abs(val) > 1e-9 ? "true" : "false");
        }
        bm.appendTail(boolBuf);
        out = boolBuf.toString();

        // Standard placeholders + $[...] inline math
        if (resolver != null) {
            out = resolver.resolveString(out, ctx);
        }
        return out;
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        return dispatch(data, null, null);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return dispatch(data, target, target != null ? target.getLocation() : null);
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        return dispatch(data, null, target);
    }

    private SkillResult dispatch(SkillMetadata data, AbstractEntity targetEntity, AbstractLocation targetLocation) {
        if (rawLine == null || rawLine.isBlank() || data == null) {
            return SkillResult.INVALID_CONFIG;
        }
        AbstractEntity caster = data.getCaster() != null ? data.getCaster().getEntity() : null;
        Location casterLoc = caster != null ? BukkitAdapter.adapt(caster.getLocation()) : null;
        double yaw = casterLoc != null ? casterLoc.getYaw() : 0.0;
        double pitch = casterLoc != null ? casterLoc.getPitch() : 0.0;

        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, targetEntity);
        if (!conditionsRaw.isBlank() && targetEntity != null && conditionEvaluator != null) {
            Entity bukkitTarget = targetEntity.getBukkitEntity();
            if (bukkitTarget != null) {
                var node = ConditionExpressionParser.parse(conditionsRaw);
                boolean ok = conditionEvaluator.testEntity(node, new TargeterConditionEvaluator.EntityEvalContext(
                        bukkitTarget,
                        casterLoc != null ? casterLoc : bukkitTarget.getLocation(),
                        ctx,
                        e -> MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e)
                ));
                if (!ok) {
                    return SkillResult.CONDITION_FAILED;
                }
            }
        }

        String resolved = resolveLine(rawLine, variableResolver, ctx, yaw, pitch);
        if (resolved.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }

        SkillMechanic mechanic = MythicBukkit.inst().getSkillManager().getMechanic(resolved);
        if (mechanic == null) {
            return SkillResult.INVALID_CONFIG;
        }

        SkillMetadata clone = data.deepClone();
        if (targetEntity != null) {
            HashSet<AbstractEntity> ents = new HashSet<>();
            ents.add(targetEntity);
            clone.setEntityTargets(ents);
        }
        if (targetLocation != null) {
            HashSet<AbstractLocation> locs = new HashSet<>();
            locs.add(targetLocation);
            clone.setLocationTargets(locs);
        }
        if (!originRaw.isBlank()) {
            String resolvedOrigin = variableResolver != null ? variableResolver.resolveString(originRaw, ctx).trim() : originRaw.trim();
            OriginSpec.OriginType type = OriginSpec.parseType(resolvedOrigin);
            String targeterExpr = OriginSpec.isTargeterExpression(resolvedOrigin) ? resolvedOrigin : null;
            OriginSpec spec = new OriginSpec(
                    type, null, 0, 0, 0, 0, 0, 0, null, null,
                    targeterExpr, OriginSpec.SelectionMode.FIRST, OriginSpec.EmptyPolicy.FALLBACK_CURRENT, false
            );
            Location curOrigin = clone.getOrigin() != null ? MythicMobsContextBuilder.adaptLocation(clone.getOrigin()) : casterLoc;
            OriginResolver.TargeterOriginProvider provider = targeterExpr != null
                    ? new MythicTargeterOriginProvider(clone) : null;
            List<Location> origins = OriginResolver.resolveAll(
                    spec, curOrigin,
                    caster != null ? caster.getBukkitEntity() : null,
                    targetEntity != null ? targetEntity.getBukkitEntity() : null,
                    provider
            );
            if (!origins.isEmpty()) {
                clone.setOrigin(BukkitAdapter.adapt(origins.get(0)));
            }
        }

        boolean ok = mechanic.execute(clone);
        return ok ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
    }
}
