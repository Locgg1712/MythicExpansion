package dev.mythicexpansion.v3;

import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.aura.MxAuraMechanic;
import dev.mythicexpansion.modules.command.CommandSkillDefinition;
import dev.mythicexpansion.modules.command.CommandSkillEngine;
import dev.mythicexpansion.modules.dialog.DialogDefinition;
import dev.mythicexpansion.modules.dialog.DialogEngine;
import dev.mythicexpansion.modules.dialog.MxDialogClickEvent;
import dev.mythicexpansion.modules.dialog.MxDialogOpenEvent;
import dev.mythicexpansion.modules.item.ItemAttributeEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.menu.CustomMenuDefinition;
import dev.mythicexpansion.modules.menu.CustomMenuEngine;
import dev.mythicexpansion.modules.scaling.MobScalingListener;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class V3DialogMenuAuraItemTest {

    @Test
    void dialogV3ParsesDialogListServerLinksBodyItemsAndOptions() {
        String raw = """
                id: hub_dialog
                type: DIALOG_LIST
                title: "Hub"
                body:
                  - "Choose a destination"
                body-items:
                  arena:
                    material: DIAMOND_SWORD
                    description: "Arena"
                    show-decorations: true
                dialogs:
                  - arena_dialog
                  - shop_dialog
                inputs:
                  mode:
                    type: SELECT
                    label: "Difficulty"
                    options:
                      - normal
                      - hard
                buttons:
                  go:
                    label: "Go"
                """;
        YamlConfiguration yaml = new YamlConfiguration();
        assertDoesNotThrow(() -> yaml.loadFromString(raw));
        DialogDefinition def = DialogEngine.parseDialogYaml("hub_dialog", yaml);
        assertEquals(DialogDefinition.DialogKind.DIALOG_LIST, def.kind());
        assertEquals(List.of("arena_dialog", "shop_dialog"), def.dialogListIds());
        assertEquals(1, def.bodyItems().size());
        assertEquals(1, def.inputs().size());
        assertEquals(2, def.inputs().get(0).options().size());

        MxDialogOpenEvent openEvent = new MxDialogOpenEvent(null, def);
        assertFalse(openEvent.isCancelled());
        openEvent.setCancelled(true);
        assertTrue(openEvent.isCancelled());
        assertEquals("hub_dialog", openEvent.getDialogId());

        MxDialogClickEvent clickEvent = new MxDialogClickEvent(null, "hub_dialog", "go", Map.of("mode", "hard"));
        assertEquals("hard", clickEvent.getInputs().get("mode"));
    }

    @Test
    void customMenuParsesRefreshIntervalAndConditionalLore() {
        String raw = """
                id: live_shop
                title: "Shop"
                rows: 3
                refresh-interval-ticks: 20
                buttons:
                  sword:
                    slot: 11
                    material: DIAMOND_SWORD
                    name: "Blade"
                    lore:
                      - "Static line"
                      - "?vip::VIP Discount Active"
                      - "?banned::Hidden Line"
                    lore-sections:
                      bonus:
                        condition: "vip"
                        lines:
                          - "Bonus Line"
                """;
        YamlConfiguration yaml = new YamlConfiguration();
        assertDoesNotThrow(() -> yaml.loadFromString(raw));
        CustomMenuDefinition def = CustomMenuEngine.parseMenuYaml("live_shop", yaml);
        assertEquals(20, def.refreshIntervalTicks());
        CustomMenuDefinition.MenuButton btn = def.buttons().get(11);
        assertNotNull(btn);

        List<String> resolved = CustomMenuEngine.resolveConditionalLore(
                btn.lore(), btn.conditionalLore(), cond -> "vip".equals(cond)
        );
        assertEquals(List.of("Static line", "VIP Discount Active", "Bonus Line"), resolved);
    }

    @Test
    void auraV3DeepRemovalStunFearAndHooksWork() {
        AuraEngine engine = new AuraEngine(null, null, null);
        UUID id = UUID.randomUUID();

        AuraEngine.AuraConfig parent = new AuraEngine.AuraConfig(
                "parent_aura", 200, 10, 1, 0,
                "", "", "", "", "", true, false, false,
                "", "", "", false,
                true, Set.of("STUN", "GLOW"), Map.of("ATTACK_DAMAGE", 5.0), "",
                "SkillBreak", "SkillPlace", "SkillInteract", "SkillLeft", "SkillChat", "SkillInput"
        );
        AuraEngine.AuraConfig child = new AuraEngine.AuraConfig(
                "child_aura", 200, 10, 1, 0,
                "", "", "", "", "", true, false, false,
                "", "", "", false,
                false, Set.of(), Map.of(), "parent_aura",
                "", "", "", "", "", ""
        );

        engine.applyAura(id, parent, null, null);
        engine.applyAura(id, child, null, null);

        assertTrue(engine.hasAura(id, "parent_aura"));
        assertTrue(engine.hasAura(id, "child_aura"));
        assertTrue(engine.isStunned(id));

        assertEquals(List.of("SkillBreak"), engine.onBlockBreak(id));
        assertEquals(List.of("SkillPlace"), engine.onBlockPlace(id));
        assertEquals(List.of("SkillInteract"), engine.onInteract(id));
        assertEquals(List.of("SkillLeft"), engine.onLeftClick(id));
        assertEquals(List.of("SkillChat"), engine.onChat(id, "hello"));
        assertEquals(List.of("SkillInput"), engine.onPlayerInput(id, "jump,forward"));

        assertTrue(engine.removeAura(id, "parent_aura", true));
        assertFalse(engine.hasAura(id, "parent_aura"));
        assertFalse(engine.hasAura(id, "child_aura"));
        assertFalse(engine.isStunned(id));

        assertEquals(Set.of("GLOW", "FLY", "STUN"), MxAuraMechanic.parseComponents("glow, fly; stun"));
        assertEquals(Map.of("ATTACK_DAMAGE", 3.5, "ARMOR", 2.0),
                MxAuraMechanic.parseStatModifiers("attack_damage:3.5, armor=2.0"));

        // Fear vector points away from threat
        Vector flee = AuraEngine.computeFearVelocity(
                new org.bukkit.Location(null, 5, 0, 0),
                new org.bukkit.Location(null, 0, 0, 0),
                0.5
        );
        assertTrue(flee.getX() > 0.0);
        assertEquals(0.0, flee.getZ(), 1e-6);
    }

    @Test
    void commandSkillResolvesConsoleSenderMode() {
        assertEquals(CommandSkillEngine.SenderMode.PLAYER, CommandSkillEngine.resolveSenderMode(true, true));
        assertEquals(CommandSkillEngine.SenderMode.PLAYER, CommandSkillEngine.resolveSenderMode(true, false));
        assertEquals(CommandSkillEngine.SenderMode.REJECTED_CONSOLE, CommandSkillEngine.resolveSenderMode(false, true));
        assertEquals(CommandSkillEngine.SenderMode.CONSOLE_ALLOWED, CommandSkillEngine.resolveSenderMode(false, false));

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("command", "mxconsole");
        yaml.set("skill", "GiveBuff");
        yaml.set("player-only", false);
        CommandSkillDefinition def = CommandSkillEngine.parseCommandYaml("mxconsole", yaml);
        assertFalse(def.playerOnly());
    }

    @Test
    void dynamicMobOptionsAndItemComponentExpressionsWork() {
        ExpressionEngine math = new ExpressionEngine(128, 256, 32, 0.0);
        assertEquals(1.5, MobScalingListener.evaluateDynamicOption(math, "1.0 + (level - 1) * 0.25", 3.0, 1.0, 1.0), 1e-6);
        assertEquals(2.0, MobScalingListener.evaluateDynamicOption(math, "", 3.0, 1.0, 2.0), 1e-6);

        VariableResolver resolver = new VariableResolver(math, new VariableStore(), null);
        ItemAttributeEngine itemEngine = new ItemAttributeEngine(resolver);
        VariableContext ctx = VariableContext.empty();
        assertEquals(12, itemEngine.evaluateComponentInt("10 + 2", ctx, 1, 99, 1));
        assertEquals(64, itemEngine.evaluateComponentInt("200", ctx, 1, 64, 1));
        assertEquals(7, itemEngine.evaluateComponentInt("invalid_expr(((", ctx, 1, 64, 7));

        YamlConfiguration itemYaml = new YamlConfiguration();
        itemYaml.set("TestSword.MythicExpansion.Components.CustomModelData", "100 + 5");
        itemYaml.set("TestSword.MythicExpansion.Components.MaxStackSize", "1");
        Map<String, String> rules = ItemAttributeEngine.parseComponentRulesFromSection(itemYaml.getConfigurationSection("TestSword"));
        assertEquals("100 + 5", rules.get("CustomModelData"));
        assertEquals("1", rules.get("MaxStackSize"));
    }
}
