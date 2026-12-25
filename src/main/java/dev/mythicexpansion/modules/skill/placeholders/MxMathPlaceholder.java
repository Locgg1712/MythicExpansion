package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.math", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxMathPlaceholder extends AbstractMxPlaceholder {

    public MxMathPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.math");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (arg == null || arg.isBlank() || svc == null || svc.variableResolver() == null) return "0";
        double value = svc.variableResolver().resolveDouble(arg, buildVariableContext(context), 0.0);
        return formatNumber(value);
    }
}
