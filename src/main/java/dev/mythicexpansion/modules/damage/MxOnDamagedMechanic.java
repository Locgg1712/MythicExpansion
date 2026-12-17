package dev.mythicexpansion.modules.damage;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Dynamic damage modifier aura mechanic ({@code mxOnDamaged} / {@code mxDamageModifier} / {@code mxElementShield})
 * reproducing MythicMobs Premium's {@code onDamaged} custom damage modifiers for timed or charge-limited combat buffs.
 *
 * <p>Example YAML:
 * <pre>{@code
 * - mxOnDamaged{auraName=frost_shield;modifiers="FIRE 0.5, ICE 0.25, LIGHTNING 1.5";absorption="PHYSICAL 10";duration=100;charges=5;onHitSkill=ReflectPulse} @self
 * - mxOnDamaged{action=clear;auraName=frost_shield} @self
 * }</pre>
 */
public final class MxOnDamagedMechanic implements ITargetedEntitySkill, INoTargetSkill {

    private final DamageEngine damageEngine;
    private final VariableResolver variableResolver;
    private final String action;
    private final String auraName;
    private final String modifiersSpec;
    private final String immunitiesSpec;
    private final String absorptionSpec;
    private final String durationTicksExpr;
    private final String chargesExpr;
    private final boolean cancelDamage;
    private final String onHitSkill;

    public MxOnDamagedMechanic(
            DamageEngine damageEngine,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this.damageEngine = damageEngine;
        this.variableResolver = variableResolver;
        this.action = config.getString(new String[]{"action", "mode", "a"}, "apply").trim().toLowerCase(Locale.ROOT);
        this.auraName = config.getString(new String[]{"auraName", "aura", "name", "id"}, "default");
        this.modifiersSpec = config.getString(new String[]{"damageModifiers", "modifiers", "dm", "m"}, "");
        this.immunitiesSpec = config.getString(new String[]{"immunities", "immune", "imm"}, "");
        this.absorptionSpec = config.getString(new String[]{"absorption", "absorb", "abs"}, "");
        this.durationTicksExpr = config.getString(new String[]{"duration", "d", "ticks"}, "100");
        this.chargesExpr = config.getString(new String[]{"charges", "maxHits", "hits", "c"}, "0");
        this.cancelDamage = config.getBoolean(new String[]{"cancelDamage", "cancel", "cd"}, false);
        this.onHitSkill = config.getString(new String[]{"onHitSkill", "onDamagedSkill", "onHit", "oh"}, "");
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return applyTo(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return applyTo(data, target);
    }

    private SkillResult applyTo(SkillMetadata data, AbstractEntity target) {
        if (target == null) {
            return SkillResult.INVALID_TARGET;
        }
        UUID entityId = target.getUniqueId();
        if (action.equals("clear") || action.equals("remove")) {
            if (auraName == null || auraName.isBlank() || auraName.equalsIgnoreCase("all")) {
                damageEngine.clearAuras(entityId);
            } else {
                damageEngine.removeAura(entityId, auraName);
            }
            return SkillResult.SUCCESS;
        }

        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
        Map<String, Double> resistances = parseElementDoubleMap(
                variableResolver.resolveString(modifiersSpec, ctx)
        );
        Set<String> immunities = parseImmunitySet(
                variableResolver.resolveString(immunitiesSpec, ctx)
        );
        Map<String, Double> absorption = parseElementDoubleMap(
                variableResolver.resolveString(absorptionSpec, ctx)
        );

        int durationTicks = Math.max(0, variableResolver.resolveInt(durationTicksExpr, ctx, 100));
        int maxCharges = Math.max(0, variableResolver.resolveInt(chargesExpr, ctx, 0));
        long expiresAt = durationTicks > 0
                ? damageEngine.currentTimeMillis() + (durationTicks * 50L)
                : 0L;

        DamageModifierProfile profile = new DamageModifierProfile(resistances, immunities, absorption);
        DamageEngine.TimedDamageAura aura = new DamageEngine.TimedDamageAura(
                auraName, profile, expiresAt, maxCharges, cancelDamage, onHitSkill
        );
        damageEngine.applyTimedAura(entityId, aura);
        return SkillResult.SUCCESS;
    }

    /**
     * Parses element-to-number maps supporting MythicMobs space syntax ({@code "FIRE 0.5, ICE 1.5"}),
     * bracketed lists ({@code "[FIRE 0.5, ICE 1.5]"}), as well as colon/equals syntax ({@code "FIRE:0.5, ICE=1.5"}).
     */
    public static Map<String, Double> parseElementDoubleMap(String raw) {
        Map<String, Double> result = new LinkedHashMap<>();
        String unwrapped = unwrapQuotesAndBrackets(raw);
        if (unwrapped.isEmpty()) {
            return result;
        }
        for (String entry : unwrapped.split("[,;]")) {
            String trimmed = unwrapQuotesAndBrackets(entry);
            if (trimmed.isEmpty()) continue;
            String[] parts = trimmed.split("[\\s:=]+", 2);
            if (parts.length < 2) continue;
            String elem = unwrapQuotesAndBrackets(parts[0]).toUpperCase(Locale.ROOT);
            if (elem.isEmpty()) continue;
            try {
                double val = Double.parseDouble(unwrapQuotesAndBrackets(parts[1]));
                if (Double.isFinite(val)) {
                    result.put(elem, Math.max(0.0, val));
                }
            } catch (NumberFormatException ignored) {
                // Skip invalid numeric token safely
            }
        }
        return result;
    }

    public static Set<String> parseImmunitySet(String raw) {
        Set<String> set = new LinkedHashSet<>();
        String unwrapped = unwrapQuotesAndBrackets(raw);
        if (unwrapped.isEmpty()) {
            return set;
        }
        for (String token : unwrapped.split("[,;\\s]+")) {
            String cleaned = unwrapQuotesAndBrackets(token).toUpperCase(Locale.ROOT);
            if (!cleaned.isEmpty()) {
                set.add(cleaned);
            }
        }
        return set;
    }

    private static String unwrapQuotesAndBrackets(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        boolean changed = true;
        while (changed && s.length() >= 2) {
            changed = false;
            if ((s.startsWith("\"") && s.endsWith("\""))
                    || (s.startsWith("'") && s.endsWith("'"))
                    || (s.startsWith("[") && s.endsWith("]"))) {
                s = s.substring(1, s.length() - 1).trim();
                changed = true;
            }
        }
        return s;
    }
}
