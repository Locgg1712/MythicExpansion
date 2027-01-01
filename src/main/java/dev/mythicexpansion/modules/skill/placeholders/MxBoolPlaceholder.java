package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.bool", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxBoolPlaceholder extends AbstractMxPlaceholder {

    public MxBoolPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.bool");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (arg == null || arg.isBlank() || svc == null || svc.variableResolver() == null) return "false";
        double val = svc.variableResolver().resolveDouble(arg.trim(), buildVariableContext(context), 0.0);
        return Math.abs(val) > 1e-9 ? "true" : "false";
    }
}
