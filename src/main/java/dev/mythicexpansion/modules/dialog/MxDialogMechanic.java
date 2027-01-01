package dev.mythicexpansion.modules.dialog;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.bukkit.entity.Player;

/**
 * MythicMobs mechanic ({@code mxDialog}, alias: {@code mxShowDialog}) displaying a native Paper 26.3 dialog.
 */
public final class MxDialogMechanic implements ITargetedEntitySkill, INoTargetSkill {

    private final DialogEngine dialogEngine;
    private final VariableResolver variableResolver;
    private final String dialogExpr;

    public MxDialogMechanic(DialogEngine dialogEngine, VariableResolver variableResolver, MythicLineConfig mlc) {
        this.dialogEngine = dialogEngine;
        this.variableResolver = variableResolver;
        this.dialogExpr = mlc.getString(new String[]{"dialog", "d", "id"}, "");
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return showFor(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return showFor(data, target);
    }

    private SkillResult showFor(SkillMetadata data, AbstractEntity entity) {
        if (dialogEngine == null || dialogExpr.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        if (entity == null || !(entity.getBukkitEntity() instanceof Player player)) {
            return SkillResult.INVALID_TARGET;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, entity);
        String resolvedId = variableResolver != null ? variableResolver.resolveString(dialogExpr, ctx) : dialogExpr;
        return dialogEngine.showDialog(player, resolvedId, data)
                ? SkillResult.SUCCESS
                : SkillResult.INVALID_CONFIG;
    }
}
