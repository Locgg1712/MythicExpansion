package dev.mythicexpansion.modules.variable;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory scoped variable storage for global, entity/caster, and skill-execution variables.
 */
public final class VariableStore {

    private final Map<String, Object> globalVars = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Object>> entityVars = new ConcurrentHashMap<>();

    public void setGlobal(String key, Object value) {
        if (key == null || key.isBlank()) return;
        if (value == null) {
            globalVars.remove(normalize(key));
        } else {
            globalVars.put(normalize(key), value);
        }
    }

    public Optional<Object> getGlobal(String key) {
        if (key == null || key.isBlank()) return Optional.empty();
        return Optional.ofNullable(globalVars.get(normalize(key)));
    }

    public void setEntity(UUID entityId, String key, Object value) {
        if (entityId == null || key == null || key.isBlank()) return;
        if (value == null) {
            Map<String, Object> map = entityVars.get(entityId);
            if (map != null) {
                map.remove(normalize(key));
            }
            return;
        }
        entityVars.computeIfAbsent(entityId, id -> new ConcurrentHashMap<>())
                .put(normalize(key), value);
    }

    public Optional<Object> getEntity(UUID entityId, String key) {
        if (entityId == null || key == null || key.isBlank()) return Optional.empty();
        Map<String, Object> map = entityVars.get(entityId);
        return map == null ? Optional.empty() : Optional.ofNullable(map.get(normalize(key)));
    }

    public void clearEntity(UUID entityId) {
        if (entityId != null) {
            entityVars.remove(entityId);
        }
    }

    public void clearAll() {
        globalVars.clear();
        entityVars.clear();
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
