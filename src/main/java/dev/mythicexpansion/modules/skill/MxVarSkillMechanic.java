package dev.mythicexpansion.modules.skill;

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

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Equivalent of MythicMobs Premium {@code MetaVariableSkillMechanic} ({@code mxVarSkill}, alias: {@code mxMetaVarSkill}):
 * evaluates an expression/value, stores the result in the requested variable scope, and optionally invokes a skill.
 */
public final class MxVarSkillMechanic implements ITargetedEntitySkill, INoTargetSkill {

    private final VariableResolver variableResolver;
    private final VariableStore variableStore;
    private final MetaSkillParameterService skillService;
    private final String varName;
    private final String valueExpr;
    private final String scope;
    private final String skillName;

    public MxVarSkillMechanic(
            VariableResolver variableResolver,
            VariableStore variableStore,
            MetaSkillParameterService skillService,
            MythicLineConfig mlc
    ) {
        this.variableResolver = variableResolver;
        this.variableStore = variableStore;
        this.skillService = skillService;
        this.varName = mlc.getString(new String[]{"var", "variable", "name", "v"}, "").trim();
        this.valueExpr = mlc.getString(new String[]{"value", "expr", "expression", "val"}, "");
        this.scope = mlc.getString(new String[]{"scope", "s"}, "CASTER").trim().toUpperCase(Locale.ROOT);
        this.skillName = mlc.getString(new String[]{"skill", "onSet", "run"}, "").trim();
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return execute(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return execute(data, target);
    }

    private SkillResult execute(SkillMetadata data, AbstractEntity target) {
        if (varName.isEmpty() || variableResolver == null || variableStore == null) {
            return SkillResult.INVALID_CONFIG;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
        String resolved = variableResolver.resolveString(valueExpr, ctx);
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;

        switch (scope) {
            case "GLOBAL" -> variableStore.setGlobal(varName, resolved);
            case "TARGET" -> {
                UUID tid = target != null ? target.getUniqueId() : (caster != null ? caster.getUniqueId() : null);
                if (tid != null) variableStore.setEntity(tid, varName, resolved);
            }
            case "SKILL" -> {
                if (caster != null) variableStore.setEntity(caster.getUniqueId(), "skill." + varName, resolved);
                else variableStore.setGlobal("skill." + varName, resolved);
            }
            default -> {
                UUID cid = caster != null ? caster.getUniqueId() : (target != null ? target.getUniqueId() : null);
                if (cid != null) variableStore.setEntity(cid, varName, resolved);
            }
        }

        if (!skillName.isEmpty() && skillService != null && data != null) {
            skillService.invokeSkill(
                    skillName,
                    data,
                    target != null ? target : caster,
                    target != null ? target.getLocation() : (caster != null ? caster.getLocation() : null),
                    Map.of(varName, resolved),
                    true,
                    null
            );
        }
        return SkillResult.SUCCESS;
    }
}
