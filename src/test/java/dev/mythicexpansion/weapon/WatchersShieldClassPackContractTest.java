package dev.mythicexpansion.weapon;

import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract test verifying The Watcher's Shield class pack loads cleanly into MythicExpansion's
 * {@link WeaponRegistry}, passes {@link PackValidatorEngine} with zero errors, and follows
 * MythicMobs 5.14.0 brace/targeter hygiene rules.
 */
class WatchersShieldClassPackContractTest {

    private static final Path PACK_DIR = Path.of("packs/watchers-shield");

    @Test
    void loadsWatchersShieldWithBothFormsAllSixTriggersAndItemsAdderIds() {
        WeaponRegistry registry = new WeaponRegistry(null, Logger.getLogger("WatchersShieldContractTest"));
        int loaded = registry.loadFromFile(
                PACK_DIR.resolve("MythicExpansion/weapons/watchers_shield.yml"),
                350L,
                20
        );
        assertEquals(2, loaded);

        WeaponDefinition main = registry.getById("WatchersShield").orElseThrow();
        assertEquals("NETHERITE_SWORD", main.fallbackMaterial());
        assertFalse(main.noCooldown());
        assertTrue(main.mythicItemIds().contains("WatchersShield"));
        assertTrue(main.itemsAdderIds().contains("watchers_shield:eldritch_gauntlet"));
        assertEquals("watchers_shield:eldritch_gauntlet", main.getItemModelForForm("WARDEN"));
        assertEquals("watchers_shield:eldritch_gauntlet_rift", main.getItemModelForForm("RIFT"));

        for (WeaponTriggerType trigger : WeaponTriggerType.values()) {
            assertNotNull(main.getBinding(trigger), "Missing trigger binding: " + trigger);
        }
        assertEquals("WS_Perihelion", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("WARDEN"));
        assertEquals("WS_RiftRipper_Thrust", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("RIFT"));
        assertEquals("WS_EldritchWard", main.getBinding(WeaponTriggerType.RIGHT_CLICK).resolveSkill("WARDEN"));
        assertEquals("WS_Singularity", main.getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK).resolveSkill("WARDEN"));
        assertEquals("WS_GazeOfTheLurker", main.getBinding(WeaponTriggerType.DOUBLE_SHIFT).resolveSkill("WARDEN"));
        assertEquals("WS_RiftRipper_Toggle", main.getBinding(WeaponTriggerType.HOLD_SHIFT).resolveSkill("WARDEN"));
        assertEquals("WS_Awakening", main.getBinding(WeaponTriggerType.SHIFT_RIGHT_CLICK).resolveSkill("WARDEN"));

        WeaponDefinition noCool = registry.getById("WatchersShield_NoCool").orElseThrow();
        assertTrue(noCool.noCooldown());
        assertTrue(noCool.itemsAdderIds().contains("watchers_shield:eldritch_gauntlet_nocool"));
    }

    @Test
    void validatesWatchersShieldPackWithZeroPackValidatorErrors() {
        PackValidatorEngine validator = new PackValidatorEngine();
        PackValidatorEngine.ValidationReport report = validator.validateDirectory(PACK_DIR);
        assertFalse(report.hasErrors(), "Unexpected PackValidatorEngine errors:\n"
                + String.join("\n", report.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));
        assertTrue(report.discoveredSkills().contains("WS_ShieldReturn_Resonance"));
        assertTrue(report.discoveredSkills().contains("WS_Perihelion"));
        assertTrue(report.discoveredSkills().contains("WS_EldritchWard"));
        assertTrue(report.discoveredSkills().contains("WS_Singularity"));
        assertTrue(report.discoveredSkills().contains("WS_GazeOfTheLurker"));
        assertTrue(report.discoveredSkills().contains("WS_RiftRipper_Toggle"));
        assertTrue(report.discoveredSkills().contains("WS_RiftRipper_Thrust"));
        assertTrue(report.discoveredSkills().contains("WS_Awakening"));
    }

    @Test
    void noWhitespaceInsideBracesAndNoAtTargetOnAoECallbacks() throws Exception {
        Path skillsFile = PACK_DIR.resolve("MythicMobs/Skills/WatchersShieldSkills.yml");
        assertTrue(Files.isRegularFile(skillsFile), "Missing WatchersShieldSkills.yml");
        Pattern bracePattern = Pattern.compile("\\{[^}]*\\}");
        List<String> wsViolations = new ArrayList<>();
        List<String> targetViolations = new ArrayList<>();
        List<String> lines = Files.readAllLines(skillsFile);
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (!trimmed.startsWith("- ")) {
                continue;
            }
            if (trimmed.contains("@target")) {
                targetViolations.add("L" + (i + 1) + ": " + trimmed);
            }
            Matcher matcher = bracePattern.matcher(trimmed);
            while (matcher.find()) {
                String block = matcher.group();
                if (block.chars().anyMatch(Character::isWhitespace)) {
                    wsViolations.add("L" + (i + 1) + ": " + block);
                }
            }
        }
        assertTrue(wsViolations.isEmpty(), "Whitespace inside {...} breaks MythicMobs 5.14.0: " + wsViolations);
        assertTrue(targetViolations.isEmpty(), "@target inside AoE callbacks drops targets: " + targetViolations);
    }
}
