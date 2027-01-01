package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

import java.util.UUID;

@MythicPlaceholder(placeholder = "mx.random.uuid", version = "5.14", usedPlaceholderArguments = 0)
public final class MxRandomUuidPlaceholder extends AbstractMxPlaceholder {

    public MxRandomUuidPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.random.uuid");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context);
    }

    public static String evaluate(PlaceholderContext context) {
        return UUID.randomUUID().toString();
    }
}
