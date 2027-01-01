package dev.mythicexpansion.modules.variable;

import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.math.ExpressionException;
import dev.mythicexpansion.modules.math.MathFunctions;
import dev.mythicexpansion.modules.skill.placeholders.MxPlaceholderServices;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves placeholders, scoped variables, PlaceholderAPI tokens, default values ({@code <key|default>}),
 * and nested mathematical expressions into String, int, float, or double values.
 */
public final class VariableResolver {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("<([^<>]+)>");
    private static final Pattern INLINE_MATH_PATTERN = Pattern.compile("\\$\\[([^\\[\\]]+)]");
    private static final int MAX_PASSES = 6;

    private final ExpressionEngine expressionEngine;
    private final VariableStore store;
    private final PlaceholderApiBridge papiBridge;
    private volatile AuraEngine auraEngine;

    public VariableResolver(ExpressionEngine expressionEngine, VariableStore store, PlaceholderApiBridge papiBridge) {
        this.expressionEngine = expressionEngine;
        this.store = store;
        this.papiBridge = papiBridge;
    }

    public void setAuraEngine(AuraEngine auraEngine) {
        this.auraEngine = auraEngine;
    }

    private AuraEngine resolveAuraEngine() {
        AuraEngine local = this.auraEngine;
        if (local != null) {
            return local;
        }
        MxPlaceholderServices svc = MxPlaceholderServices.current();
        return svc != null ? svc.auraEngine() : null;
    }

