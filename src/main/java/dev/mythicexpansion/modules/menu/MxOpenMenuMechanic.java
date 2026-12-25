package dev.mythicexpansion.modules.menu;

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
 * MythicMobs mechanic ({@code mxOpenMenu}, aliases: {@code mxCustomMenu}, {@code mxMenu})
 * opening a YAML-defined custom menu for a player.
 */
public final class MxOpenMenuMechanic implements ITargetedEntitySkill, INoTargetSkill {

    private final CustomMenuEngine menuEngine;
    private final VariableResolver variableResolver;
    private final String menuExpr;

    public MxOpenMenuMechanic(CustomMenuEngine menuEngine, VariableResolver variableResolver, MythicLineConfig mlc) {
        this.menuEngine = menuEngine;
        this.variableResolver = variableResolver;
        this.menuExpr = mlc.getString(new String[]{"menu", "m", "id"}, "");
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return openFor(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return openFor(data, target);
    }

    private SkillResult openFor(SkillMetadata data, AbstractEntity entity) {
        if (menuEngine == null || menuExpr.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        if (entity == null || !(entity.getBukkitEntity() instanceof Player player)) {
            return SkillResult.INVALID_TARGET;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, entity);
        String resolvedId = variableResolver != null ? variableResolver.resolveString(menuExpr, ctx) : menuExpr;
        return menuEngine.openMenu(player, resolvedId, data)
                ? SkillResult.SUCCESS
                : SkillResult.INVALID_CONFIG;
    }
}
