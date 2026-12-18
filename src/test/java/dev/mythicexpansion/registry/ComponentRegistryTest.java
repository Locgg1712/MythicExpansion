package dev.mythicexpansion.registry;

import dev.mythicexpansion.core.registry.CompatibilityLevel;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class ComponentRegistryTest {

    @Test
    void preventsReservedOfficialAndDuplicateCollisions() {
        ComponentRegistry registry = new ComponentRegistry(Logger.getAnonymousLogger());

        ComponentDescriptor reserved = new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC,
                "damage",
                List.of(),
                "damage-engine",
                CompatibilityLevel.HIGH,
                "Should fail",
                ""
        );
        assertThrows(IllegalArgumentException.class, () -> registry.register(reserved));

        ComponentDescriptor ok = new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC,
                "mxDamage",
                List.of("mxElemDamage", "damage"),
                "damage-engine",
                CompatibilityLevel.HIGH,
                "Elemental damage",
                ""
        );
        registry.register(ok);
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxdamage").isPresent());
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxelemdamage").isPresent());
        // Reserved alias 'damage' was safely skipped
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "damage").isEmpty());

        // Duplicate canonical registration rejected
        assertThrows(IllegalStateException.class, () -> registry.register(ok));

        String yaml = registry.toYamlString();
        assertTrue(yaml.contains("baseline: \"5.14.0\""));
        assertTrue(yaml.contains("id: \"mxDamage\""));
        assertTrue(yaml.contains("introducedIn: \"5.14.0\""));
        assertTrue(yaml.contains("requiresPremium: true"));
        assertTrue(yaml.contains("status: implemented"));
        assertEquals(1, registry.findByModule("damage-engine").size());
    }
}
