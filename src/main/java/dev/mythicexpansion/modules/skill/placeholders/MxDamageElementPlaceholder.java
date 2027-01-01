package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.damage.element", version = "5.14", usedPlaceholderArguments = 0)
public final class MxDamageElementPlaceholder extends AbstractMxPlaceholder {

    public MxDamageElementPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.damage.element");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.damageEngine() == null) return "PHYSICAL";
        return svc.damageEngine().getLastDamage(entity.getUniqueId())
                .map(res -> res.element().id())
                .orElse("PHYSICAL");
    }
}
