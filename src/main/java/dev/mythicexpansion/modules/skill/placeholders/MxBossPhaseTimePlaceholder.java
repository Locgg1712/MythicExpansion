package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.boss.phase_time", version = "5.14", usedPlaceholderArguments = 0)
public final class MxBossPhaseTimePlaceholder extends AbstractMxPlaceholder {

    public MxBossPhaseTimePlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.boss.phase_time");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.aiAndBossEngine() == null) return "0";
        return formatNumber(Math.floor(svc.aiAndBossEngine().getPhaseElapsedSeconds(entity.getUniqueId())));
    }
}
