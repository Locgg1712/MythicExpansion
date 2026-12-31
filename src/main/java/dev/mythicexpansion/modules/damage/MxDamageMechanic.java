package dev.mythicexpansion.modules.damage;

import dev.mythicexpansion.core.integration.SyncMechanic;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Custom elemental damage mechanic ({@code mxDamage}) supporting math expressions,
 * custom elements, multipliers, critical hits, armor bypass, immunity/knockback controls,
 * MythicMobs 5.13.1+ {@code bonusDamage}, {@code bonusDamageModifiers}, and {@code tags}.
 */
public final class MxDamageMechanic implements SyncMechanic, ITargetedEntitySkill {

    @Override
    public ThreadSafetyLevel getThreadSafetyLevel() {
        return ThreadSafetyLevel.SYNC_ONLY;
    }

    private final DamageEngine damageEngine;
    private final VariableResolver variableResolver;
    private final dev.mythicexpansion.modules.skill.MetaSkillParameterService skillService;
    private final String amountExpr;
    private final String elementExpr;
    private final String multiplierExpr;
    private final String critChanceExpr;
    private final String critMultiplierExpr;
    private final boolean ignoreArmor;
    private final boolean preventImmunity;
    private final boolean preventKnockback;
    private final String sourceTag;
    private final String bonusDamageRaw;
    private final String bonusDamageModifiersRaw;
    private final String tagsRaw;

    public MxDamageMechanic(DamageEngine damageEngine, VariableResolver variableResolver, MythicLineConfig config) {
        this(damageEngine, variableResolver, null, config);
    }

    public MxDamageMechanic(
            DamageEngine damageEngine,
            VariableResolver variableResolver,
            dev.mythicexpansion.modules.skill.MetaSkillParameterService skillService,
            MythicLineConfig config
    ) {
        this.damageEngine = damageEngine;
        this.variableResolver = variableResolver;
        this.skillService = skillService;
        this.amountExpr = config.getString(new String[]{"amount", "a", "damage", "d"}, "1");
        this.elementExpr = config.getString(new String[]{"element", "type", "e"}, "PHYSICAL");
        this.multiplierExpr = config.getString(new String[]{"multiplier", "mult", "m"}, "1");
        this.critChanceExpr = config.getString(new String[]{"critChance", "cc"}, "0");
        this.critMultiplierExpr = config.getString(new String[]{"critMultiplier", "cm"}, String.valueOf(damageEngine.getDefaultCritMultiplier()));
        this.ignoreArmor = config.getBoolean(new String[]{"ignoreArmor", "ia"}, false);
        this.preventImmunity = config.getBoolean(new String[]{"preventImmunity", "pi"}, false);
        this.preventKnockback = config.getBoolean(new String[]{"preventKnockback", "pk"}, false);
        this.sourceTag = config.getString(new String[]{"tag", "source"}, "mxDamage");
        this.bonusDamageRaw = config.getString(new String[]{"bonusDamage", "bd"}, "");
        this.bonusDamageModifiersRaw = config.getString(new String[]{"bonusDamageModifiers", "bonusDamageMods", "bdm"}, "");
        this.tagsRaw = config.getString(new String[]{"tags", "rawTags", "rtag"}, "");
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        if (target == null || !target.isLiving()) {
            return SkillResult.INVALID_TARGET;
        }
        Entity victimEntity = target.getBukkitEntity();
        if (!(victimEntity instanceof LivingEntity victim) || !victim.isValid() || victim.isDead()) {
            return SkillResult.INVALID_TARGET;
        }

        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
        double amount = variableResolver.resolveDouble(amountExpr, ctx, 0.0);
        double multiplier = variableResolver.resolveDouble(multiplierExpr, ctx, 1.0);
        double critChance = variableResolver.resolveDouble(critChanceExpr, ctx, 0.0);
        double critMultiplier = variableResolver.resolveDouble(critMultiplierExpr, ctx, damageEngine.getDefaultCritMultiplier());
        String elementRaw = variableResolver.resolveString(elementExpr, ctx);
        DamageElement element = DamageElement.of(elementRaw);

        Map<DamageElement, Double> bonusDamage = parseElementValueMap(bonusDamageRaw, variableResolver, ctx);
        Map<DamageElement, Double> bonusMods = parseElementValueMap(bonusDamageModifiersRaw, variableResolver, ctx);
        Set<String> tags = parseTags(tagsRaw, variableResolver, ctx);

        Entity attacker = data != null && data.getCaster() != null && data.getCaster().getEntity() != null
                ? data.getCaster().getEntity().getBukkitEntity()
                : null;

        String victimMobType = MythicBukkit.inst().getMobManager().getActiveMob(victim.getUniqueId())
                .map(ActiveMob::getMobType)
                .orElse(null);

        DamageCalculationRequest req = new DamageCalculationRequest(
                amount,
                element,
                multiplier,
                critChance,
                critMultiplier,
                ignoreArmor,
                preventImmunity,
                preventKnockback,
                attacker != null ? attacker.getUniqueId() : null,
                victim.getUniqueId(),
                sourceTag,
                bonusDamage,
                bonusMods,
                tags
        );

        damageEngine.applyDamage(attacker, victim, req, victimMobType, skills -> {
            if (skillService == null || data == null) return;
            for (String skill : skills) {
                skillService.invokeSkill(
                        skill, data, target, target.getLocation(),
                        Map.of("damage_element", element.id(), "damage_amount", String.valueOf(amount)),
                        true, null
                );
            }
        });
        return SkillResult.SUCCESS;
    }

    public static Map<DamageElement, Double> parseElementValueMap(String raw, VariableResolver resolver, VariableContext ctx) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        Map<DamageElement, Double> map = new LinkedHashMap<>();
        for (String entry : raw.split(",")) {
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) continue;
            int sep = trimmed.indexOf(':');
            if (sep <= 0 || sep >= trimmed.length() - 1) continue;
            String elemName = trimmed.substring(0, sep).trim();
            String valueExpr = trimmed.substring(sep + 1).trim();
            double value = resolver != null ? resolver.resolveDouble(valueExpr, ctx, 0.0) : parseDoubleSafe(valueExpr);
            if (Double.isFinite(value)) {
                map.put(DamageElement.of(elemName), value);
            }
        }
        return map;
    }

    public static Set<String> parseTags(String raw, VariableResolver resolver, VariableContext ctx) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        String resolved = resolver != null ? resolver.resolveString(raw, ctx) : raw;
        Set<String> out = new LinkedHashSet<>();
        for (String part : resolved.split(",")) {
            String t = part.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    private static double parseDoubleSafe(String raw) {
        try { return Double.parseDouble(raw); } catch (NumberFormatException e) { return 0.0; }
    }

    /**
     * Condition ({@code mxDamageHasTag}, alias: {@code mxHasDamageTag}) checking whether an entity's
     * most recent MythicExpansion hit carried the requested tag.
     */
    public static final class MxDamageHasTagCondition implements IEntityCondition {
        private final DamageEngine damageEngine;
        private final String tag;

        public MxDamageHasTagCondition(DamageEngine damageEngine, MythicLineConfig mlc) {
            this.damageEngine = damageEngine;
            this.tag = mlc.getString(new String[]{"tag", "t", "name"}, "").trim().toLowerCase(Locale.ROOT);
        }

        @Override
        public boolean check(AbstractEntity entity) {
            if (damageEngine == null || entity == null || tag.isEmpty()) {
                return false;
            }
            return damageEngine.lastDamageHasTag(entity.getUniqueId(), tag);
        }
    }
}
