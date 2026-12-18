package dev.mythicexpansion.gui;

import dev.mythicexpansion.modules.gui.SafeYamlPersistence;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SafeYamlPersistenceTest {

    @Test
    void createsBackupPreservesUnknownFieldsAndValidatesInput(@TempDir Path tempDir) throws Exception {
        Path mobsFile = tempDir.resolve("Bosses.yml");
        Files.writeString(mobsFile, """
                StormLord:
                  Type: WITHER_SKELETON
                  Display: '&bStorm Lord'
                  Health: 300
                  CustomUnknownSection:
                    NestedFlag: true
                    ListData:
                      - keep-me
                SiblingMob:
                  Type: ZOMBIE
                  Health: 50
                """);

        Path backupDir = tempDir.resolve("backups");
        SafeYamlPersistence persistence = new SafeYamlPersistence(backupDir, 2);

        // Invalid health rejected without modifying file
        var bad = persistence.updateMobProperties(mobsFile.toFile(), "StormLord", Map.of("Health", -10));
        assertFalse(bad.success());

        // Valid update writes backup and preserves unknown & sibling sections
        var ok = persistence.updateMobProperties(mobsFile.toFile(), "StormLord", Map.of(
                "Health", 450.0,
                "Display", "&cAwakened Storm Lord"
        ));
        assertTrue(ok.success(), ok.message());
        assertNotNull(ok.backupFile());
        assertTrue(Files.isRegularFile(ok.backupFile()));

        YamlConfiguration reloaded = YamlConfiguration.loadConfiguration(mobsFile.toFile());
        assertEquals(450.0, reloaded.getDouble("StormLord.Health"), 1e-9);
        assertEquals("&cAwakened Storm Lord", reloaded.getString("StormLord.Display"));
        assertTrue(reloaded.getBoolean("StormLord.CustomUnknownSection.NestedFlag"));
        assertEquals(List.of("keep-me"), reloaded.getStringList("StormLord.CustomUnknownSection.ListData"));
        assertEquals(50.0, reloaded.getDouble("SiblingMob.Health"), 1e-9);

        // Verify backup pruning cap (maxBackupsPerFile = 2)
        for (int i = 0; i < 4; i++) {
            Thread.sleep(5);
            assertTrue(persistence.updateMobProperties(mobsFile.toFile(), "StormLord", Map.of("Armor", (double) i)).success());
        }
        try (var stream = Files.list(backupDir)) {
            assertTrue(stream.count() <= 2);
        }
    }

    @Test
    void updatesItemLoreEnchantmentsAndValidatesMaterial(@TempDir Path tempDir) throws Exception {
        File itemsFile = tempDir.resolve("Items.yml").toFile();
        Files.writeString(itemsFile.toPath(), """
                TempestBlade:
                  Id: DIAMOND_SWORD
                  Display: '&bTempest Blade'
                  Lore:
                    - '&7Old line'
                  CustomTag: preserved
                """);

        SafeYamlPersistence persistence = new SafeYamlPersistence(
                tempDir.resolve("backups"),
                5,
                mat -> List.of("DIAMOND_SWORD", "NETHERITE_SWORD").contains(mat.toUpperCase())
        );

        var invalidMat = persistence.updateItemProperties(itemsFile, "TempestBlade", Map.of("Id", "NOT_A_REAL_MATERIAL"));
        assertFalse(invalidMat.success());

        var saved = persistence.updateItemProperties(itemsFile, "TempestBlade", Map.of(
                "Id", "NETHERITE_SWORD",
                "Lore", List.of("&7Line 1", "&9Line 2"),
                "Enchantments", List.of("SHARPNESS:5", "UNBREAKING:3")
        ));
        assertTrue(saved.success(), saved.message());

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(itemsFile);
        assertEquals("NETHERITE_SWORD", yaml.getString("TempestBlade.Id"));
        assertEquals(List.of("&7Line 1", "&9Line 2"), yaml.getStringList("TempestBlade.Lore"));
        assertEquals(List.of("SHARPNESS:5", "UNBREAKING:3"), yaml.getStringList("TempestBlade.Enchantments"));
        assertEquals("preserved", yaml.getString("TempestBlade.CustomTag"));

        // Per-line lore update & removal
        assertTrue(persistence.updateLoreLine(itemsFile, "TempestBlade", 1, "&bUpdated Line 2").success());
        assertFalse(persistence.updateLoreLine(itemsFile, "TempestBlade", 99, "bad").success());
        assertTrue(persistence.removeLoreLine(itemsFile, "TempestBlade", 0).success());

        // Enchantment upsert replaces existing level instead of duplicating, and rejects bad syntax
        assertFalse(persistence.upsertEnchantment(itemsFile, "TempestBlade", "BADFORMAT").success());
        assertFalse(persistence.upsertEnchantment(itemsFile, "TempestBlade", "SHARPNESS:0").success());
        assertTrue(persistence.upsertEnchantment(itemsFile, "TempestBlade", "sharpness:7").success());
        assertTrue(persistence.upsertEnchantment(itemsFile, "TempestBlade", "looting:3").success());
        assertTrue(persistence.removeEnchantment(itemsFile, "TempestBlade", "UNBREAKING").success());

        // Multi-slot attributes validation
        assertFalse(persistence.updateItemProperties(itemsFile, "TempestBlade", Map.of("Attributes.Chest.Armor", Double.NaN)).success());
        assertTrue(persistence.updateItemProperties(itemsFile, "TempestBlade", Map.of("Attributes.Chest.Armor", 8.0)).success());

        YamlConfiguration after = YamlConfiguration.loadConfiguration(itemsFile);
        assertEquals(List.of("&bUpdated Line 2"), after.getStringList("TempestBlade.Lore"));
        assertEquals(List.of("SHARPNESS:7", "LOOTING:3"), after.getStringList("TempestBlade.Enchantments"));
        assertEquals(8.0, after.getDouble("TempestBlade.Attributes.Chest.Armor"), 1e-9);
        assertEquals("preserved", after.getString("TempestBlade.CustomTag"));
    }

    @Test
    void validatesExpandedMobOptions(@TempDir Path tempDir) throws Exception {
        File mobsFile = tempDir.resolve("OptionsMob.yml").toFile();
        Files.writeString(mobsFile.toPath(), """
                GuardMob:
                  Type: ZOMBIE
                  Health: 100
                """);
        SafeYamlPersistence persistence = new SafeYamlPersistence(tempDir.resolve("backups"), 5);

        assertFalse(persistence.updateMobProperties(mobsFile, "GuardMob", Map.of("Options.MovementSpeed", 0.0)).success());
        assertFalse(persistence.updateMobProperties(mobsFile, "GuardMob", Map.of("Options.MovementSpeed", 9.0)).success());
        assertTrue(persistence.updateMobProperties(mobsFile, "GuardMob", Map.of(
                "Faction", "Defenders",
                "Options.MovementSpeed", 0.35,
                "Options.AlwaysShowName", true
        )).success());

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(mobsFile);
        assertEquals("Defenders", yaml.getString("GuardMob.Faction"));
        assertEquals(0.35, yaml.getDouble("GuardMob.Options.MovementSpeed"), 1e-9);
        assertTrue(yaml.getBoolean("GuardMob.Options.AlwaysShowName"));
    }

    @Test
    void validatesSpawnerEditorFields() {
        assertNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("MobType", "StormLord"));
        assertNotNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("MobType", "  "));

        assertNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("MobLevel", 5));
        assertNotNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("MobLevel", 0));

        assertNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("Chance", 0.5));
        assertNotNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("Chance", 1.5));

        assertNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("Cooldown", 30));
        assertNotNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("Cooldown", -5));

        assertNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("UseWorldScaling", true));
        assertNotNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("UseWorldScaling", "yes"));

        // Unsupported spawner fields rejected explicitly
        assertNotNull(dev.mythicexpansion.modules.gui.SpawnerValidator.validateField("NonExistentField", 1));
    }
}
