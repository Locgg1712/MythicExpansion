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

    private static final java.util.Set<String> ENTITY_FLAG_PREDICATES = java.util.Set.of(
            "true", "false", "isliving", "living", "isplayer", "player", "ismob", "mob", "ismonster",
            "ismythicmob", "mythicmob", "iscaster", "caster", "dead", "isdead", "stunned",
            "onground", "inwater", "onfire", "sneaking", "sprinting", "flying"
    );
    private static final java.util.Set<String> ENTITY_KV_PREDICATES = java.util.Set.of(
            "haspermission", "permission", "perm", "entitytype", "type", "world", "inbiome", "biome", "expr"
    );
    private static final java.util.Set<String> ENTITY_METRIC_PREDICATES = java.util.Set.of(
            "health", "hp", "healthpercent", "hppct", "distance", "dist", "y"
    );
    private static final java.util.Set<String> LOCATION_FLAG_PREDICATES = java.util.Set.of(
            "true", "false", "solid", "air", "passable", "liquid", "inwater"
    );
    private static final java.util.Set<String> LOCATION_KV_PREDICATES = java.util.Set.of(
            "world", "block", "material", "inbiome", "biome"
    );
    private static final java.util.Set<String> LOCATION_METRIC_PREDICATES = java.util.Set.of(
            "distance", "dist", "x", "y", "z"
    );
    private static final java.util.regex.Pattern COMPARISON_OP_PATTERN =
            java.util.regex.Pattern.compile("(<=|>=|==|!=|<|>|=)");

    /**
     * Statically validates a parsed entity condition AST against built-in and registered custom predicates.
     */
    public java.util.List<String> validateCondition(ConditionExpressionParser.ConditionNode node) {
        return validateConditionNode(node, customEntityPredicates.keySet(), false);
    }

    /**
     * Statically validates a parsed location condition AST against built-in and registered custom predicates.
     */
    public java.util.List<String> validateLocationCondition(ConditionExpressionParser.ConditionNode node) {
        return validateConditionNode(node, customLocationPredicates.keySet(), true);
    }

    /**
     * Statically validates a parsed location condition AST against built-in predicates only.
     */
    public static java.util.List<String> validateBuiltInLocationCondition(ConditionExpressionParser.ConditionNode node) {
        return validateConditionNode(node, java.util.Set.of(), true);
    }

    /**
     * Statically validates a parsed entity condition AST against built-in predicates only.
     */
    public static java.util.List<String> validateBuiltInCondition(ConditionExpressionParser.ConditionNode node) {
        return validateConditionNode(node, java.util.Set.of(), false);
    }

    /**
     * Statically validates a parsed entity condition expression string against built-in predicates only.
     */
    public static java.util.List<String> validateBuiltInCondition(String rawCondition) {
        return validateBuiltInCondition(ConditionExpressionParser.parse(rawCondition));
    }

    private static java.util.List<String> validateConditionNode(
            ConditionExpressionParser.ConditionNode node,
            java.util.Set<String> customKeys,
            boolean locationMode
    ) {
        java.util.List<String> errors = new java.util.ArrayList<>();
        collectConditionErrors(node, customKeys, locationMode, errors);
        return java.util.List.copyOf(errors);
    }

    private static void collectConditionErrors(
            ConditionExpressionParser.ConditionNode node,
            java.util.Set<String> customKeys,
            boolean locationMode,
            java.util.List<String> errors
    ) {
        if (node == null || node instanceof ConditionExpressionParser.ConditionNode.AlwaysTrue) {
            return;
        }
        if (node instanceof ConditionExpressionParser.ConditionNode.Invalid invalid) {
            errors.add("Invalid condition syntax: " + invalid.reason());
        } else if (node instanceof ConditionExpressionParser.ConditionNode.Not not) {
            collectConditionErrors(not.child(), customKeys, locationMode, errors);
        } else if (node instanceof ConditionExpressionParser.ConditionNode.And and) {
            collectConditionErrors(and.left(), customKeys, locationMode, errors);
            collectConditionErrors(and.right(), customKeys, locationMode, errors);
        } else if (node instanceof ConditionExpressionParser.ConditionNode.Or or) {
            collectConditionErrors(or.left(), customKeys, locationMode, errors);
            collectConditionErrors(or.right(), customKeys, locationMode, errors);
        } else if (node instanceof ConditionExpressionParser.ConditionNode.Atom atom) {
            String err = validateAtom(atom.text(), customKeys, locationMode);
            if (err != null) {
                errors.add(err);
            }
        }
    }

    private static String validateAtom(String rawAtom, java.util.Set<String> customKeys, boolean locationMode) {
        if (rawAtom == null || rawAtom.isBlank()) {
            return "Empty condition atom";
        }
        String atom = rawAtom.trim();
        String lower = atom.toLowerCase(Locale.ROOT);
        var flags = locationMode ? LOCATION_FLAG_PREDICATES : ENTITY_FLAG_PREDICATES;
        if (flags.contains(lower)) {
            return null;
        }
        int colon = atom.indexOf(':');
        if (colon > 0) {
            String key = atom.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = atom.substring(colon + 1).trim();
            if (val.isEmpty()) {
                return "Missing value for condition '" + key + "'";
            }
            if (customKeys.contains(key)) {
                return null;
            }
            var kvKeys = locationMode ? LOCATION_KV_PREDICATES : ENTITY_KV_PREDICATES;
            if (!kvKeys.contains(key)) {
                return "Unsupported condition predicate: " + key;
            }
            if ("expr".equals(key) && !COMPARISON_OP_PATTERN.matcher(val).find()) {
                return "Condition 'expr' requires a comparison operator: " + atom;
            }
            return null;
        }
        if (customKeys.contains(lower)) {
            return null;
        }
        if (COMPARISON_OP_PATTERN.matcher(atom).find()) {
            MxExprCondition.ParsedComparison cmp = MxExprCondition.parseComparison(atom);
            String metric = cmp.lhs().trim().toLowerCase(Locale.ROOT);
            var metrics = locationMode ? LOCATION_METRIC_PREDICATES : ENTITY_METRIC_PREDICATES;
            if (metrics.contains(metric)) {
                return cmp.rhs().trim().isEmpty() ? "Missing right-hand value in condition: " + atom : null;
            }
            if (!locationMode && (metric.contains("<") || metric.startsWith("var.") || metric.matches("-?\\d+(\\.\\d+)?"))) {
                return null;
            }
            return "Unsupported condition metric: " + cmp.lhs().trim();
        }
        return "Unsupported condition predicate: " + atom;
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
            case "ismonster" -> { return entity instanceof org.bukkit.entity.Monster; }
            case "ismythicmob", "mythicmob" -> {
                return ctx.mythicMobCheck() != null && ctx.mythicMobCheck().test(entity);
            }
            case "iscaster", "caster" -> {
                return ctx.variableContext() != null
                        && ctx.variableContext().getCasterId() != null
                        && ctx.variableContext().getCasterId().equals(entity.getUniqueId());
            }
            case "dead", "isdead" -> { return entity.isDead(); }
            case "stunned" -> {
                BiPredicate<EntityEvalContext, String> customStun = customEntityPredicates.get("stunned");
                return customStun != null && customStun.test(ctx, "");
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
