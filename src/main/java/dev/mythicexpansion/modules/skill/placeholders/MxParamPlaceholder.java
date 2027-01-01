package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.param", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxParamPlaceholder extends AbstractMxPlaceholder {

    public MxParamPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.param");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        if (arg == null || arg.isBlank()) return "";
        return buildVariableContext(context).getParameterScope().getOrDefault(arg, "");
    }
}
