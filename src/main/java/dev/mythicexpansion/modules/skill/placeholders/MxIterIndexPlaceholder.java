package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.iter.index", version = "5.14", usedPlaceholderArguments = 0)
public final class MxIterIndexPlaceholder extends AbstractMxPlaceholder {

    public MxIterIndexPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.iter.index");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return buildVariableContext(context).getParameterScope().getOrDefault("iter_index", "0");
    }
}
