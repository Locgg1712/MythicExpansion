package dev.mythicexpansion.modules.variable;

import dev.mythicexpansion.core.context.ParameterScope;
import org.bukkit.OfflinePlayer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable snapshot of variables available during placeholder & expression evaluation.
 */
public final class VariableContext {

    private final UUID casterId;
    private final UUID targetId;
    private final OfflinePlayer placeholderPlayer;
    private final ParameterScope parameterScope;
    private final Map<String, Object> casterVars;
    private final Map<String, Object> targetVars;
    private final Map<String, Object> skillVars;

    private VariableContext(Builder builder) {
        this.casterId = builder.casterId;
        this.targetId = builder.targetId;
        this.placeholderPlayer = builder.placeholderPlayer;
        this.parameterScope = builder.parameterScope != null ? builder.parameterScope : ParameterScope.empty();
        this.casterVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.casterVars));
        this.targetVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.targetVars));
        this.skillVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.skillVars));
    }

    public static Builder builder() {
        return new Builder();
    }

    public UUID getCasterId() { return casterId; }
    public UUID getTargetId() { return targetId; }
    public OfflinePlayer getPlaceholderPlayer() { return placeholderPlayer; }
    public ParameterScope getParameterScope() { return parameterScope; }
    public Map<String, Object> getCasterVars() { return casterVars; }
    public Map<String, Object> getTargetVars() { return targetVars; }
    public Map<String, Object> getSkillVars() { return skillVars; }

    public static final class Builder {
        private UUID casterId;
        private UUID targetId;
        private OfflinePlayer placeholderPlayer;
        private ParameterScope parameterScope = ParameterScope.empty();
        private final Map<String, Object> casterVars = new LinkedHashMap<>();
        private final Map<String, Object> targetVars = new LinkedHashMap<>();
        private final Map<String, Object> skillVars = new LinkedHashMap<>();

        public Builder casterId(UUID id) { this.casterId = id; return this; }
        public Builder targetId(UUID id) { this.targetId = id; return this; }
        public Builder placeholderPlayer(OfflinePlayer player) { this.placeholderPlayer = player; return this; }
        public Builder parameterScope(ParameterScope scope) { this.parameterScope = scope; return this; }

        public Builder casterVar(String key, Object value) {
            if (key != null && value != null) casterVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public Builder targetVar(String key, Object value) {
            if (key != null && value != null) targetVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public Builder skillVar(String key, Object value) {
            if (key != null && value != null) skillVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public VariableContext build() {
            return new VariableContext(this);
        }
    }
}
