package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.skill.power", version = "5.14", usedPlaceholderArguments = 0)
public final class MxSkillPowerPlaceholder extends AbstractMxPlaceholder {

    public MxSkillPowerPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.skill.power");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        SkillMetadata sm = resolveSkillMetadata(context);
        return sm != null ? formatNumber(sm.getPower()) : "1";
    }
}
