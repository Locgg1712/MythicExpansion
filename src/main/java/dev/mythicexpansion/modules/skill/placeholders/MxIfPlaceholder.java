package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.if", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxIfPlaceholder extends AbstractMxPlaceholder {

    public MxIfPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.if");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (arg == null || arg.isBlank() || svc == null || svc.variableResolver() == null) return "";
        return MxPlaceholderRegistrar.evaluateTernary(arg, svc.variableResolver(), buildVariableContext(context));
    }
}
