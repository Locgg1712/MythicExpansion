package dev.mythicexpansion.core.context;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable lexical scope for MetaSkill parameters supporting default parameter declarations,
 * parent inheritance, overrides, typed reads with safe fallback, and complete isolation
 * so child skills never leak mutations back to parent scopes.
 *
 * <p>Precedence order (highest to lowest):
 * <ol>
 *     <li>Explicit caller-passed child parameter</li>
 *     <li>Inherited parent scope parameter (when {@code inheritParent=true})</li>
 *     <li>Callee declared default parameter</li>
 * </ol>
 */
public final class ParameterScope {

    private static final ParameterScope EMPTY = new ParameterScope(null, Map.of(), Map.of(), 0);

    private final ParameterScope parent;
    private final Map<String, String> localParameters;
    private final Map<String, String> defaultParameters;
    private final int depth;

    private ParameterScope(
            ParameterScope parent,
            Map<String, String> localParameters,
            Map<String, String> defaultParameters,
            int depth
    ) {
        this.parent = parent;
        this.localParameters = Collections.unmodifiableMap(localParameters);
        this.defaultParameters = Collections.unmodifiableMap(defaultParameters);
        this.depth = depth;
    }

    public static ParameterScope empty() {
        return EMPTY;
    }

    public static ParameterScope root(Map<String, String> parameters) {
        return EMPTY.createChild(parameters, Map.of(), false);
    }

    /**
     * Creates an isolated child scope without explicit callee defaults.
     */
    public ParameterScope createChild(Map<String, String> childParameters, boolean inheritParent) {
        return createChild(childParameters, Map.of(), inheritParent);
    }

    /**
     * Creates an isolated child scope with optional callee default declarations.
     *
     * @param childParameters parameters passed by the caller to the child skill
     * @param defaults        default parameter declarations applied only when neither caller nor inherited parent supplies the key
     * @param inheritParent   when true, child reads parent parameters unless overridden locally
     */
    public ParameterScope createChild(
            Map<String, String> childParameters,
            Map<String, String> defaults,
            boolean inheritParent
    ) {
        if (depth >= 32) {
            throw new IllegalStateException("Maximum MetaSkill nesting depth (32) exceeded");
        }
        return new ParameterScope(
                inheritParent ? this : null,
                normalizeMap(childParameters),
                normalizeMap(defaults),
                this.depth + 1
        );
    }

    private static Map<String, String> normalizeMap(Map<String, String> raw) {
        Map<String, String> normalized = new LinkedHashMap<>();
        if (raw != null) {
            for (Map.Entry<String, String> entry : raw.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    normalized.put(entry.getKey().trim().toLowerCase(Locale.ROOT), entry.getValue());
                }
            }
        }
        return normalized;
    }

    public Optional<String> get(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        String local = localParameters.get(key);
        if (local != null) {
            return Optional.of(local);
        }
        if (parent != null) {
            Optional<String> inherited = parent.get(key);
            if (inherited.isPresent()) {
                return inherited;
            }
        }
        return Optional.ofNullable(defaultParameters.get(key));
    }

    public String getOrDefault(String name, String defaultValue) {
        return get(name).orElse(defaultValue);
    }

    public double getDouble(String name, double fallback) {
        Optional<String> raw = get(name);
        if (raw.isEmpty()) return fallback;
        try {
            double parsed = Double.parseDouble(raw.get().trim());
            return Double.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public int getInt(String name, int fallback) {
        Optional<String> raw = get(name);
        if (raw.isEmpty()) return fallback;
        try {
            return Integer.parseInt(raw.get().trim());
        } catch (NumberFormatException ex) {
            try {
                double parsed = Double.parseDouble(raw.get().trim());
                return Double.isFinite(parsed) ? (int) Math.round(parsed) : fallback;
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
    }

    public boolean getBoolean(String name, boolean fallback) {
        Optional<String> raw = get(name);
        if (raw.isEmpty()) return fallback;
        String norm = raw.get().trim().toLowerCase(Locale.ROOT);
        if (norm.equals("true") || norm.equals("yes") || norm.equals("1")) return true;
        if (norm.equals("false") || norm.equals("no") || norm.equals("0")) return false;
        return fallback;
    }

    public boolean has(String name) {
        return get(name).isPresent();
    }

    /**
     * Flattens visible parameters into a new map (precedence: local > parent > defaults).
     */
    public Map<String, String> flatten() {
        Map<String, String> merged = new LinkedHashMap<>(defaultParameters);
        if (parent != null) {
            merged.putAll(parent.flatten());
        }
        merged.putAll(localParameters);
        return Collections.unmodifiableMap(merged);
    }

    public Map<String, String> localOnly() {
        return localParameters;
    }

    public Map<String, String> defaultsOnly() {
        return defaultParameters;
    }

    public int depth() {
        return depth;
    }
}
