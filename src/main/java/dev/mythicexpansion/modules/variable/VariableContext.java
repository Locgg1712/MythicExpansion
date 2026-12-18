package dev.mythicexpansion.modules.variable;

import dev.mythicexpansion.core.context.ParameterScope;
import org.bukkit.OfflinePlayer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable snapshot of variables available during placeholder & expression evaluation
 * across caster, target, trigger, skill, item, and drop contexts.
 */
public final class VariableContext {

    private final UUID casterId;
    private final UUID targetId;
    private final UUID triggerId;
    private final OfflinePlayer placeholderPlayer;
    private final ParameterScope parameterScope;
    private final Map<String, Object> casterVars;
    private final Map<String, Object> targetVars;
    private final Map<String, Object> triggerVars;
    private final Map<String, Object> skillVars;
    private final Map<String, Object> itemVars;
    private final Map<String, Object> dropVars;

    private VariableContext(Builder builder) {
        this.casterId = builder.casterId;
        this.targetId = builder.targetId;
        this.triggerId = builder.triggerId;
        this.placeholderPlayer = builder.placeholderPlayer;
        this.parameterScope = builder.parameterScope != null ? builder.parameterScope : ParameterScope.empty();
        this.casterVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.casterVars));
        this.targetVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.targetVars));
        this.triggerVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.triggerVars));
        this.skillVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.skillVars));
        this.itemVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.itemVars));
        this.dropVars = Collections.unmodifiableMap(new LinkedHashMap<>(builder.dropVars));
    }

    public static Builder builder() {
        return new Builder();
    }

    public static VariableContext empty() {
        return builder().build();
    }

    public UUID getCasterId() { return casterId; }
    public UUID getTargetId() { return targetId; }
    public UUID getTriggerId() { return triggerId; }
    public OfflinePlayer getPlaceholderPlayer() { return placeholderPlayer; }
    public ParameterScope getParameterScope() { return parameterScope; }
    public Map<String, Object> getCasterVars() { return casterVars; }
    public Map<String, Object> getTargetVars() { return targetVars; }
    public Map<String, Object> getTriggerVars() { return triggerVars; }
    public Map<String, Object> getSkillVars() { return skillVars; }
    public Map<String, Object> getItemVars() { return itemVars; }
    public Map<String, Object> getDropVars() { return dropVars; }

    public static final class Builder {
        private UUID casterId;
        private UUID targetId;
        private UUID triggerId;
        private OfflinePlayer placeholderPlayer;
        private ParameterScope parameterScope = ParameterScope.empty();
        private final Map<String, Object> casterVars = new LinkedHashMap<>();
        private final Map<String, Object> targetVars = new LinkedHashMap<>();
        private final Map<String, Object> triggerVars = new LinkedHashMap<>();
        private final Map<String, Object> skillVars = new LinkedHashMap<>();
        private final Map<String, Object> itemVars = new LinkedHashMap<>();
        private final Map<String, Object> dropVars = new LinkedHashMap<>();

        public Builder casterId(UUID id) { this.casterId = id; return this; }
        public Builder targetId(UUID id) { this.targetId = id; return this; }
        public Builder triggerId(UUID id) { this.triggerId = id; return this; }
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

        public Builder triggerVar(String key, Object value) {
            if (key != null && value != null) triggerVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public Builder skillVar(String key, Object value) {
            if (key != null && value != null) skillVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public Builder itemVar(String key, Object value) {
            if (key != null && value != null) itemVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public Builder dropVar(String key, Object value) {
            if (key != null && value != null) dropVars.put(key.trim().toLowerCase(Locale.ROOT), value);
            return this;
        }

        public VariableContext build() {
            return new VariableContext(this);
        }
    }
}