    /**
     * Resolves placeholders and nested expressions into a final String.
     */
    public String resolveString(String template, VariableContext context) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String current = template;
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            String previous = current;
            current = substitutePlaceholders(current, context);
            if (papiBridge != null && papiBridge.isAvailable() && current.indexOf('%') >= 0) {
                current = papiBridge.parse(context.getPlaceholderPlayer(), current);
            }
            current = evaluateInlineMath(current, context);
            if (current.equals(previous)) {
                break;
            }
        }
        return current;
    }

    /**
     * Resolves a numeric parameter which may contain placeholders, variable names,
     * and full mathematical expressions (e.g. {@code "<caster.level>*10 + 5"}).
     */
    public double resolveDouble(String input, VariableContext context, double defaultValue) {
        if (input == null || input.isBlank()) {
            return defaultValue;
        }
        String resolved = resolveString(input, context).trim();
        while (resolved.length() >= 2
                && ((resolved.startsWith("\"") && resolved.endsWith("\""))
                || (resolved.startsWith("'") && resolved.endsWith("'")))) {
            resolved = resolved.substring(1, resolved.length() - 1).trim();
        }
        if (resolved.isEmpty()) {
            return defaultValue;
        }
        // Fast path for plain numbers
        Double direct = tryParseDouble(resolved);
        if (direct != null) {
            return direct;
        }
        try {
            return expressionEngine.evaluateDouble(resolved, name -> lookupNumericVariable(name, context));
        } catch (ExpressionException ex) {
            return defaultValue;
        }
    }

    public float resolveFloat(String input, VariableContext context, float defaultValue) {
        return (float) resolveDouble(input, context, defaultValue);
    }

    public int resolveInt(String input, VariableContext context, int defaultValue) {
        return (int) Math.round(resolveDouble(input, context, defaultValue));
    }

    public double lookupNumericVariable(String rawName, VariableContext context) {
        Optional<String> raw = resolveRawKey(rawName, context);
        if (raw.isPresent()) {
            Double parsed = tryParseDouble(raw.get());
            if (parsed != null) {
                return parsed;
            }
            try {
                return expressionEngine.evaluateDouble(raw.get(), k -> {
                    Optional<String> nested = resolveRawKey(k, context);
                    if (nested.isPresent()) {
                        Double d = tryParseDouble(nested.get());
                        if (d != null) return d;
                    }
                    Double c = MathFunctions.constant(k);
                    return c != null ? c : 0.0;
                });
            } catch (ExpressionException ignored) {
                return 0.0;
            }
        }
        Double constant = MathFunctions.constant(rawName);
        return constant != null ? constant : 0.0;
    }

    public Optional<String> resolveRawKey(String rawKey, VariableContext context) {
        if (rawKey == null || rawKey.isBlank()) {
            return Optional.empty();
        }
        String keyPart = rawKey;
        String fallback = null;
        int pipe = rawKey.indexOf('|');
        if (pipe >= 0) {
            keyPart = rawKey.substring(0, pipe).trim();
            fallback = rawKey.substring(pipe + 1).trim();
        } else {
            keyPart = keyPart.trim();
        }

        VariableContext safeCtx = context != null ? context : VariableContext.empty();
        String lower = keyPart.toLowerCase(Locale.ROOT);
        Optional<String> found = lookupByScope(lower, safeCtx);
        if (found.isPresent()) {
            return found;
        }
        return fallback != null ? Optional.of(fallback) : Optional.empty();
    }

    private static final java.util.Map<String, String> SPECIAL_ESCAPES = java.util.Map.ofEntries(
            java.util.Map.entry("&co", ":"),
            java.util.Map.entry("&sq", "'"),
            java.util.Map.entry("&da", "-"),
            java.util.Map.entry("&bs", "\\"),
            java.util.Map.entry("&fs", "/"),
            java.util.Map.entry("&sp", " "),
            java.util.Map.entry("&cm", ","),
            java.util.Map.entry("&sc", ";"),
            java.util.Map.entry("&eq", "="),
            java.util.Map.entry("&ss", "\u00A7"),
            java.util.Map.entry("&dq", "\""),
            java.util.Map.entry("&rb", "]"),
            java.util.Map.entry("&lb", "["),
            java.util.Map.entry("&rc", "}"),
            java.util.Map.entry("&lc", "{"),
            java.util.Map.entry("&nl", "\n"),
            java.util.Map.entry("&nm", "#"),
            java.util.Map.entry("&heart", "\u2665"),
            java.util.Map.entry("&skull", "\u2620")
    );

    private Optional<String> lookupByScope(String lowerKey, VariableContext context) {
        String escape = SPECIAL_ESCAPES.get(lowerKey);
        if (escape != null) {
            return Optional.of(escape);
        }
        if (lowerKey.equals("random.uuid")) {
            return Optional.of(java.util.UUID.randomUUID().toString());
        }
        // Explicit scope prefixes
        if (lowerKey.startsWith("param.") || lowerKey.startsWith("skill.param.") || lowerKey.startsWith("mx.param.")) {
            String paramName = lowerKey.substring(lowerKey.lastIndexOf('.') + 1);
            return context.getParameterScope().get(paramName);
        }
        if (lowerKey.startsWith("caster.var.")) {
            String varName = lowerKey.substring("caster.var.".length());
            return store.getEntity(context.getCasterId(), varName).map(String::valueOf)
                    .or(() -> Optional.ofNullable(context.getCasterVars().get(varName)).map(String::valueOf));
        }
        if (lowerKey.startsWith("caster.")) {
            String prop = lowerKey.substring("caster.".length());
            if (prop.startsWith("mx.aura.stacks.")) {
                String auraName = prop.substring("mx.aura.stacks.".length());
                AuraEngine engine = resolveAuraEngine();
                UUID id = context.getCasterId() != null ? context.getCasterId() : context.getTargetId();
                return Optional.of(Integer.toString(engine != null && id != null && !auraName.isBlank()
                        ? engine.getStacks(id, auraName) : 0));
            }
            if (prop.startsWith("mx.aura.has.")) {
                String auraName = prop.substring("mx.aura.has.".length());
                AuraEngine engine = resolveAuraEngine();
                UUID id = context.getCasterId() != null ? context.getCasterId() : context.getTargetId();
                return Optional.of(engine != null && id != null && !auraName.isBlank()
                        && engine.hasAura(id, auraName) ? "1" : "0");
            }
            Object v = context.getCasterVars().get(prop);
            if (v != null) return Optional.of(String.valueOf(v));
            return store.getEntity(context.getCasterId(), prop).map(String::valueOf);
        }
        if (lowerKey.startsWith("target.var.")) {
            String varName = lowerKey.substring("target.var.".length());
            return store.getEntity(context.getTargetId(), varName).map(String::valueOf)
                    .or(() -> Optional.ofNullable(context.getTargetVars().get(varName)).map(String::valueOf));
        }
        if (lowerKey.startsWith("target.")) {
            String prop = lowerKey.substring("target.".length());
            if (prop.startsWith("mx.aura.stacks.")) {
                String auraName = prop.substring("mx.aura.stacks.".length());
                AuraEngine engine = resolveAuraEngine();
                UUID id = context.getTargetId();
                return Optional.of(Integer.toString(engine != null && id != null && !auraName.isBlank()
                        ? engine.getStacks(id, auraName) : 0));
            }
            if (prop.startsWith("mx.aura.has.")) {
                String auraName = prop.substring("mx.aura.has.".length());
                AuraEngine engine = resolveAuraEngine();
                UUID id = context.getTargetId();
                return Optional.of(engine != null && id != null && !auraName.isBlank()
                        && engine.hasAura(id, auraName) ? "1" : "0");
            }
            Object v = context.getTargetVars().get(prop);
            if (v != null) return Optional.of(String.valueOf(v));
            return store.getEntity(context.getTargetId(), prop).map(String::valueOf);
        }
        if (lowerKey.startsWith("trigger.var.")) {
            String varName = lowerKey.substring("trigger.var.".length());
            return store.getEntity(context.getTriggerId(), varName).map(String::valueOf)
                    .or(() -> Optional.ofNullable(context.getTriggerVars().get(varName)).map(String::valueOf));
        }
        if (lowerKey.startsWith("trigger.")) {
            String prop = lowerKey.substring("trigger.".length());
            Object v = context.getTriggerVars().get(prop);
            if (v != null) return Optional.of(String.valueOf(v));
            return store.getEntity(context.getTriggerId(), prop).map(String::valueOf);
        }
        if (lowerKey.startsWith("item.")) {
            String prop = lowerKey.substring("item.".length());
            // MythicMobs 5.14.0 renamed <item.level> to <item.droplevel>; support both aliases cleanly
            if (prop.equals("level")) {
                Object v = context.getItemVars().get("droplevel");
                if (v != null) return Optional.of(String.valueOf(v));
            }
            Object v = context.getItemVars().get(prop);
            if (v != null) return Optional.of(String.valueOf(v));
            if (prop.equals("droplevel")) {
                Object dropLvl = context.getDropVars().get("level");
                if (dropLvl != null) return Optional.of(String.valueOf(dropLvl));
            }
            return Optional.empty();
        }
        if (lowerKey.startsWith("drop.")) {
            String prop = lowerKey.substring("drop.".length());
            Object v = context.getDropVars().get(prop);
            if (v != null) return Optional.of(String.valueOf(v));
            return Optional.empty();
        }
        if (lowerKey.startsWith("skill.var.") || lowerKey.startsWith("skill.")) {
            String prop = lowerKey.startsWith("skill.var.")
                    ? lowerKey.substring("skill.var.".length())
                    : lowerKey.substring("skill.".length());
            Object v = context.getSkillVars().get(prop);
            if (v != null) return Optional.of(String.valueOf(v));
            return context.getParameterScope().get(prop);
        }
        if (lowerKey.startsWith("global.") || lowerKey.startsWith("mx.var.")) {
            String prop = lowerKey.substring(lowerKey.indexOf('.') + 1);
            if (prop.startsWith("var.")) prop = prop.substring(4);
            return store.getGlobal(prop).map(String::valueOf);
        }

        // Unscoped lookup precedence: MetaSkill parameter -> skill var -> item/drop var -> caster var -> caster store -> target var -> trigger var -> global
        Optional<String> param = context.getParameterScope().get(lowerKey);
        if (param.isPresent()) return param;

        Object sv = context.getSkillVars().get(lowerKey);
        if (sv != null) return Optional.of(String.valueOf(sv));

        Object iv = context.getItemVars().get(lowerKey);
        if (iv != null) return Optional.of(String.valueOf(iv));

        Object dv = context.getDropVars().get(lowerKey);
        if (dv != null) return Optional.of(String.valueOf(dv));

        Object cv = context.getCasterVars().get(lowerKey);
        if (cv != null) return Optional.of(String.valueOf(cv));

        Optional<Object> storedCaster = store.getEntity(context.getCasterId(), lowerKey);
        if (storedCaster.isPresent()) return Optional.of(String.valueOf(storedCaster.get()));

        Object tv = context.getTargetVars().get(lowerKey);
        if (tv != null) return Optional.of(String.valueOf(tv));

        Object trv = context.getTriggerVars().get(lowerKey);
        if (trv != null) return Optional.of(String.valueOf(trv));

        return store.getGlobal(lowerKey).map(String::valueOf);
    }

    private String substitutePlaceholders(String input, VariableContext context) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder(input.length());
        while (matcher.find()) {
            String token = matcher.group(1);
            Optional<String> value = resolveRawKey(token, context);
            String replacement = value.orElse(matcher.group(0));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String evaluateInlineMath(String input, VariableContext context) {
        Matcher matcher = INLINE_MATH_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder(input.length());
        while (matcher.find()) {
            String expr = matcher.group(1);
            double result = resolveDouble(expr, context, 0.0);
            String formatted = (Math.floor(result) == result && Math.abs(result) < 1e15)
                    ? Long.toString((long) result)
                    : Double.toString(result);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(formatted));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static Double tryParseDouble(String text) {
        try {
            double v = Double.parseDouble(text);
            return Double.isFinite(v) ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
