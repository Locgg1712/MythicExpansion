package dev.mythicexpansion.menu;

import dev.mythicexpansion.modules.dialog.DialogDefinition;
import dev.mythicexpansion.modules.dialog.DialogEngine;
import dev.mythicexpansion.modules.menu.CustomMenuDefinition;
import dev.mythicexpansion.modules.menu.CustomMenuEngine;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CustomMenuAndDialogTest {

    @Test
    void parsesCustomMenuYamlAndClampsRowsAndAmounts() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("title", "<gold>Shop</gold>");
        yaml.set("rows", 9); // should clamp to 6
        yaml.set("fill.material", "BLACK_STAINED_GLASS_PANE");
        yaml.set("buttons.sword.slot", 10);
        yaml.set("buttons.sword.material", "diamond_sword");
        yaml.set("buttons.sword.amount", 99); // should clamp to 64
        yaml.set("buttons.sword.name", "<aqua>Excalibur</aqua>");
        yaml.set("buttons.sword.lore", java.util.List.of("Line 1", "Line 2"));
        yaml.set("buttons.sword.custom-model-data", 1001);
        yaml.set("buttons.sword.enchanted", true);
        yaml.set("buttons.sword.view-conditions", "isPlayer");
        yaml.set("buttons.sword.click-conditions", "health>10");
        yaml.set("buttons.sword.on-click-skill", "GiveSwordSkill");
        yaml.set("buttons.sword.on-right-click-skill", "InspectSwordSkill");
        yaml.set("buttons.sword.commands", java.util.List.of("console:say hi"));
        yaml.set("buttons.sword.close-on-click", true);

        CustomMenuDefinition def = CustomMenuEngine.parseMenuYaml("shop", yaml);
        assertEquals("shop", def.id());
        assertEquals(6, def.rows());
        assertEquals(54, def.size());
        assertEquals("BLACK_STAINED_GLASS_PANE", def.fillMaterial());
        assertTrue(def.buttons().containsKey(10));

        CustomMenuDefinition.MenuButton btn = def.buttons().get(10);
        assertEquals("DIAMOND_SWORD", btn.material());
        assertEquals(64, btn.amount());
        assertEquals(1001, btn.customModelData());
        assertTrue(btn.enchanted());
        assertEquals("isPlayer", btn.viewConditions());
        assertEquals("health>10", btn.clickConditions());
        assertEquals("GiveSwordSkill", btn.onClickSkill());
        assertEquals("InspectSwordSkill", btn.onRightClickSkill());
        assertEquals(java.util.List.of("console:say hi"), btn.commands());
        assertTrue(btn.closeOnClick());
    }

    @Test
    void loadsCustomMenusFromDirectoryAndCreatesStarterExample(@TempDir Path tempDir) throws IOException {
        Path menusDir = tempDir.resolve("menus");
        CustomMenuEngine engine = new CustomMenuEngine(null, null, null, null);
        int count = engine.loadFromDirectory(menusDir, true);
        assertEquals(1, count);
        assertTrue(engine.getMenu("example_menu").isPresent());
        int secondLoad = engine.loadFromDirectory(menusDir, false);
        assertEquals(1, secondLoad);
        assertTrue(engine.getMenu("example_menu").isPresent());
    }

    @Test
    void parsesDialogYamlWithInputsButtonsAndExitButton() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("type", "MULTI_ACTION");
        yaml.set("title", "<gold>Quest Board</gold>");
        yaml.set("external-title", "Quests");
        yaml.set("body", java.util.List.of("Pick your quest", "Earn rewards"));
        yaml.set("can-close-with-escape", false);
        yaml.set("pause", true);
        yaml.set("columns", 3);
        yaml.set("inputs.name.type", "TEXT");
        yaml.set("inputs.name.label", "Hero Name");
        yaml.set("inputs.name.initial", "Steve");
        yaml.set("inputs.hard.type", "BOOLEAN");
        yaml.set("inputs.hard.label", "Hardcore");
        yaml.set("inputs.hard.initial", "true");
        yaml.set("inputs.level.type", "NUMBER_RANGE");
        yaml.set("inputs.level.label", "Level");
        yaml.set("inputs.level.min", 1.0);
        yaml.set("inputs.level.max", 50.0);
        yaml.set("buttons.accept.label", "Accept");
        yaml.set("buttons.accept.tooltip", "Start quest");
        yaml.set("buttons.accept.width", 180);
        yaml.set("buttons.accept.on-click-skill", "StartQuest");
        yaml.set("exit-button.label", "Close");

        DialogDefinition def = DialogEngine.parseDialogYaml("quest_board", yaml);
        assertEquals("quest_board", def.id());
        assertEquals(DialogDefinition.DialogKind.MULTI_ACTION, def.kind());
        assertEquals("Quests", def.externalTitle());
        assertEquals(2, def.bodyLines().size());
        assertFalse(def.canCloseWithEscape());
        assertTrue(def.pause());
        assertEquals(3, def.columns());
        assertEquals(3, def.inputs().size());
        assertEquals(1, def.buttons().size());
        assertEquals("StartQuest", def.buttons().get(0).onClickSkill());
        assertNotNull(def.exitButton());
        assertEquals("Close", def.exitButton().label());
    }

    @Test
    void loadsStarterDialogExampleFromDirectory(@TempDir Path tempDir) {
        Path dialogsDir = tempDir.resolve("dialogs");
        DialogEngine engine = new DialogEngine(null, null, null, null);
        engine.loadFromDirectory(dialogsDir, true);
        int secondLoad = engine.loadFromDirectory(dialogsDir, false);
        assertEquals(1, secondLoad);
        assertTrue(engine.getDialog("example_dialog").isPresent());
        assertEquals(DialogDefinition.DialogKind.CONFIRMATION, engine.getDialog("example_dialog").get().kind());
    }
}
