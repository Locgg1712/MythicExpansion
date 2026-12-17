package dev.mythicexpansion.core.registry;

import java.util.List;
import java.util.Objects;

/**
 * Metadata describing a registered MythicExpansion component.
 */
public record ComponentDescriptor(
        ComponentType type,
        String canonicalName,
        List<String> aliases,
        String module,
        CompatibilityLevel compatibilityLevel,
        String description,
        String notes
) {
    public enum ComponentType {
        MECHANIC,
        CONDITION,
        TARGETER,
        PLACEHOLDER,
        AI_GOAL,
        GUI_COMMAND
    }

    public ComponentDescriptor {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(canonicalName, "canonicalName");
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
        Objects.requireNonNull(module, "module");
        Objects.requireNonNull(compatibilityLevel, "compatibilityLevel");
        description = description == null ? "" : description;
        notes = notes == null ? "" : notes;
    }
}
