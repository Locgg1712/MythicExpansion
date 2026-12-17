package dev.mythicexpansion.core.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Centralized registry tracking all MythicExpansion components and preventing internal or reserved identifier collisions.
 */
public final class ComponentRegistry {

    /**
     * Reserved official MythicMobs built-in identifiers that MythicExpansion must never silently override.
     */
    private static final Set<String> RESERVED_OFFICIAL_MECHANICS = Set.of(
            "damage", "skill", "projectile", "missile", "chainmissile",
            "raytrace", "raytraceto", "pasteschematic", "fawepaste",
            "wepaste", "worldeditreplace", "wereplace"
    );

    private static final Set<String> RESERVED_OFFICIAL_CONDITIONS = Set.of(
            "premium", "isliving", "health", "distance", "haspermission"
    );

    private final Logger logger;
    private final Map<ComponentDescriptor.ComponentType, Map<String, ComponentDescriptor>> byType = new ConcurrentHashMap<>();
    private final List<ComponentDescriptor> ordered = Collections.synchronizedList(new ArrayList<>());

    public ComponentRegistry(Logger logger) {
        this.logger = logger != null ? logger : Logger.getLogger(ComponentRegistry.class.getName());
        for (ComponentDescriptor.ComponentType type : ComponentDescriptor.ComponentType.values()) {
            byType.put(type, new ConcurrentHashMap<>());
        }
    }

    public void register(ComponentDescriptor descriptor) {
        String key = normalize(descriptor.canonicalName());
        if (isReservedOfficial(descriptor.type(), key)) {
            throw new IllegalArgumentException(
                    "Refusing to register canonical " + descriptor.type() + " '" + descriptor.canonicalName()
                            + "' because it conflicts with a reserved official MythicMobs identifier."
            );
        }

        Map<String, ComponentDescriptor> table = byType.get(descriptor.type());
        ComponentDescriptor existing = table.putIfAbsent(key, descriptor);
        if (existing != null) {
            throw new IllegalStateException(
                    "Duplicate " + descriptor.type() + " registration for canonical identifier '"
                            + descriptor.canonicalName() + "' (existing module: " + existing.module() + ")"
            );
        }

        for (String alias : descriptor.aliases()) {
            String aliasKey = normalize(alias);
            if (isReservedOfficial(descriptor.type(), aliasKey)) {
                logger.fine(() -> "Skipping reserved official alias '" + alias + "' for " + descriptor.canonicalName());
                continue;
            }
            ComponentDescriptor aliasConflict = table.putIfAbsent(aliasKey, descriptor);
            if (aliasConflict != null && aliasConflict != descriptor) {
                throw new IllegalStateException(
                        "Alias collision on " + descriptor.type() + " '" + alias + "' between '"
                                + aliasConflict.canonicalName() + "' and '" + descriptor.canonicalName() + "'"
                );
            }
        }
        ordered.add(descriptor);
    }

    public boolean isReservedOfficial(ComponentDescriptor.ComponentType type, String identifier) {
        String norm = normalize(identifier);
        return switch (type) {
            case MECHANIC -> RESERVED_OFFICIAL_MECHANICS.contains(norm);
            case CONDITION -> RESERVED_OFFICIAL_CONDITIONS.contains(norm);
            default -> false;
        };
    }

    public Optional<ComponentDescriptor> find(ComponentDescriptor.ComponentType type, String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byType.get(type).get(normalize(identifier)));
    }

    public List<ComponentDescriptor> listAll() {
        synchronized (ordered) {
            return List.copyOf(ordered);
        }
    }

    public Map<ComponentDescriptor.ComponentType, Integer> countsByType() {
        Map<ComponentDescriptor.ComponentType, Integer> counts = new LinkedHashMap<>();
        for (ComponentDescriptor.ComponentType type : ComponentDescriptor.ComponentType.values()) {
            long count;
            synchronized (ordered) {
                count = ordered.stream().filter(d -> d.type() == type).count();
            }
            counts.put(type, (int) count);
        }
        return counts;
    }

    public void clear() {
        byType.values().forEach(Map::clear);
        ordered.clear();
    }

    public static String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
