package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.var", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxVarPlaceholder extends AbstractMxPlaceholder {

    public MxVarPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.var");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        String arg = extractArgument();
        MxPlaceholderServices svc = services();
        if (arg.isBlank() || svc == null || svc.variableResolver() == null) return "";
        return svc.variableResolver().resolveRawKey(arg, buildVariableContext(context)).orElse("");
    }
}
