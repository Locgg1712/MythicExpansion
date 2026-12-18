package dev.mythicexpansion.item;

import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.item.ItemAttributeEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests Math and Placeholder resolution in MythicItem Attributes (P-005 & P-006).
 */
class ItemAttributeEngineTest {

    private VariableResolver newResolver() {
        return new VariableResolver(
                ExpressionEngine.defaultEngine(),
                new VariableStore(),
                new PlaceholderApiBridge(false)
        );
    }

    @Test
    void parsesDynamicExpressionsAndSkipsStaticPlainNumbersUnderNativeAttributes() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new StringReader("""
                StormBlade:
                  Id: DIAMOND_SWORD
                  Attributes:
                    MainHand:
                      Damage: "8 + <item.droplevel|1> * 1.5"
                      Armor: 4.0
                      MovementSpeed: "0.02 * <caster.level|1> MULTIPLY"
                  MythicExpansion:
                    Attributes:
                      OffHand:
                        Health: "10 + floor(<drop.level|1> / 2)"
                        Luck: "2"
                """));

        List<ItemAttributeEngine.AttributeRule> rules = ItemAttributeEngine.parseRulesFromSection(
                yaml.getConfigurationSection("StormBlade")
        );

        // Native static Armor=4.0 is skipped; dynamic native Damage & MovementSpeed + explicit MythicExpansion Health & Luck are included
        assertEquals(4, rules.size());

        ItemAttributeEngine engine = new ItemAttributeEngine(newResolver());
        VariableContext ctx = VariableContext.builder()
                .casterVar("level", 10)
                .dropVar("level", 6)
                .itemVar("droplevel", 6)
                .build();

        List<ItemAttributeEngine.EvaluatedAttribute> evaluated = engine.evaluateRules(rules, ctx);
        assertEquals(4, evaluated.size());

        var damage = evaluated.stream().filter(e -> e.rule().attributeName().equals("Damage")).findFirst().orElseThrow();
        assertEquals(17.0, damage.value(), 1e-6);
        assertEquals(AttributeModifier.Operation.ADD_NUMBER, damage.rule().operation());

        var speed = evaluated.stream().filter(e -> e.rule().attributeName().equals("MovementSpeed")).findFirst().orElseThrow();
        assertEquals(0.20, speed.value(), 1e-6);
        assertEquals(AttributeModifier.Operation.MULTIPLY_SCALAR_1, speed.rule().operation());

        var health = evaluated.stream().filter(e -> e.rule().attributeName().equals("Health")).findFirst().orElseThrow();
        assertEquals(13.0, health.value(), 1e-6);

        var luck = evaluated.stream().filter(e -> e.rule().attributeName().equals("Luck")).findFirst().orElseThrow();
        assertEquals(2.0, luck.value(), 1e-6);
    }

    @Test
    void loadsFromYamlFileWithCacheAndHandlesLegacyItemLevelAlias(@TempDir Path tempDir) throws Exception {
        Path itemFile = tempDir.resolve("items.yml");
        Files.writeString(itemFile, """
                ScaledAxe:
                  Id: IRON_AXE
                  Attributes:
                    MainHand:
                      Damage: "5 + <item.level|1> * 2"
                """);

        ItemAttributeEngine engine = new ItemAttributeEngine(newResolver());
        List<ItemAttributeEngine.AttributeRule> rules1 = engine.loadRulesFromFile(itemFile.toFile(), "ScaledAxe");
        List<ItemAttributeEngine.AttributeRule> rules2 = engine.loadRulesFromFile(itemFile.toFile(), "ScaledAxe");
        assertEquals(1, rules1.size());
        assertEquals(rules1, rules2);

        VariableContext ctx = VariableContext.builder().itemVar("droplevel", 4).build();
        List<ItemAttributeEngine.EvaluatedAttribute> evaluated = engine.evaluateRules(rules1, ctx);
        assertEquals(13.0, evaluated.get(0).value(), 1e-6);

        assertEquals(EquipmentSlotGroup.MAINHAND, ItemAttributeEngine.resolveSlotGroup("MainHand"));
        assertEquals(EquipmentSlotGroup.FEET, ItemAttributeEngine.resolveSlotGroup("Boots"));
        assertEquals(EquipmentSlotGroup.ANY, ItemAttributeEngine.resolveSlotGroup("unknown"));
    }

    @Test
    void handlesMissingContextAndExtremeValuesSafely() {
        ItemAttributeEngine engine = new ItemAttributeEngine(newResolver());
        List<ItemAttributeEngine.AttributeRule> rules = List.of(
                new ItemAttributeEngine.AttributeRule("MainHand", "Damage", "10 / 0 + <missing.var|3>", AttributeModifier.Operation.ADD_NUMBER),
                new ItemAttributeEngine.AttributeRule("MainHand", "Armor", "9999999", AttributeModifier.Operation.ADD_NUMBER)
        );
        List<ItemAttributeEngine.EvaluatedAttribute> evaluated = engine.evaluateRules(rules, VariableContext.empty());
        assertEquals(2, evaluated.size());
        assertEquals(3.0, evaluated.get(0).value(), 1e-6);
        assertEquals(10_000.0, evaluated.get(1).value(), 1e-6);
    }
}
