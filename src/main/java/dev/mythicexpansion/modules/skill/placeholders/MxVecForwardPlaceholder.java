package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.math.VectorMathEngine;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;
import org.bukkit.Location;

@MythicPlaceholder(placeholder = "mx.vec.forward", version = "5.14", usedPlaceholderArguments = 0)
public final class MxVecForwardPlaceholder extends AbstractMxPlaceholder {

    public MxVecForwardPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.vec.forward");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        if (entity == null || entity.getBukkitEntity() == null) return "0,0,1";
        Location loc = entity.getBukkitEntity().getLocation();
        return VectorMathEngine.forward(loc.getYaw(), loc.getPitch()).format();
    }
}
