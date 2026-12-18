package dev.mythicexpansion.core.registry;

import java.util.List;
import java.util.Objects;

/**
 * Metadata describing a registered MythicExpansion component for the central Compatibility Registry.
 */
public record ComponentDescriptor(
        ComponentType type,
        String canonicalName,
        List<String> aliases,
        String module,
        CompatibilityLevel compatibilityLevel,
        String description,
        String notes,
        String introducedIn,
        boolean requiresPremium,
        String minMinecraft,
        String maxMinecraft,
        List<String> platforms,
        ImplementationStatus status,
        List<String> tests
) {
    public enum ComponentType {
        MECHANIC,
        CONDITION,
        TARGETER,
        TRIGGER,
        PLACEHOLDER,
        AI_GOAL,
        DROP,
        ITEM_PROCESSOR,
        GUI_COMMAND
    }

    /**
     * Backwards-compatible constructor populating verified 5.14.0 / Paper 26.3 defaults.
     */
    public ComponentDescriptor(
            ComponentType type,
            String canonicalName,
            List<String> aliases,
            String module,
            CompatibilityLevel compatibilityLevel,
            String description,
            String notes
    ) {
        this(
                type,
                canonicalName,
                aliases,
                module,
                compatibilityLevel,
                description,
                notes,
                "5.14.0",
                true,
                "1.21.1",
                "26.3",
                List.of("paper"),
                compatibilityLevel == CompatibilityLevel.UNSUPPORTED
                        ? ImplementationStatus.MISSING
                        : (compatibilityLevel == CompatibilityLevel.PARTIAL
                                ? ImplementationStatus.PARTIAL
                                : ImplementationStatus.IMPLEMENTED),
                List.of()
        );
    }

    public ComponentDescriptor {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(canonicalName, "canonicalName");
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
        Objects.requireNonNull(module, "module");
        Objects.requireNonNull(compatibilityLevel, "compatibilityLevel");
        description = description == null ? "" : description;
        notes = notes == null ? "" : notes;
        introducedIn = (introducedIn == null || introducedIn.isBlank()) ? "5.14.0" : introducedIn.trim();
        minMinecraft = (minMinecraft == null || minMinecraft.isBlank()) ? "1.21.1" : minMinecraft.trim();
        maxMinecraft = (maxMinecraft == null || maxMinecraft.isBlank()) ? "26.3" : maxMinecraft.trim();
        platforms = (platforms == null || platforms.isEmpty()) ? List.of("paper") : List.copyOf(platforms);
        status = status != null ? status : ImplementationStatus.IMPLEMENTED;
        tests = tests == null ? List.of() : List.copyOf(tests);
    }
}
