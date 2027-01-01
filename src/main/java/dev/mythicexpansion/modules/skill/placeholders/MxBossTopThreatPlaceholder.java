package dev.mythicexpansion.modules.skill.placeholders;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;

@MythicPlaceholder(placeholder = "mx.boss.topthreat", version = "5.14", usedPlaceholderArguments = 0)
public final class MxBossTopThreatPlaceholder extends AbstractMxPlaceholder {

    public MxBossTopThreatPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.boss.topthreat");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.aiAndBossEngine() == null) return "none";
        return svc.aiAndBossEngine().getTopThreat(entity.getUniqueId())
                .map(id -> {
                    if (Bukkit.getServer() != null) {
                        Entity top = Bukkit.getEntity(id);
                        if (top != null) return top.getName();
                    }
                    return id.toString();
                })
                .orElse("none");
    }
}
