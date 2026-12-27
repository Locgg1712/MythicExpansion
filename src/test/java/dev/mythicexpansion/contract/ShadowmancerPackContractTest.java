package dev.mythicexpansion.contract;

import com.google.gson.JsonParser;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static dev.mythicexpansion.modules.weapon.WeaponTriggerType.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class ShadowmancerPackContractTest {

    private static final Path PACK = Path.of("packs/shadowmancer");
    private static final Path WEAPONS = PACK.resolve("MythicExpansion/weapons");
    private static final Path SKILLS_FILE = PACK.resolve("MythicMobs/Skills/ShadowmancerSkills.yml");
    private static final List<String> FORMS = List.of("NORMAL", "MARKED", "DRAGON");
    private static final List<WeaponTriggerType> TRIGGERS = List.of(
            LEFT_CLICK, RIGHT_CLICK, DOUBLE_SHIFT, SHIFT_RIGHT_CLICK, HOLD_SHIFT, SHIFT_LEFT_CLICK
    );

    private static final List<String> ALL_MODELS = List.of(
            "orb_of_shadowmancer",
            "shiny_orb_of_shadowmancer",
            "shadow_spirit_fx",
            "shadow_burst_fx",
            "shadow_teleport_fx",
            "shadow_print_fx",
            "shadow_knight_fx",
            "shadow_archer_fx",
            "shadow_arrow_fx",
            "shadow_wave_fx",
            "shadow_blade_fx",
            "shadow_dragon_fx"
    );

    private static final List<String> FX_MODELS = List.of(
            "shadow_spirit_fx",
            "shadow_burst_fx",
            "shadow_teleport_fx",
            "shadow_print_fx",
            "shadow_knight_fx",
            "shadow_archer_fx",
            "shadow_arrow_fx",
            "shadow_wave_fx",
            "shadow_blade_fx",
            "shadow_dragon_fx"
    );

    private static final List<String> SKILL_ICONS = List.of(
            "icon_dark_monarch",
            "icon_shadow_burst",
            "icon_shadow_teleport",
            "icon_shadow_knight",
            "icon_shadow_archer",
            "icon_blades_of_shadow",
            "icon_shadow_dragon"
    );

    private static final List<String> SFX_NAMES = List.of(
            "dark_monarch_hum",
            "dark_monarch_curse",
            "shadow_burst_cast",
            "shadow_burst_impact",
            "shadow_teleport_blink",
            "shadow_teleport_recall",
            "shadow_knight_summon",
            "shadow_knight_slash",
            "shadow_knight_spin",
            "shadow_archer_shoot",
            "shadow_wave_slow",
            "shadow_blade_strike",
            "shadow_dragon_roar_breath"
    );

    private static PackValidatorEngine validator() {
        var vars = new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
        return new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(vars));
    }

    @Test
    void packValidatorReportsZeroErrorsAndZeroWarnings() {
        var report = validator().validateDirectory(PACK);
        assertTrue(report.errors().isEmpty(), () -> "Shadowmancer pack errors: " + report.errors());
        assertTrue(report.warnings().isEmpty(), () -> "Shadowmancer pack warnings: " + report.warnings());
        assertTrue(report.filesScanned() >= 4, "Expected at least 4 YAML files scanned, got " + report.filesScanned());
    }

    @Test
    void weaponRegistryLoadsAllThreeOrbsWithThreeFormsAndSixTriggers() throws Exception {
        var registry = new WeaponRegistry(null, null);
        assertEquals(3, registry.loadFromDirectory(WEAPONS, 350, 18));
        assertTrue(registry.lastLoadError().isEmpty(), () -> "Unexpected load error: " + registry.lastLoadError());

        var skillsYaml = new YamlConfiguration();
        skillsYaml.load(SKILLS_FILE.toFile());

        for (String id : List.of("OrbOfShadowmancer", "ShinyOrbOfShadowmancer", "OrbOfShadowmancer_NoCool")) {
            var weapon = registry.getById(id).orElseThrow(() -> new AssertionError("Missing weapon " + id));
            assertEquals(FORMS, weapon.forms(), "Forms mismatch for " + id);
            assertEquals("NORMAL", weapon.defaultForm(), "Default form mismatch for " + id);
            for (WeaponTriggerType trigger : TRIGGERS) {
                var binding = weapon.getBinding(trigger);
                assertNotNull(binding, "Missing trigger " + trigger + " on " + id);
                for (String form : FORMS) {
                    String skillName = binding.resolveSkill(form);
                    assertNotNull(skillName, "Null skill for " + id + " " + trigger + " " + form);
                    assertFalse(
                            skillsYaml.getStringList(skillName + ".Skills").isEmpty(),
                            "Missing skill body for " + skillName + " (from " + id + " " + trigger + " " + form + ")"
                    );
                    if (weapon.noCooldown()) {
                        assertEquals(0.0, binding.resolveCooldown(form), 1e-6);
                    }
                }
            }
        }

        // Order-independent ItemsAdder ID isolation
        var normal = registry.getById("OrbOfShadowmancer").orElseThrow();
        var shiny = registry.getById("ShinyOrbOfShadowmancer").orElseThrow();
        var debug = registry.getById("OrbOfShadowmancer_NoCool").orElseThrow();
        assertSame(normal, registry.resolveByItemsAdderId("shadowmancer:orb_of_shadowmancer").orElseThrow());
        assertSame(shiny, registry.resolveByItemsAdderId("shadowmancer:shiny_orb_of_shadowmancer").orElseThrow());
        assertSame(debug, registry.resolveByItemsAdderId("shadowmancer:orb_of_shadowmancer_nocool").orElseThrow());
    }

    @Test
    void allModelsIconsAudioAndDualPackMetadataExistAndParseCleanly() throws Exception {
        for (String model : ALL_MODELS) {
            Path bb = PACK.resolve("models/" + model + ".bbmodel");
            assertTrue(Files.isRegularFile(bb), "Missing model " + bb);
            var json = JsonParser.parseString(Files.readString(bb)).getAsJsonObject();
            assertTrue(json.has("elements") && json.getAsJsonArray("elements").size() > 0, "Empty elements in " + bb);
        }
        for (String fx : FX_MODELS) {
            Path bm = PACK.resolve("BetterModel/models/" + fx + ".bbmodel");
            assertTrue(Files.isRegularFile(bm), "Missing BetterModel copy " + bm);
            assertTrue(Files.size(bm) > 100, "Empty BetterModel file " + bm);
        }

        Path rpNs = PACK.resolve("resourcepack/assets/shadowmancer");
        Path iaNs = PACK.resolve("ItemsAdder/contents/shadowmancer/resourcepack/assets/shadowmancer");

        for (String icon : SKILL_ICONS) {
            assertTrue(Files.isRegularFile(rpNs.resolve("textures/item/icons/" + icon + ".png")), "Missing RP icon " + icon);
            assertTrue(Files.isRegularFile(iaNs.resolve("textures/item/icons/" + icon + ".png")), "Missing IA icon " + icon);
        }
        for (String sfx : SFX_NAMES) {
            Path rpOgg = rpNs.resolve("sounds/" + sfx + ".ogg");
            Path iaOgg = iaNs.resolve("sounds/" + sfx + ".ogg");
            assertTrue(Files.isRegularFile(rpOgg) && Files.size(rpOgg) > 100, "Missing/empty RP SFX " + sfx);
            assertTrue(Files.isRegularFile(iaOgg) && Files.size(iaOgg) > 100, "Missing/empty IA SFX " + sfx);
        }

        var soundsJson = JsonParser.parseString(Files.readString(rpNs.resolve("sounds.json"))).getAsJsonObject();
        assertEquals(SFX_NAMES.size(), soundsJson.size(), "sounds.json entry count mismatch");
        assertTrue(Files.isRegularFile(iaNs.resolve("sounds.json")));

        var mcmeta = JsonParser.parseString(Files.readString(PACK.resolve("resourcepack/pack.mcmeta"))).getAsJsonObject();
        assertEquals(46, mcmeta.getAsJsonObject("pack").get("pack_format").getAsInt());

        for (String weaponModel : List.of("orb_of_shadowmancer", "shiny_orb_of_shadowmancer")) {
            var itemDef = JsonParser.parseString(Files.readString(rpNs.resolve("items/" + weaponModel + ".json"))).getAsJsonObject();
            assertTrue(itemDef.has("model"));
            var modelJson = JsonParser.parseString(Files.readString(rpNs.resolve("models/item/" + weaponModel + ".json"))).getAsJsonObject();
            assertTrue(modelJson.getAsJsonArray("elements").size() > 0);
            assertTrue(Files.isRegularFile(iaNs.resolve("models/item/" + weaponModel + ".json")));
        }

        var iaCfg = new YamlConfiguration();
        iaCfg.load(PACK.resolve("ItemsAdder/contents/shadowmancer/configs/shadowmancer.yml").toFile());
        assertEquals("shadowmancer", iaCfg.getString("info.namespace"));
        assertNotNull(iaCfg.getConfigurationSection("items.orb_of_shadowmancer"));
        assertNotNull(iaCfg.getConfigurationSection("items.shiny_orb_of_shadowmancer"));
        assertNotNull(iaCfg.getConfigurationSection("items.orb_of_shadowmancer_nocool"));

        assertTrue(Files.isRegularFile(PACK.resolve("QA_REPORT.md")));
        assertTrue(Files.isRegularFile(PACK.resolve("README.md")));
    }
}
