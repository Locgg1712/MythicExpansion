package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.iter.count", version = "5.14", usedPlaceholderArguments = 0)
public final class MxIterCountPlaceholder extends AbstractMxPlaceholder {

    public MxIterCountPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.iter.count");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return buildVariableContext(context).getParameterScope().getOrDefault("iter_count", "0");
    }
}
