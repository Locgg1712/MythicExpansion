package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class RaikouPackContractTest {
    private static final Path PACK = Path.of("packs/raikou");
    private static final Path WEAPONS_YML = PACK.resolve("MythicExpansion/weapons/raikou.yml");
    private static final Path SKILLS_YML = PACK.resolve("MythicMobs/Skills/RaikouSkills.yml");
    private static final Path BM_DIR = PACK.resolve("BetterModel/models");
    private static final Path RP_DIR = PACK.resolve("resourcepack");
    private static final Path DIST_DIR = PACK.resolve("dist");

    @Test
    void weaponRegistryLoadsAllThreeRaikouVariantsWithDualStance() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(WEAPONS_YML.toFile());
        WeaponRegistry registry = new WeaponRegistry(null, null);
        assertEquals(3, registry.loadFromConfiguration(yaml, 350, 20));

        for (String id : List.of("RaikouOdachi", "RaikouOdachi_NoCool", "RaikouOdachi_ReducedVfx")) {
            WeaponDefinition def = registry.getById(id).orElseThrow(() -> new AssertionError("Missing weapon " + id));
            assertEquals(List.of("BASE", "GALAXY"), def.forms(), id);
            assertEquals("raikou_stance", def.formVariable(), id);
            assertEquals("raikou:raikou_odachi", def.formItemModels().get("BASE"), id);
            assertEquals("raikou:raikou_odachi_galaxy", def.formItemModels().get("GALAXY"), id);
            for (WeaponTriggerType trig : WeaponTriggerType.values()) {
                assertNotNull(def.getBinding(trig), id + " missing trigger " + trig);
            }
        }
        assertTrue(registry.getById("RaikouOdachi_NoCool").orElseThrow().noCooldown());
        WeaponDefinition main = registry.getById("RaikouOdachi").orElseThrow();
        assertEquals("Raikou_Slash_Base", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("BASE"));
        assertEquals("Raikou_GalaxySlash", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("GALAXY"));
        assertEquals("Raikou_TenkaiRaijinDown", main.getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK).resolveSkill("BASE"));
        assertEquals("Raikou_TenkaiRaijin_Galaxy", main.getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK).resolveSkill("GALAXY"));
    }

    @Test
    void everyMxVfxReferenceResolvesToRealBetterModelAndClip() throws Exception {
        String text = Files.readString(SKILLS_YML);
        Pattern pat = Pattern.compile("mxVfx\\{[^}]*model=([^;}\\s]+)[^}]*anim=([^;}\\s]+)");
        Matcher m = pat.matcher(text);
        int count = 0;
        while (m.find()) {
            count++;
            String model = m.group(1);
            String anim = m.group(2);
            Path bb = BM_DIR.resolve(model + ".bbmodel");
            assertTrue(Files.isRegularFile(bb), "Missing BetterModel file: " + bb);
            String bbJson = Files.readString(bb);
            assertTrue(bbJson.contains("\"name\": \"" + anim + "\"") || bbJson.contains("\"name\":\"" + anim + "\""),
                    "Model " + model + " missing animation clip: " + anim);
        }
        assertTrue(count >= 9, "Expected at least 9 mxVfx references, found " + count);
    }

    @Test
    void everyRaikouSoundEventExistsInSoundsJsonWithOggSHeader() throws Exception {
        String skillsText = Files.readString(SKILLS_YML);
        String soundsJson = Files.readString(RP_DIR.resolve("assets/raikou/sounds.json"));
        Pattern soundPat = Pattern.compile("raikou:(skill\\.[a-z0-9_.]+)");
        Matcher m = soundPat.matcher(skillsText);
        Set<String> seen = new java.util.TreeSet<>();
        while (m.find()) {
            seen.add(m.group(1));
        }
        assertTrue(seen.size() >= 12, "Expected >=12 distinct raikou sound events, got " + seen);
        for (String event : seen) {
            assertTrue(soundsJson.contains("\"" + event + "\""), "sounds.json missing event: " + event);
        }
        try (var stream = Files.list(RP_DIR.resolve("assets/raikou/sounds/skills"))) {
            var oggs = stream.filter(p -> p.toString().endsWith(".ogg")).toList();
            assertEquals(14, oggs.size());
            for (Path ogg : oggs) {
                byte[] bytes = Files.readAllBytes(ogg);
                assertTrue(bytes.length > 100 && bytes[0] == 'O' && bytes[1] == 'g' && bytes[2] == 'g' && bytes[3] == 'S',
                        "Invalid OggS header in " + ogg);
            }
        }
    }

    @Test
    void weaponResourcepackAssetsCarryLightEmissionAndDistributionZipsAreValid() throws Exception {
        for (String name : List.of("raikou_odachi", "raikou_odachi_galaxy")) {
            assertTrue(Files.isRegularFile(RP_DIR.resolve("assets/raikou/items/" + name + ".json")));
            Path modelJson = RP_DIR.resolve("assets/raikou/models/item/" + name + ".json");
            assertTrue(Files.isRegularFile(modelJson));
            assertTrue(Files.readString(modelJson).contains("\"light_emission\": 15"),
                    name + ".json missing light_emission: 15");
            assertTrue(Files.isRegularFile(RP_DIR.resolve("assets/raikou/textures/item/" + name + ".png")));
            assertTrue(Files.isRegularFile(RP_DIR.resolve("assets/raikou/textures/item/" + name + "_e.png")));
        }

        Path rpZip = DIST_DIR.resolve("raikou-resourcepack.zip");
        Path iaZip = DIST_DIR.resolve("raikou-itemsadder.zip");
        assertTrue(Files.isRegularFile(rpZip) && Files.size(rpZip) > 10_000);
        assertTrue(Files.isRegularFile(iaZip) && Files.size(iaZip) > 10_000);
        try (ZipFile zf = new ZipFile(rpZip.toFile())) {
            assertNotNull(zf.getEntry("pack.mcmeta"), "pack.mcmeta must sit at root of raikou-resourcepack.zip");
            assertNotNull(zf.getEntry("assets/raikou/sounds.json"));
        }
        try (ZipFile zf = new ZipFile(iaZip.toFile())) {
            assertNotNull(zf.getEntry("contents/raikou/configs/raikou.yml"));
        }
    }
}
