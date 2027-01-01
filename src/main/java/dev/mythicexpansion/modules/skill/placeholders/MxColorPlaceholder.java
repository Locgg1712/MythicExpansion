package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.color", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxColorPlaceholder extends AbstractMxPlaceholder {

    public MxColorPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.color");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (arg == null || arg.isBlank() || svc == null || svc.variableResolver() == null) return "#FFFFFF";
        String resolved = svc.variableResolver().resolveString(arg.trim(), buildVariableContext(context));
        return MxPlaceholderRegistrar.normalizeColor(resolved);
    }
}
