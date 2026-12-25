package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.math.VectorMathEngine;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;
import org.bukkit.Location;

@MythicPlaceholder(placeholder = "mx.vec.right", version = "5.14", usedPlaceholderArguments = 0)
public final class MxVecRightPlaceholder extends AbstractMxPlaceholder {

    public MxVecRightPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.vec.right");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        if (entity == null || entity.getBukkitEntity() == null) return "1,0,0";
        Location loc = entity.getBukkitEntity().getLocation();
        return VectorMathEngine.right(loc.getYaw()).format();
    }
}
