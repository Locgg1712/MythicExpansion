package dev.mythicexpansion.weapon;

import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract test verifying the Soul Axe class pack loads cleanly into MythicExpansion's
 * {@link WeaponRegistry} and passes {@link PackValidatorEngine} with zero errors.
 */
class SoulAxeClassPackContractTest {

    private static final Path PACK_DIR = Path.of("packs/soul-axe");

    @Test
    void loadsSoulAxeWeaponYamlWithAllSixTriggersAndItemsAdderMappings() {
        WeaponRegistry registry = new WeaponRegistry(null, Logger.getLogger("SoulAxeContractTest"));
        int loaded = registry.loadFromFile(
                PACK_DIR.resolve("MythicExpansion/weapons/soul_axe.yml"),
                350L,
                12
        );
        assertEquals(2, loaded);

        WeaponDefinition main = registry.getById("SoulAxe").orElseThrow();
        assertEquals("NETHERITE_AXE", main.fallbackMaterial());
        assertFalse(main.noCooldown());
        assertTrue(main.mythicItemIds().contains("SoulAxe"));
        assertTrue(main.itemsAdderIds().contains("soul_axe:soul_axe"));
        assertEquals("soul_axe:soul_axe", main.getItemModelForForm("DEFAULT"));

        for (WeaponTriggerType trigger : WeaponTriggerType.values()) {
            assertNotNull(main.getBinding(trigger), "Missing trigger binding: " + trigger);
        }
        assertEquals("SoulAxe_SoulResonance_Prime", main.getBinding(WeaponTriggerType.HOLD_SHIFT).resolveSkill("DEFAULT"));
        assertEquals("SoulAxe_ReaperCleave", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("SoulAxe_GraveLeap", main.getBinding(WeaponTriggerType.RIGHT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("SoulAxe_SoulCrusher", main.getBinding(WeaponTriggerType.DOUBLE_SHIFT).resolveSkill("DEFAULT"));
        assertEquals("SoulAxe_WraithRush", main.getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("SoulAxe_DragonsRequiem", main.getBinding(WeaponTriggerType.SHIFT_RIGHT_CLICK).resolveSkill("DEFAULT"));

        WeaponDefinition noCool = registry.getById("SoulAxe_NoCool").orElseThrow();
        assertTrue(noCool.noCooldown());
        assertTrue(noCool.itemsAdderIds().contains("soul_axe:soul_axe_nocool"));
    }

    @Test
    void validatesSoulAxePackWithZeroPackValidatorErrors() {
        PackValidatorEngine validator = new PackValidatorEngine();
        PackValidatorEngine.ValidationReport report = validator.validateDirectory(PACK_DIR);
        assertFalse(report.hasErrors(), "Unexpected PackValidatorEngine errors:\n"
                + String.join("\n", report.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));
        assertTrue(report.discoveredSkills().contains("SoulAxe_SoulResonance_Burst"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_ReaperCleave_Step3"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_GraveLeap"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_SoulCrusher_ImpactTick"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_WraithRush_CleaveR"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_WraithRush_CleaveL"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_WraithRush_CleaveWide"));
        assertTrue(report.discoveredSkills().contains("SoulAxe_DragonsRequiem_ImpactHit"));
        assertTrue(report.discoveredWeapons().contains("soulaxe"));
        assertTrue(report.discoveredWeapons().contains("soulaxe_nocool"));
    }

    @Test
    void noWhitespaceInsideBracesInSoulAxeSkills() throws Exception {
        Path skillsFile = Path.of("packs/soul-axe/MythicMobs/Skills/SoulAxeSkills.yml");
        assertTrue(java.nio.file.Files.isRegularFile(skillsFile), "Missing SoulAxeSkills.yml");
        java.util.regex.Pattern bracePattern = java.util.regex.Pattern.compile("\\{[^}]*\\}");
        java.util.List<String> violations = new java.util.ArrayList<>();
        java.util.List<String> targetViolations = new java.util.ArrayList<>();
        java.util.List<String> lines = java.nio.file.Files.readAllLines(skillsFile);
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (!trimmed.startsWith("- ")) {
                continue;
            }
            if (trimmed.contains("@target")) {
                targetViolations.add("L" + (i + 1) + ": " + trimmed);
            }
            java.util.regex.Matcher matcher = bracePattern.matcher(trimmed);
            while (matcher.find()) {
                String block = matcher.group();
                if (block.chars().anyMatch(Character::isWhitespace)) {
                    violations.add("L" + (i + 1) + ": " + block);
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "MythicMobs 5.14.0 splits skill lines on whitespace even inside {...}/quotes; offending blocks: " + violations);
        assertTrue(targetViolations.isEmpty(),
                "AoE hit-callback sub-skills must omit @target so passed entity targets are inherited; offending lines: " + targetViolations);
    }
}
