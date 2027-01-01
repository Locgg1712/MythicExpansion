package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

import java.util.Locale;

@MythicPlaceholder(placeholder = "mx.aura.remaining", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxAuraRemainingPlaceholder extends AbstractMxPlaceholder {

    public MxAuraRemainingPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.aura.remaining");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        String arg = extractArgument();
        if (entity == null || svc == null || svc.auraEngine() == null || arg.isBlank()) return "0";
        return String.format(Locale.ROOT, "%.1f", svc.auraEngine().getRemainingSeconds(entity.getUniqueId(), arg.trim()));
    }
}
