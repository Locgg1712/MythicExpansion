package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.Locale;
import java.util.UUID;

/**
 * Evaluates a mathematical expression and stores the typed result (int, float, or double)
 * into the configured variable scope ({@code caster}, {@code target}, or {@code global}).
 */
public final class MxMathMechanic implements ITargetedEntitySkill, INoTargetSkill {

    private final VariableResolver variableResolver;
    private final VariableStore variableStore;
    private final String variableName;
    private final String scope;
    private final String expression;
    private final String type;
    private final double fallback;

    public MxMathMechanic(VariableResolver variableResolver, VariableStore variableStore, MythicLineConfig config) {
        this.variableResolver = variableResolver;
        this.variableStore = variableStore;
        this.variableName = config.getString(new String[]{"var", "variable", "name"}, "");
        this.scope = config.getString(new String[]{"scope", "s"}, "caster").toLowerCase(Locale.ROOT);
        this.expression = config.getString(new String[]{"expr", "expression", "value", "v"}, "0");
        this.type = config.getString(new String[]{"type", "t"}, "double").toLowerCase(Locale.ROOT);
        this.fallback = config.getDouble(new String[]{"default", "fallback"}, 0.0);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        return evaluateAndStore(data, null);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return evaluateAndStore(data, target);
    }

    private SkillResult evaluateAndStore(SkillMetadata data, AbstractEntity target) {
        if (variableName == null || variableName.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
        double value = variableResolver.resolveDouble(expression, ctx, fallback);
        Object typed = switch (type) {
            case "int", "integer" -> (int) Math.round(value);
            case "float" -> (float) value;
            default -> value;
        };

        switch (scope) {
            case "global" -> variableStore.setGlobal(variableName, typed);
            case "target" -> {
                if (target == null) return SkillResult.INVALID_TARGET;
                variableStore.setEntity(target.getUniqueId(), variableName, typed);
            }
            default -> {
                UUID casterId = data.getCaster() != null && data.getCaster().getEntity() != null
                        ? data.getCaster().getEntity().getUniqueId()
                        : null;
                if (casterId == null) return SkillResult.INVALID_TARGET;
                variableStore.setEntity(casterId, variableName, typed);
            }
        }
        return SkillResult.SUCCESS;
    }

    /**
     * Companion mechanic ({@code mxOrigin}) that updates the skill execution origin on {@link SkillMetadata}.
     */
    public static final class MxOriginMechanic implements ITargetedEntitySkill, INoTargetSkill {

        private final VariableResolver variableResolver;
        private final dev.mythicexpansion.modules.pin.PinEngine pinEngine;
        private final String originTypeRaw;
        private final String originModeRaw;
        private final String emptyOriginPolicyRaw;
        private final boolean requireSameWorld;
        private final String worldName;
        private final String xExpr;
        private final String yExpr;
        private final String zExpr;
        private final String forwardExpr;
        private final String sideExpr;
        private final String upExpr;

        public MxOriginMechanic(VariableResolver variableResolver, MythicLineConfig config) {
            this(variableResolver, null, config);
        }

        public MxOriginMechanic(
                VariableResolver variableResolver,
                dev.mythicexpansion.modules.pin.PinEngine pinEngine,
                MythicLineConfig config
        ) {
            this.variableResolver = variableResolver;
            this.pinEngine = pinEngine;
            this.originTypeRaw = config.getString(new String[]{"type", "origin", "mode"}, "CASTER");
            this.originModeRaw = config.getString(new String[]{"originMode", "select", "om"}, "FIRST");
            this.emptyOriginPolicyRaw = config.getString(new String[]{"onEmptyOrigin", "emptyOrigin"}, "FALLBACK_CURRENT");
            this.requireSameWorld = config.getBoolean(new String[]{"sameWorld", "requireSameWorld"}, false);
            this.worldName = config.getString(new String[]{"world", "w"}, "");
            this.xExpr = config.getString(new String[]{"x", "ox"}, "0");
            this.yExpr = config.getString(new String[]{"y", "oy"}, "0");
            this.zExpr = config.getString(new String[]{"z", "oz"}, "0");
            this.forwardExpr = config.getString(new String[]{"forward", "f"}, "0");
            this.sideExpr = config.getString(new String[]{"side", "s"}, "0");
            this.upExpr = config.getString(new String[]{"up", "u"}, "0");
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return applyOrigin(data, null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return applyOrigin(data, target);
        }

        private SkillResult applyOrigin(SkillMetadata data, AbstractEntity target) {
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            String resolvedRaw = variableResolver.resolveString(originTypeRaw, ctx).trim();
            OriginSpec spec;
            try {
                spec = OriginSpec.parse(
                        resolvedRaw,
                        worldName,
                        variableResolver.resolveDouble(xExpr, ctx, 0.0),
                        variableResolver.resolveDouble(yExpr, ctx, 0.0),
                        variableResolver.resolveDouble(zExpr, ctx, 0.0),
                        variableResolver.resolveDouble(forwardExpr, ctx, 0.0),
                        variableResolver.resolveDouble(sideExpr, ctx, 0.0),
                        variableResolver.resolveDouble(upExpr, ctx, 0.0),
                        originModeRaw,
                        emptyOriginPolicyRaw,
                        requireSameWorld
                );
            } catch (IllegalArgumentException ex) {
                return SkillResult.INVALID_CONFIG;
            }
            Location current = data.getOrigin() != null ? MythicMobsContextBuilder.adaptLocation(data.getOrigin()) : null;
            Entity caster = data.getCaster() != null && data.getCaster().getEntity() != null
                    ? data.getCaster().getEntity().getBukkitEntity()
                    : null;
            UUID casterUuid = data.getCaster() != null && data.getCaster().getEntity() != null
                    ? data.getCaster().getEntity().getUniqueId()
                    : (caster != null ? caster.getUniqueId() : null);
            Entity targetBukkit = target != null ? target.getBukkitEntity() : null;
            org.bukkit.World refWorld = caster != null && caster.getWorld() != null
                    ? caster.getWorld()
                    : (current != null ? current.getWorld() : null);
            Location resolved = OriginResolver.resolve(
                    spec, current, caster, targetBukkit,
                    new dev.mythicexpansion.core.integration.MythicTargeterOriginProvider(data),
                    OriginResolver.fromPinEngine(pinEngine, refWorld, casterUuid)
            );
            if (resolved == null) {
                return SkillResult.INVALID_TARGET;
            }
            data.setOrigin(BukkitAdapter.adapt(resolved));
            data.setMetadata(MythicMobsContextBuilder.CUSTOM_ORIGIN_SET_KEY, Boolean.TRUE);
            return SkillResult.SUCCESS;
        }
    }
}
