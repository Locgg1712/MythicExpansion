package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.damage.crit", version = "5.14", usedPlaceholderArguments = 0)
public final class MxDamageCritPlaceholder extends AbstractMxPlaceholder {

    public MxDamageCritPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.damage.crit");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.damageEngine() == null) return "false";
        return svc.damageEngine().getLastDamage(entity.getUniqueId())
                .map(res -> Boolean.toString(res.critical()))
                .orElse("false");
    }
}
