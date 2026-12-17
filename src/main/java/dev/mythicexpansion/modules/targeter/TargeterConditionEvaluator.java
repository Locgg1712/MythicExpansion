package dev.mythicexpansion.modules.targeter;

import dev.mythicexpansion.modules.skill.MxExprCondition;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Evaluates parsed inline targeter condition ASTs against entities and locations,
 * supporting built-in predicates (living, player, mob, health, distance, permission,
 * entity type, biome, fluid/fire/ground state, math expr) and custom extension predicates.
 */
public final class TargeterConditionEvaluator {

    public record EntityEvalContext(
            Entity entity,
            Location origin,
            VariableContext variableContext,
            Predicate<Entity> mythicMobCheck
    ) {}

    public record LocationEvalContext(
            Location location,
            Location origin,
            VariableContext variableContext
    ) {}

    private final VariableResolver variableResolver;
    private final Map<String, BiPredicate<EntityEvalContext, String>> customEntityPredicates = new ConcurrentHashMap<>();
    private final Map<String, BiPredicate<LocationEvalContext, String>> customLocationPredicates = new ConcurrentHashMap<>();

    public TargeterConditionEvaluator(VariableResolver variableResolver) {
        this.variableResolver = variableResolver;
    }

    public void registerEntityPredicate(String name, BiPredicate<EntityEvalContext, String> predicate) {
        if (name != null && !name.isBlank() && predicate != null) {
            customEntityPredicates.put(name.trim().toLowerCase(Locale.ROOT), predicate);
        }
    }

    public void registerLocationPredicate(String name, BiPredicate<LocationEvalContext, String> predicate) {
        if (name != null && !name.isBlank() && predicate != null) {
            customLocationPredicates.put(name.trim().toLowerCase(Locale.ROOT), predicate);
        }
    }

    public boolean testEntity(ConditionExpressionParser.ConditionNode node, EntityEvalContext ctx) {
        if (ctx.entity() == null || !ctx.entity().isValid()) {
            return false;
        }
        return node.evaluate(ctx, eval -> evaluateEntityAtom(eval.context(), eval.atom()));
    }

    public boolean testLocation(ConditionExpressionParser.ConditionNode node, LocationEvalContext ctx) {
        if (ctx.location() == null) {
            return false;
        }
        return node.evaluate(ctx, eval -> evaluateLocationAtom(eval.context(), eval.atom()));
    }

    private boolean evaluateEntityAtom(EntityEvalContext ctx, String rawAtom) {
        String atom = rawAtom.trim();
        String lower = atom.toLowerCase(Locale.ROOT);
        Entity entity = ctx.entity();

        // Simple flag conditions
        switch (lower) {
            case "true" -> { return true; }
            case "false" -> { return false; }
            case "isliving", "living" -> { return entity instanceof LivingEntity && !entity.isDead(); }
            case "isplayer", "player" -> { return entity instanceof Player; }
            case "ismob", "mob" -> { return entity instanceof Mob; }
            case "ismythicmob", "mythicmob" -> {
                return ctx.mythicMobCheck() != null && ctx.mythicMobCheck().test(entity);
            }
            case "onground" -> { return entity.isOnGround(); }
            case "inwater" -> { return entity.isInWater(); }
            case "onfire" -> { return entity.getFireTicks() > 0; }
            case "sneaking" -> { return entity instanceof Player p && p.isSneaking(); }
            case "sprinting" -> { return entity instanceof Player p && p.isSprinting(); }
            case "flying" -> { return entity instanceof Player p && p.isFlying(); }
            default -> {}
        }

        // Key:value conditions
        int colon = atom.indexOf(':');
        if (colon > 0) {
            String key = atom.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = atom.substring(colon + 1).trim();
            BiPredicate<EntityEvalContext, String> custom = customEntityPredicates.get(key);
            if (custom != null) {
                return custom.test(ctx, val);
            }
            return switch (key) {
                case "haspermission", "permission", "perm" -> entity.hasPermission(val);
                case "entitytype", "type" -> entity.getType().name().equalsIgnoreCase(val);
                case "world" -> entity.getWorld() != null && entity.getWorld().getName().equalsIgnoreCase(val);
                case "inbiome", "biome" -> {
                    Location loc = entity.getLocation();
                    yield loc.getWorld() != null && loc.getBlock().getBiome().getKey().getKey().equalsIgnoreCase(val);
                }
                case "expr" -> {
                    MxExprCondition.ParsedComparison cmp = MxExprCondition.parseComparison(val);
                    double l = variableResolver.resolveDouble(cmp.lhs(), ctx.variableContext(), 0.0);
                    double r = variableResolver.resolveDouble(cmp.rhs(), ctx.variableContext(), 0.0);
                    yield MxExprCondition.compare(l, cmp.op(), r);
                }
                default -> false;
            };
        }

        // Custom flag predicate
        BiPredicate<EntityEvalContext, String> customFlag = customEntityPredicates.get(lower);
        if (customFlag != null) {
            return customFlag.test(ctx, "");
        }

        // Numeric comparisons: health, healthPercent, distance, y
        MxExprCondition.ParsedComparison cmp = MxExprCondition.parseComparison(atom);
        String metric = cmp.lhs().toLowerCase(Locale.ROOT);
        double threshold = variableResolver.resolveDouble(cmp.rhs(), ctx.variableContext(), 0.0);

        return switch (metric) {
            case "health", "hp" -> {
                if (!(entity instanceof LivingEntity living)) yield false;
                yield MxExprCondition.compare(living.getHealth(), cmp.op(), threshold);
            }
            case "healthpercent", "hppct" -> {
                if (!(entity instanceof LivingEntity living)) yield false;
                var attr = living.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                double max = attr != null ? attr.getValue() : 20.0;
                double pct = max > 0 ? (living.getHealth() / max) * 100.0 : 0.0;
                yield MxExprCondition.compare(pct, cmp.op(), threshold);
            }
            case "distance", "dist" -> {
                if (ctx.origin() == null || entity.getLocation() == null) yield false;
                if (ctx.origin().getWorld() != null && entity.getWorld() != null
                        && !ctx.origin().getWorld().equals(entity.getWorld())) {
                    yield false;
                }
                double dist = ctx.origin().toVector().distance(entity.getLocation().toVector());
                yield MxExprCondition.compare(dist, cmp.op(), threshold);
            }
            case "y" -> MxExprCondition.compare(entity.getLocation().getY(), cmp.op(), threshold);
            default -> {
                // Fallback: general expression evaluation
                double l = variableResolver.resolveDouble(cmp.lhs(), ctx.variableContext(), 0.0);
                yield MxExprCondition.compare(l, cmp.op(), threshold);
            }
        };
    }

