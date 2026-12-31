package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("contract")
class PackInputTest {
    @Test
    void readsCurrentBindingFromBothExtensions() {
        for (String extension : new String[]{"yml", "yaml"}) {
            var path = Path.of("packs/regression-probe/MythicExpansion/weapons/probe." + extension);
            var registry = new WeaponRegistry(null, Logger.getAnonymousLogger());
            assertEquals(1, registry.loadFromFile(path, 350, 12));
            var weapon = registry.getById("Probe").orElseThrow();
            var binding = weapon.getBinding(WeaponTriggerType.LEFT_CLICK);
            assertEquals("Probe_Cleave", binding.resolveSkill("DEFAULT"), path.toString());
        }
    }
}
