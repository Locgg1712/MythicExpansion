package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.math.VectorMathEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;

@MythicPlaceholder(placeholder = "mx.vec.rotate", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxVecRotatePlaceholder extends AbstractMxPlaceholder {

    public MxVecRotatePlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.vec.rotate");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        String arg = extractArgument();
        MxPlaceholderServices svc = services();
        if (arg.isBlank() || svc == null || svc.variableResolver() == null) return "0,0,0";
        VariableContext ctx = buildVariableContext(context);
        String[] parts = arg.split(",");
        if (parts.length != 4) return "0,0,0";
        double x = svc.variableResolver().resolveDouble(parts[0].trim(), ctx, 0.0);
        double y = svc.variableResolver().resolveDouble(parts[1].trim(), ctx, 0.0);
        double z = svc.variableResolver().resolveDouble(parts[2].trim(), ctx, 0.0);
        double deg = svc.variableResolver().resolveDouble(parts[3].trim(), ctx, 0.0);
        return VectorMathEngine.rotateY(x, y, z, deg).format();
    }
}
