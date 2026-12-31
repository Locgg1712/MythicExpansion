package dev.mythicexpansion.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract test verifying the Soul Axe class pack loads cleanly into MythicExpansion's
 * {@link WeaponRegistry}, passes {@link PackValidatorEngine} with zero errors, and ships
 * valid ZIP audio, dual-version {@code pack.mcmeta}, and matching BetterModel animations.
 */
@Tag("contract")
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
        Path skillsFile = PACK_DIR.resolve("MythicMobs/Skills/SoulAxeSkills.yml");
        assertTrue(Files.isRegularFile(skillsFile), "Missing SoulAxeSkills.yml");
        Pattern bracePattern = Pattern.compile("\\{[^}]*\\}");
        List<String> violations = new ArrayList<>();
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
                    violations.add("L" + (i + 1) + ": " + block);
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "MythicMobs 5.14.0 splits skill lines on whitespace even inside {...}/quotes; offending blocks: " + violations);
        assertTrue(targetViolations.isEmpty(),
                "AoE hit-callback sub-skills must omit @target so passed entity targets are inherited; offending lines: " + targetViolations);
    }

    @Test
    void resourcePackAndItemsAdderZipsAndBbmodelPairsAreValid() throws Exception {
        String skills = Files.readString(PACK_DIR.resolve("MythicMobs/Skills/SoulAxeSkills.yml"), StandardCharsets.UTF_8);
        // Key combat values aligned with README / KHAC_PHUC
        assertTrue(skills.contains("mxVelocity{mode=AWAY;x=0.65;y=0.28}"));
        assertTrue(skills.contains("mxVelocity{mode=AWAY;x=0.85;y=0.45}"));
        assertTrue(skills.contains("params=\"hit=1\""));
        assertTrue(skills.contains("params=\"hit=2\""));
        assertTrue(skills.contains("params=\"hit=3\""));
        assertTrue(skills.contains("forward=1.15;"));

        Set<String> usedSounds = new LinkedHashSet<>();
        Matcher soundMatcher = Pattern.compile("sound\\{(?:s|sound)=soul_axe:([^;}]+)", Pattern.CASE_INSENSITIVE).matcher(skills);
        while (soundMatcher.find()) {
            usedSounds.add(soundMatcher.group(1));
        }
        assertEquals(23, usedSounds.size(), "Expected 23 distinct soul_axe sound IDs, found: " + usedSounds);

        try (ZipFile rp = new ZipFile(PACK_DIR.resolve("resourcepack-final.zip").toFile())) {
            ZipEntry metaEntry = rp.getEntry("pack.mcmeta");
            assertNotNull(metaEntry, "pack.mcmeta missing at ZIP root");
            JsonObject packObj = JsonParser.parseString(new String(rp.getInputStream(metaEntry).readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("pack");
            assertEquals(46, packObj.get("pack_format").getAsInt());
            JsonArray minFmt = packObj.getAsJsonArray("min_format");
            JsonArray maxFmt = packObj.getAsJsonArray("max_format");
            assertTrue(minFmt.get(0).getAsInt() <= 46 && maxFmt.get(0).getAsInt() >= 98);
            verifySoundsInZip(rp, "assets/", usedSounds);
        }

        try (ZipFile ia = new ZipFile(PACK_DIR.resolve("ItemsAdder.zip").toFile())) {
            var entries = ia.entries();
            int count = 0;
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                assertTrue(name.startsWith("contents/"), "ItemsAdder entry must start with contents/: " + name);
                assertFalse(name.startsWith("contents/contents/"), "Double contents/ nesting detected: " + name);
                count++;
            }
            assertTrue(count >= 35, "Expected audio+model+texture entries in ItemsAdder.zip, found: " + count);
            verifySoundsInZip(ia, "contents/soul_axe/resourcepack/assets/", usedSounds);
        }

        Set<String> pairs = new LinkedHashSet<>();
        Matcher vfxMatcher = Pattern.compile("mxVfx\\{[^}]*model=([^;}]+)[^}]*anim=([^;}]+)").matcher(skills);
        while (vfxMatcher.find()) {
            String model = vfxMatcher.group(1);
            String anim = vfxMatcher.group(2);
            pairs.add(model + ":" + anim);
            Path bbPath = PACK_DIR.resolve("BetterModel/models").resolve(model + ".bbmodel");
            assertTrue(Files.isRegularFile(bbPath), "Missing bbmodel: " + bbPath);
            JsonObject bb = JsonParser.parseString(Files.readString(bbPath, StandardCharsets.UTF_8)).getAsJsonObject();
            Set<String> animNames = new LinkedHashSet<>();
            for (JsonElement a : bb.getAsJsonArray("animations")) {
                animNames.add(a.getAsJsonObject().get("name").getAsString());
            }
            assertTrue(animNames.contains(anim), "Missing anim " + anim + " in " + model + ".bbmodel (has " + animNames + ")");
        }
        assertEquals(11, pairs.size(), "Expected 11 distinct BetterModel (model, anim) pairs, found: " + pairs);
    }

    private static void verifySoundsInZip(ZipFile zip, String prefix, Set<String> usedSounds) throws Exception {
        ZipEntry soundsEntry = zip.getEntry(prefix + "soul_axe/sounds.json");
        assertNotNull(soundsEntry, "Missing sounds.json at " + prefix);
        JsonObject events = JsonParser.parseString(new String(zip.getInputStream(soundsEntry).readAllBytes(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (String id : usedSounds) {
            assertTrue(events.has(id), "Sound ID missing in sounds.json: " + id);
        }
        for (Map.Entry<String, JsonElement> e : events.entrySet()) {
            JsonArray arr = e.getValue().getAsJsonObject().getAsJsonArray("sounds");
            for (JsonElement s : arr) {
                String key = s.isJsonPrimitive() ? s.getAsString() : s.getAsJsonObject().get("name").getAsString();
                String[] parts = key.split(":", 2);
                ZipEntry ogg = zip.getEntry(prefix + parts[0] + "/sounds/" + parts[1] + ".ogg");
                assertNotNull(ogg, "Missing OGG file for sound " + key + " under " + prefix);
                byte[] header = zip.getInputStream(ogg).readNBytes(4);
                assertEquals("OggS", new String(header, StandardCharsets.US_ASCII), "Invalid OGG header: " + key);
            }
        }
    }
}
