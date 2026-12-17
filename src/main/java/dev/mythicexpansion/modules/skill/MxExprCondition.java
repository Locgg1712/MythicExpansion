package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;
import io.lumine.mythic.api.skills.conditions.ISkillMetaCondition;

/**
 * Expression comparison condition ({@code mxExpr}) evaluating {@code lhs <op> rhs}
 * where both sides may contain variables, placeholders, and math expressions.
 */
public final class MxExprCondition implements IEntityCondition, ISkillMetaCondition {

    private final VariableResolver variableResolver;
    private final String lhsExpr;
    private final String operator;
    private final String rhsExpr;

    public MxExprCondition(VariableResolver variableResolver, MythicLineConfig config) {
        this.variableResolver = variableResolver;
        String combined = config.getString(new String[]{"expr", "expression", "e"}, "");
        if (!combined.isBlank()) {
            ParsedComparison parsed = parseComparison(combined);
            this.lhsExpr = parsed.lhs();
            this.operator = parsed.op();
            this.rhsExpr = parsed.rhs();
        } else {
            this.lhsExpr = config.getString(new String[]{"lhs", "a", "left"}, "0");
            this.operator = config.getString(new String[]{"op", "operator"}, ">=");
            this.rhsExpr = config.getString(new String[]{"rhs", "b", "right"}, "0");
        }
    }

    @Override
    public boolean check(AbstractEntity entity) {
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(null, entity);
        return evaluate(ctx);
    }

    @Override
    public boolean check(SkillMetadata data) {
        AbstractEntity target = data != null && data.hasEntityTargets()
                ? data.getEntityTargets().iterator().next()
                : null;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
        return evaluate(ctx);
    }

    public boolean evaluate(VariableContext context) {
        double left = variableResolver.resolveDouble(lhsExpr, context, 0.0);
        double right = variableResolver.resolveDouble(rhsExpr, context, 0.0);
        return compare(left, operator, right);
    }

    public static boolean compare(double left, String op, double right) {
        return switch (op) {
            case "==", "=" -> Math.abs(left - right) < 1e-9;
            case "!=", "<>" -> Math.abs(left - right) >= 1e-9;
            case ">" -> left > right;
            case ">=" -> left >= right;
            case "<" -> left < right;
            case "<=" -> left <= right;
            default -> false;
        };
    }

    public record ParsedComparison(String lhs, String op, String rhs) {}

    public static ParsedComparison parseComparison(String expr) {
        String[] ops = {">=", "<=", "==", "!=", "<>", ">", "<", "="};
        int depth = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (c == '<') {
                // Distinguish placeholder <caster.level> from comparison operator
                int close = expr.indexOf('>', i + 1);
                if (close > i + 1 && !expr.substring(i + 1, close).contains(" ")) {
                    i = close;
                    continue;
                }
            }
            if (c == '(') depth++;
            else if (c == ')') depth = Math.max(0, depth - 1);
            else if (depth == 0) {
                for (String op : ops) {
                    if (expr.startsWith(op, i)) {
                        return new ParsedComparison(
                                expr.substring(0, i).trim(),
                                op,
                                expr.substring(i + op.length()).trim()
                        );
                    }
                }
            }
        }
        // Fallback: treat truthy expression as != 0
        return new ParsedComparison(expr.trim(), "!=", "0");
    }
}
