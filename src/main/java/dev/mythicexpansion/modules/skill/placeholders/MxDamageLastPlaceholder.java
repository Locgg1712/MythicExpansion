package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.damage.last", version = "5.14", usedPlaceholderArguments = 0)
public final class MxDamageLastPlaceholder extends AbstractMxPlaceholder {

    public MxDamageLastPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.damage.last");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.damageEngine() == null) return "0";
        return svc.damageEngine().getLastDamage(entity.getUniqueId())
                .map(res -> formatNumber(res.finalDamage()))
                .orElse("0");
    }
}
