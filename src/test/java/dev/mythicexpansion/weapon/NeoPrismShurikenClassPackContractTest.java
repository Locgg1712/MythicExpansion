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
 * Contract test verifying the Neo Prism Shuriken class pack loads cleanly into MythicExpansion's
 * {@link WeaponRegistry} (including passive Glitch Counter and all 6 active triggers), passes
 * {@link PackValidatorEngine} with zero errors, enforces MythicMobs 5.14.0 skill syntax rules,
 * and ships valid dual-format ZIPs, 4-layer OGG Vorbis audio, native light_emission, and
 * 20 TPS BetterModel animations.
 */
@Tag("contract")
class NeoPrismShurikenClassPackContractTest {

    private static final Path PACK_DIR = Path.of("packs/neo-prism-shuriken");

    @Test
    void loadsNeoPrismShurikenWeaponYamlWithPassiveAndAllSixTriggers() {
        WeaponRegistry registry = new WeaponRegistry(null, Logger.getLogger("NeoPrismShurikenContractTest"));
        int loaded = registry.loadFromFile(
                PACK_DIR.resolve("MythicExpansion/weapons/neo_prism_shuriken.yml"),
                350L,
                18
        );
        assertEquals(2, loaded);

        WeaponDefinition main = registry.getById("NeoPrismShuriken").orElseThrow();
        assertEquals("NETHERITE_SWORD", main.fallbackMaterial());
        assertFalse(main.noCooldown());
        assertTrue(main.mythicItemIds().contains("NeoPrismShuriken"));
        assertTrue(main.itemsAdderIds().contains("neo_prism_shuriken:neo_prism_shuriken"));
        assertEquals("neo_prism_shuriken:neo_prism_shuriken", main.getItemModelForForm("DEFAULT"));

        WeaponRegistry.Passive passive = registry.passive(main);
        assertNotNull(passive, "Missing passive Glitch Counter definition");
        assertEquals("nps_glitch_counter", passive.id());
        assertEquals("NPS_GlitchCounter_Passive", passive.skill());
        assertTrue(passive.durationTicks() >= 100);

        for (WeaponTriggerType trigger : WeaponTriggerType.values()) {
            assertNotNull(main.getBinding(trigger), "Missing trigger binding: " + trigger);
        }
        assertEquals("NPS_CyberRicochet", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("NPS_CyberTether", main.getBinding(WeaponTriggerType.RIGHT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("NPS_CyberVortexCross", main.getBinding(WeaponTriggerType.SHIFT_RIGHT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("NPS_SystemCollapse", main.getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK).resolveSkill("DEFAULT"));
        assertEquals("NPS_PlasmaUpdraft", main.getBinding(WeaponTriggerType.DOUBLE_SHIFT).resolveSkill("DEFAULT"));
        assertEquals("NPS_BinaryBarrage", main.getBinding(WeaponTriggerType.HOLD_SHIFT).resolveSkill("DEFAULT"));

        WeaponDefinition noCool = registry.getById("NeoPrismShuriken_NoCool").orElseThrow();
        assertTrue(noCool.noCooldown());
        assertTrue(noCool.itemsAdderIds().contains("neo_prism_shuriken:neo_prism_shuriken_nocool"));
        assertNotNull(registry.passive(noCool));
    }

    @Test
    void validatesNeoPrismShurikenPackWithZeroPackValidatorErrors() {
        PackValidatorEngine validator = new PackValidatorEngine();
        PackValidatorEngine.ValidationReport report = validator.validateDirectory(PACK_DIR);
        assertFalse(report.hasErrors(), "Unexpected PackValidatorEngine errors:\n"
                + String.join("\n", report.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));
        assertTrue(report.discoveredSkills().contains("NPS_GlitchCounter_Passive"));
        assertTrue(report.discoveredSkills().contains("NPS_GlitchCounter_BurstHit"));
        assertTrue(report.discoveredSkills().contains("NPS_CyberRicochet_FirstHit"));
        assertTrue(report.discoveredSkills().contains("NPS_CyberRicochet_BounceHit"));
        assertTrue(report.discoveredSkills().contains("NPS_CyberTether_Pulse"));
        assertTrue(report.discoveredSkills().contains("NPS_CyberVortexCross_Burst"));
        assertTrue(report.discoveredSkills().contains("NPS_SystemCollapse_OverloadHit"));
        assertTrue(report.discoveredSkills().contains("NPS_PlasmaUpdraft_WingsOn"));
        assertTrue(report.discoveredSkills().contains("NPS_BinaryBarrage_SlashHit"));
        assertTrue(report.discoveredWeapons().contains("neoprismshuriken"));
        assertTrue(report.discoveredWeapons().contains("neoprismshuriken_nocool"));
    }

    @Test
    void enforcesMythicMobs514WhitespaceAndTargeterRules() throws Exception {
        Path skillsFile = PACK_DIR.resolve("MythicMobs/Skills/NeoPrismShurikenSkills.yml");
        assertTrue(Files.isRegularFile(skillsFile), "Missing NeoPrismShurikenSkills.yml");
        Pattern bracePattern = Pattern.compile("\\{[^}]*\\}");
        List<String> whitespaceViolations = new ArrayList<>();
        List<String> targetViolations = new ArrayList<>();
        List<String> lines = Files.readAllLines(skillsFile, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (!trimmed.startsWith("- ")) {
                continue;
            }
            if (trimmed.contains("@target") && !trimmed.contains("@targetLocation")) {
                targetViolations.add("L" + (i + 1) + ": " + trimmed);
            }
            Matcher matcher = bracePattern.matcher(trimmed);
            while (matcher.find()) {
                String block = matcher.group();
                if (block.chars().anyMatch(Character::isWhitespace)) {
                    whitespaceViolations.add("L" + (i + 1) + ": " + block);
                }
            }
        }
        assertTrue(whitespaceViolations.isEmpty(),
                "MythicMobs 5.14.0 splits skill lines on whitespace inside {...}; offending blocks: " + whitespaceViolations);
        assertTrue(targetViolations.isEmpty(),
                "AoE/projectile hit-callback sub-skills must omit bare @target; offending lines: " + targetViolations);
    }

    @Test
    void resourcePackItemsAdderZipsLightEmissionAnd20TpsBbmodelsAreValid() throws Exception {
        String skills = Files.readString(PACK_DIR.resolve("MythicMobs/Skills/NeoPrismShurikenSkills.yml"), StandardCharsets.UTF_8);

        Set<String> usedSounds = new LinkedHashSet<>();
        Matcher soundMatcher = Pattern.compile("sound\\{(?:s|sound)=neo_prism_shuriken:([^;}]+)", Pattern.CASE_INSENSITIVE).matcher(skills);
        while (soundMatcher.find()) {
            usedSounds.add(soundMatcher.group(1));
        }
        assertEquals(22, usedSounds.size(), "Expected 22 distinct neo_prism_shuriken sound IDs, found: " + usedSounds);

        try (ZipFile rp = new ZipFile(PACK_DIR.resolve("resourcepack-final.zip").toFile())) {
            ZipEntry metaEntry = rp.getEntry("pack.mcmeta");
            assertNotNull(metaEntry, "pack.mcmeta missing at ZIP root");
            JsonObject packObj = JsonParser.parseString(new String(rp.getInputStream(metaEntry).readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("pack");
            assertEquals(46, packObj.get("pack_format").getAsInt());
            JsonArray minFmt = packObj.getAsJsonArray("min_format");
            JsonArray maxFmt = packObj.getAsJsonArray("max_format");
            assertTrue(minFmt.get(0).getAsInt() <= 46 && maxFmt.get(0).getAsInt() >= 98);

            ZipEntry modelEntry = rp.getEntry("assets/neo_prism_shuriken/models/item/neo_prism_shuriken.json");
            assertNotNull(modelEntry, "Weapon model JSON missing in resourcepack-final.zip");
            JsonObject modelJson = JsonParser.parseString(new String(rp.getInputStream(modelEntry).readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            int emissiveElements = 0;
            for (JsonElement el : modelJson.getAsJsonArray("elements")) {
                JsonObject obj = el.getAsJsonObject();
                if (obj.has("light_emission") && obj.get("light_emission").getAsInt() > 0) {
                    emissiveElements++;
                }
            }
            assertTrue(emissiveElements >= 20, "Expected light_emission on neon weapon elements, found: " + emissiveElements);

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
            assertTrue(count >= 28, "Expected config+models+textures+audio entries in ItemsAdder.zip, found: " + count);
            assertNotNull(ia.getEntry("contents/neo_prism_shuriken/resourcepack/assets/neo_prism_shuriken/models/item/neo_prism_shuriken.json"));
            verifySoundsInZip(ia, "contents/neo_prism_shuriken/resourcepack/assets/", usedSounds);
        }

        Set<String> pairs = new LinkedHashSet<>();
        Matcher modelAnimMatcher = Pattern.compile("(?:mxVfx|mxOrbital)\\{[^}]*model=([^;}]+)[^}]*anim=([^;}]+)").matcher(skills);
        while (modelAnimMatcher.find()) {
            String model = modelAnimMatcher.group(1);
            String anim = modelAnimMatcher.group(2);
            pairs.add(model + ":" + anim);
            Path bbPath = PACK_DIR.resolve("BetterModel/models").resolve(model + ".bbmodel");
            assertTrue(Files.isRegularFile(bbPath), "Missing bbmodel: " + bbPath);
            JsonObject bb = JsonParser.parseString(Files.readString(bbPath, StandardCharsets.UTF_8)).getAsJsonObject();
            Set<String> animNames = new LinkedHashSet<>();
            for (JsonElement a : bb.getAsJsonArray("animations")) {
                JsonObject animObj = a.getAsJsonObject();
                animNames.add(animObj.get("name").getAsString());
                JsonObject animators = animObj.getAsJsonObject("animators");
                for (Map.Entry<String, JsonElement> entry : animators.entrySet()) {
                    for (JsonElement kf : entry.getValue().getAsJsonObject().getAsJsonArray("keyframes")) {
                        double t = kf.getAsJsonObject().get("time").getAsDouble();
                        double ticks = t * 20.0;
                        assertTrue(Math.abs(ticks - Math.round(ticks)) < 1e-4,
                                "Keyframe off 20 TPS grid in " + model + ":" + animObj.get("name").getAsString() + " t=" + t);
                    }
                }
            }
            assertTrue(animNames.contains(anim), "Missing anim " + anim + " in " + model + ".bbmodel (has " + animNames + ")");
        }
        assertTrue(pairs.size() >= 11, "Expected >= 11 distinct BetterModel (model, anim) pairs, found: " + pairs);
    }

    private static void verifySoundsInZip(ZipFile zip, String prefix, Set<String> usedSounds) throws Exception {
        ZipEntry soundsEntry = zip.getEntry(prefix + "neo_prism_shuriken/sounds.json");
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
