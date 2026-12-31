package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.context.OriginSpec;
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

    public MxSkillMechanic(
            MetaSkillParameterService parameterService,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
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
        String cleaned = spec.trim();
        while (cleaned.length() >= 2
                && ((cleaned.startsWith("\"") && cleaned.endsWith("\""))
                || (cleaned.startsWith("'") && cleaned.endsWith("'")))) {
            cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
        }
        cleaned = cleaned
                .replaceAll("(?i)<&eq>", "=")
                .replaceAll("(?i)<&cm>", ",")
                .replaceAll("(?i)<&sc>", ";")
                .replaceAll("(?i)<&da>", "-")
                .replaceAll("(?i)<&sp>", " ")
                .replaceAll("(?i)<&co>", ":")
                .replaceAll("(?i)<&dq>", "\"")
                .replaceAll("(?i)<&sq>", "'");
        while (cleaned.length() >= 2
                && ((cleaned.startsWith("\"") && cleaned.endsWith("\""))
                || (cleaned.startsWith("'") && cleaned.endsWith("'")))) {
            cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
        }
        if (cleaned.isEmpty()) {
            return map;
        }
        int depth = 0;
        int start = 0;
        for (int i = 0; i <= cleaned.length(); i++) {
            char c = i < cleaned.length() ? cleaned.charAt(i) : ',';
            if (c == '(' || c == '[' || c == '<' || c == '{') depth++;
            else if (c == ')' || c == ']' || c == '>' || c == '}') depth = Math.max(0, depth - 1);
            else if (c == ',' && depth == 0) {
                String segment = cleaned.substring(start, i).trim();
                int eq = segment.indexOf('=');
                if (eq > 0) {
                    String k = segment.substring(0, eq).trim();
                    String v = segment.substring(eq + 1).trim();
                    while (v.length() >= 2
                            && ((v.startsWith("\"") && v.endsWith("\""))
                            || (v.startsWith("'") && v.endsWith("'")))) {
                        v = v.substring(1, v.length() - 1).trim();
                    }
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
