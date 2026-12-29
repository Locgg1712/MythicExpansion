package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.debug.SkillTraceEngine;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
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
import io.lumine.mythic.api.skills.ThreadSafetyLevel;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Custom MetaSkill mechanic ({@code mxSkill}) supporting dynamic expression parameters,
 * default parameter declarations, parent parameter inheritance, context isolation,
 * and custom origin resolution including {@code origin=@targeter}.
 */
public final class MxSkillMechanic implements ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {

    @Override
    public ThreadSafetyLevel getThreadSafetyLevel() {
        return ThreadSafetyLevel.SYNC_ONLY;
    }

    private final MetaSkillParameterService parameterService;
    private final VariableResolver variableResolver;
    private final String skillName;
    private final boolean inheritParams;
    private final String rawParamsSpec;
    private final String rawDefaultsSpec;
    private final String originTypeRaw;
    private final String originModeRaw;
    private final String emptyOriginPolicyRaw;
    private final boolean requireSameWorld;
    private final String originWorld;
    private final String oxExpr;
    private final String oyExpr;
    private final String ozExpr;
    private final String forwardExpr;
    private final String sideExpr;
    private final String upExpr;
    private final WeaponSkillEngine weapons;
    private final String ifFormCast;
    private final boolean horizontal;

    public MxSkillMechanic(
            MetaSkillParameterService parameterService,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this(parameterService, variableResolver, config, null);
    }

    public MxSkillMechanic(MetaSkillParameterService parameterService, VariableResolver variableResolver,
                           MythicLineConfig config, WeaponSkillEngine weapons) {
        this.weapons = weapons;
        this.horizontal = config.getBoolean(new String[]{"horizontal"}, false);
        this.ifFormCast = config.getString(new String[]{"ifFormCast"}, "");
        this.parameterService = parameterService;
        this.variableResolver = variableResolver;
        this.skillName = config.getString(new String[]{"skill", "s"}, "");
        this.inheritParams = config.getBoolean(new String[]{"inherit", "inheritParams"}, true);
        this.rawParamsSpec = config.getString(new String[]{"params", "parameters", "p"}, "");
        this.rawDefaultsSpec = config.getString(new String[]{"defaults", "defaultParams", "d"}, "");
        this.originTypeRaw = config.getString(new String[]{"origin", "origintype"}, "");
        this.originModeRaw = config.getString(new String[]{"originMode", "originSelect", "om"}, "FIRST");
        this.emptyOriginPolicyRaw = config.getString(new String[]{"onEmptyOrigin", "emptyOrigin"}, "FALLBACK_CURRENT");
        this.requireSameWorld = config.getBoolean(new String[]{"sameWorld", "requireSameWorld"}, false);
        this.originWorld = config.getString(new String[]{"originWorld", "world"}, "");
        this.oxExpr = config.getString(new String[]{"ox", "xOffset"}, "0");
        this.oyExpr = config.getString(new String[]{"oy", "yOffset"}, "0");
        this.ozExpr = config.getString(new String[]{"oz", "zOffset"}, "0");
        this.forwardExpr = config.getString(new String[]{"forward", "forwardOffset"}, "0");
        this.sideExpr = config.getString(new String[]{"side", "sideOffset"}, "0");
        this.upExpr = config.getString(new String[]{"up", "upOffset"}, "0");
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        return executeInternal(data, null, null);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return executeInternal(data, target, target != null ? target.getLocation() : null);
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        return executeInternal(data, null, target);
    }

    private SkillResult executeInternal(SkillMetadata data, AbstractEntity targetEntity, AbstractLocation targetLocation) {
        if (skillName == null || skillName.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        if (ifFormCast != null && !ifFormCast.isBlank()) {
            AbstractEntity owner = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            if (weapons == null || owner == null || data.getMetadata(String.class, SkillTraceEngine.CAST_ID_METADATA_KEY)
                    .filter(id -> weapons.ownsForm(owner.getUniqueId(), ifFormCast, id)).isEmpty()) {
                return SkillResult.CONDITION_FAILED;
            }
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, targetEntity);
        String resolvedSkill = variableResolver.resolveString(skillName, ctx);
        Map<String, String> params = parseInlineParams(rawParamsSpec);
        Map<String, String> defaults = parseInlineParams(rawDefaultsSpec);

        OriginSpec originSpec = null;
        if (originTypeRaw != null && !originTypeRaw.isBlank()) {
            String resolvedOriginRaw = variableResolver.resolveString(originTypeRaw, ctx).trim();
            try {
                originSpec = OriginSpec.parse(
                        resolvedOriginRaw,
                        originWorld,
                        variableResolver.resolveDouble(oxExpr, ctx, 0.0),
                        variableResolver.resolveDouble(oyExpr, ctx, 0.0),
                        variableResolver.resolveDouble(ozExpr, ctx, 0.0),
                        variableResolver.resolveDouble(forwardExpr, ctx, 0.0),
                        variableResolver.resolveDouble(sideExpr, ctx, 0.0),
                        variableResolver.resolveDouble(upExpr, ctx, 0.0),
                        originModeRaw,
                        emptyOriginPolicyRaw,
                        requireSameWorld
                );
                if (horizontal) {
                    originSpec = new OriginSpec(originSpec.type(), originSpec.worldName(), originSpec.x(), originSpec.y(),
                            originSpec.z(), originSpec.forward(), originSpec.side(), originSpec.up(), originSpec.yaw(), 0f,
                            originSpec.targeterExpression(), originSpec.selectionMode(), originSpec.emptyPolicy(),
                            originSpec.requireSameWorld());
                }
            } catch (IllegalArgumentException ex) {
                return SkillResult.INVALID_CONFIG;
            }
        }

        boolean ok = parameterService.invokeSkill(
                resolvedSkill, data, targetEntity, targetLocation, params, defaults, inheritParams, originSpec
        );
        return ok ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
    }

    /**
     * Parses comma-separated key=value parameter lists, e.g. {@code "dmg=<caster.level>*10,element=FIRE"}.
     */
    public static Map<String, String> parseInlineParams(String spec) {
        Map<String, String> map = new LinkedHashMap<>();
        if (spec == null || spec.isBlank()) {
            return map;
        }
        int depth = 0;
        int start = 0;
        for (int i = 0; i <= spec.length(); i++) {
            char c = i < spec.length() ? spec.charAt(i) : ',';
            if (c == '(' || c == '[' || c == '<' || c == '{') depth++;
            else if (c == ')' || c == ']' || c == '>' || c == '}') depth = Math.max(0, depth - 1);
            else if (c == ',' && depth == 0) {
                String segment = spec.substring(start, i).trim();
                int eq = segment.indexOf('=');
                if (eq > 0) {
                    String k = segment.substring(0, eq).trim();
                    String v = segment.substring(eq + 1).trim();
                    if (!k.isEmpty()) {
                        map.put(k, v);
                    }
                }
                start = i + 1;
            }
        }
        return map;
    }
}
