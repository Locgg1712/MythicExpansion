package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.aura.stacks", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxAuraStacksPlaceholder extends AbstractMxPlaceholder {

    public MxAuraStacksPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.aura.stacks");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context, extractArgument());
    }

    public static String evaluate(PlaceholderContext context, String arg) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (entity == null || svc == null || svc.auraEngine() == null || arg == null || arg.isBlank()) return "0";
        return Integer.toString(svc.auraEngine().getStacks(entity.getUniqueId(), arg.trim()));
    }
}
