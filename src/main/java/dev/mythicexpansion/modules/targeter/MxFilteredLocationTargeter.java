package dev.mythicexpansion.modules.targeter;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.ILocationTargeter;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Spatial ring/grid location targeter ({@code @mxLocationsInRadius}) filtered by inline location conditions.
 */
public final class MxFilteredLocationTargeter implements ILocationTargeter {

    private final TargeterConditionEvaluator evaluator;
    private final VariableResolver variableResolver;
    private final String radiusExpr;
    private final int points;
    private final double yOffset;
    private final ConditionExpressionParser.ConditionNode conditionTree;

    public MxFilteredLocationTargeter(
            TargeterConditionEvaluator evaluator,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this.evaluator = evaluator;
        this.variableResolver = variableResolver;
        this.radiusExpr = config.getString(new String[]{"radius", "r"}, "8");
        this.points = Math.max(1, Math.min(64, config.getInteger(new String[]{"points", "amount", "p"}, 8)));
        this.yOffset = config.getDouble(new String[]{"yOffset", "y"}, 0.0);
        this.conditionTree = ConditionExpressionParser.parse(config.getString(new String[]{"conditions", "cond", "c"}, ""));
    }

    @Override
    public Collection<AbstractLocation> getLocations(SkillMetadata data) {
        if (data == null || data.getOrigin() == null) {
            return List.of();
        }
        Location origin = BukkitAdapter.adapt(data.getOrigin());
        World world = origin.getWorld();
        if (world == null) {
            return List.of();
        }

        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, null);
        double radius = Math.max(0.0, Math.min(64.0, variableResolver.resolveDouble(radiusExpr, ctx, 8.0)));

        List<AbstractLocation> out = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double angle = (2.0 * Math.PI * i) / points;
            Location loc = new Location(
                    world,
                    origin.getX() + Math.cos(angle) * radius,
                    origin.getY() + yOffset,
                    origin.getZ() + Math.sin(angle) * radius,
                    origin.getYaw(),
                    origin.getPitch()
            );
            TargeterConditionEvaluator.LocationEvalContext evalCtx =
                    new TargeterConditionEvaluator.LocationEvalContext(loc, origin, ctx);
            if (evaluator.testLocation(conditionTree, evalCtx)) {
                out.add(BukkitAdapter.adapt(loc));
            }
        }
        return out;
    }
}
