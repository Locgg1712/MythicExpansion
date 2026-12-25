package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.duration", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxDurationPlaceholder extends AbstractMxPlaceholder {

    public MxDurationPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.duration");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (arg == null || arg.isBlank() || svc == null || svc.variableResolver() == null) return "0.0s";
        long ticks = Math.max(0L, Math.round(svc.variableResolver().resolveDouble(arg.trim(), buildVariableContext(context), 0.0)));
        return MxPlaceholderRegistrar.formatDurationTicks(ticks);
    }
}
