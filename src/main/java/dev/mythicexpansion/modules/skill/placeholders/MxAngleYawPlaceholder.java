package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.math.VectorMathEngine;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.angle.yaw", version = "5.14", usedPlaceholderArguments = 0)
public final class MxAngleYawPlaceholder extends AbstractMxPlaceholder {

    public MxAngleYawPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.angle.yaw");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        if (entity == null || entity.getBukkitEntity() == null) return "0";
        return VectorMathEngine.formatDouble(VectorMathEngine.normalizeAngle(entity.getBukkitEntity().getLocation().getYaw()));
    }
}
