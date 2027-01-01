package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.boss.phase", version = "5.14", usedPlaceholderArguments = 0)
public final class MxBossPhasePlaceholder extends AbstractMxPlaceholder {

    public MxBossPhasePlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.boss.phase");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        return evaluate(context);
    }

    public static String evaluate(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        if (entity == null || svc == null || svc.bossPhaseLookup() == null) return "none";
        String phase = svc.bossPhaseLookup().apply(entity.getUniqueId());
        return phase != null ? phase : "none";
    }
}
