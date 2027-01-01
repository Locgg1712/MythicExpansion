package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.round", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxRoundPlaceholder extends AbstractMxPlaceholder {

    public MxRoundPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.round");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (arg == null || arg.isBlank() || svc == null || svc.variableResolver() == null) return "0";
        VariableContext ctx = buildVariableContext(context);
        String[] parts = arg.split(",", 2);
        double val = svc.variableResolver().resolveDouble(parts[0].trim(), ctx, 0.0);
        int decimals = parts.length > 1 ? Math.max(0, Math.min(10, svc.variableResolver().resolveInt(parts[1].trim(), ctx, 0))) : 0;
        double scale = Math.pow(10.0, decimals);
        return formatNumber(Math.round(val * scale) / scale);
    }
}
