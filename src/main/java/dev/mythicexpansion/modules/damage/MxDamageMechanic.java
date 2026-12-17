package dev.mythicexpansion.modules.damage;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

/**
 * Custom elemental damage mechanic ({@code mxDamage}) supporting math expressions,
 * custom elements, multipliers, critical hits, armor bypass, and immunity/knockback controls.
 */
public final class MxDamageMechanic implements ITargetedEntitySkill {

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
                sourceTag
        );

        damageEngine.applyDamage(attacker, victim, req, victimMobType, skills -> {
            if (skillService == null || data == null) return;
            for (String skill : skills) {
                skillService.invokeSkill(
                        skill, data, target, target.getLocation(),
                        java.util.Map.of("damage_element", element.id(), "damage_amount", String.valueOf(amount)),
                        true, null
                );
            }
        });
        return SkillResult.SUCCESS;
    }
}
