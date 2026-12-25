package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.damage.tags", version = "5.14", usedPlaceholderArguments = 0)
public final class MxDamageTagsPlaceholder extends AbstractMxPlaceholder {

    public MxDamageTagsPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.damage.tags");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.damageEngine() == null) return "";
        var tags = svc.damageEngine().getLastDamageTags(entity.getUniqueId());
        return tags.isEmpty() ? "" : String.join(",", tags);
    }
}