    private boolean evaluateLocationAtom(LocationEvalContext ctx, String rawAtom) {
        String atom = rawAtom.trim();
        String lower = atom.toLowerCase(Locale.ROOT);
        Location loc = ctx.location();

        switch (lower) {
            case "true" -> { return true; }
            case "false" -> { return false; }
            case "solid" -> {
                Block b = loc.getWorld() != null ? loc.getBlock() : null;
                return b != null && b.getType().isSolid();
            }
            case "air", "passable" -> {
                Block b = loc.getWorld() != null ? loc.getBlock() : null;
                return b != null && b.isPassable();
            }
            case "liquid", "inwater" -> {
                Block b = loc.getWorld() != null ? loc.getBlock() : null;
                return b != null && b.isLiquid();
            }
            default -> {}
        }

        int colon = atom.indexOf(':');
        if (colon > 0) {
            String key = atom.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = atom.substring(colon + 1).trim();
            BiPredicate<LocationEvalContext, String> custom = customLocationPredicates.get(key);
            if (custom != null) {
                return custom.test(ctx, val);
            }
            return switch (key) {
                case "world" -> loc.getWorld() != null && loc.getWorld().getName().equalsIgnoreCase(val);
                case "block", "material" -> loc.getWorld() != null && loc.getBlock().getType().name().equalsIgnoreCase(val);
                case "inbiome", "biome" -> loc.getWorld() != null
                        && loc.getBlock().getBiome().getKey().getKey().equalsIgnoreCase(val);
                default -> false;
            };
        }

        MxExprCondition.ParsedComparison cmp = MxExprCondition.parseComparison(atom);
        String metric = cmp.lhs().toLowerCase(Locale.ROOT);
        double threshold = variableResolver.resolveDouble(cmp.rhs(), ctx.variableContext(), 0.0);
        return switch (metric) {
            case "distance", "dist" -> {
                if (ctx.origin() == null) yield false;
                if (ctx.origin().getWorld() != null && loc.getWorld() != null
                        && !ctx.origin().getWorld().equals(loc.getWorld())) {
                    yield false;
                }
                yield MxExprCondition.compare(ctx.origin().toVector().distance(loc.toVector()), cmp.op(), threshold);
            }
            case "x" -> MxExprCondition.compare(loc.getX(), cmp.op(), threshold);
            case "y" -> MxExprCondition.compare(loc.getY(), cmp.op(), threshold);
            case "z" -> MxExprCondition.compare(loc.getZ(), cmp.op(), threshold);
            default -> false;
        };
    }
}
