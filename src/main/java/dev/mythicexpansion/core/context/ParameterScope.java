package dev.mythicexpansion.core.context;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable lexical scope for MetaSkill parameters supporting inheritance, overrides,
 * and complete isolation so child skills never leak mutations back to parent scopes.
 */
public final class ParameterScope {

    private static final ParameterScope EMPTY = new ParameterScope(null, Map.of(), 0);

    private final ParameterScope parent;
    private final Map<String, String> localParameters;
    private final int depth;

    private ParameterScope(ParameterScope parent, Map<String, String> localParameters, int depth) {
        this.parent = parent;
        this.localParameters = Collections.unmodifiableMap(localParameters);
        this.depth = depth;
    }

    public static ParameterScope empty() {
        return EMPTY;
    }

    public static ParameterScope root(Map<String, String> parameters) {
        return EMPTY.createChild(parameters, false);
    }

    /**
     * Creates an isolated child scope.
     *
     * @param childParameters parameters passed to the child skill
     * @param inheritParent   when true, child reads parent parameters unless overridden
     */
    public ParameterScope createChild(Map<String, String> childParameters, boolean inheritParent) {
        if (depth >= 32) {
            throw new IllegalStateException("Maximum MetaSkill nesting depth (32) exceeded");
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        if (childParameters != null) {
            for (Map.Entry<String, String> entry : childParameters.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    normalized.put(entry.getKey().trim().toLowerCase(Locale.ROOT), entry.getValue());
                }
            }
        }
        return new ParameterScope(inheritParent ? this : null, normalized, this.depth + 1);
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
        return parent != null ? parent.get(key) : Optional.empty();
    }

    public String getOrDefault(String name, String defaultValue) {
        return get(name).orElse(defaultValue);
    }

    public boolean has(String name) {
        return get(name).isPresent();
    }

    /**
     * Flattens visible parameters into a new map (child overrides parent).
     */
    public Map<String, String> flatten() {
        Map<String, String> merged = new LinkedHashMap<>();
        if (parent != null) {
            merged.putAll(parent.flatten());
        }
        merged.putAll(localParameters);
        return Collections.unmodifiableMap(merged);
    }

    public Map<String, String> localOnly() {
        return localParameters;
    }

    public int depth() {
        return depth;
    }
}
