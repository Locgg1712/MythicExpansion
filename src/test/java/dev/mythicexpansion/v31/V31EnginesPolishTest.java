package dev.mythicexpansion.v31;

import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.cinematic.CameraPath;
import dev.mythicexpansion.modules.cinematic.CameraPoint;
import dev.mythicexpansion.modules.cinematic.CinematicEngine;
import dev.mythicexpansion.modules.cinematic.Easing;
import dev.mythicexpansion.modules.converter.PackConverterEngine;
import dev.mythicexpansion.modules.dialog.DialogDefinition;
import dev.mythicexpansion.modules.dialog.DialogEngine;
import dev.mythicexpansion.modules.menu.CustomMenuDefinition;
import dev.mythicexpansion.modules.menu.CustomMenuEngine;
import dev.mythicexpansion.modules.pin.PinDefinition;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.projectile.BulletEngine;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class V31EnginesPolishTest {

    @Test
    void pinRegionShapesAndPersistence(@TempDir Path tempDir) {
        PinDefinition.PinRegion cuboid = new PinDefinition.PinRegion(
                "box", "world", 0, 0, 0, 10, 10, 10, PinDefinition.PinShape.CUBOID
        );
        assertTrue(cuboid.contains("world", 10, 10, 10));
        assertFalse(cuboid.contains("nether", 5, 5, 5));

        PinDefinition.PinRegion sphere = PinDefinition.PinRegion.fromSphere("orb", "world", 0, 0, 0, 5);
        assertTrue(sphere.contains("world", 5, 0, 0));
        assertTrue(sphere.contains("world", 0, 5, 0));
        assertFalse(sphere.contains("world", 4.5, 4.5, 0)); // corner outside radius 5

        PinDefinition.PinRegion cylinder = PinDefinition.PinRegion.fromCylinder("cyl", "world", 0, 10, 0, 5, 10);
        assertTrue(cylinder.contains("world", 0, 19, 0));
        assertTrue(cylinder.contains("world", 5, 15, 0));
        assertFalse(cylinder.contains("world", 4.5, 15, 4.5)); // corner outside circle
        assertFalse(cylinder.contains("world", 0, 21, 0)); // above height

        Path file = tempDir.resolve("pins.yml");
        PinEngine writer = new PinEngine(Logger.getLogger("PinTest"));
        writer.load(file);
        writer.setRegion(sphere);
        writer.setRegion(cylinder);
        writer.save();

        PinEngine reader = new PinEngine(Logger.getLogger("PinTest"));
        reader.load(file);
        assertEquals(PinDefinition.PinShape.SPHERE, reader.getRegion("orb").orElseThrow().shape());
        assertEquals(PinDefinition.PinShape.CYLINDER, reader.getRegion("cyl").orElseThrow().shape());
    }

    @Test
    void bulletConfigConditionsBackwardCompatAndCap() {
        BulletEngine.BulletConfig full = new BulletEngine.BulletConfig(
                BulletEngine.DisplayType.ITEM, "BLUE_ICE", "", 2.0, 0.02, 40.0, 80, 0.6, 0.8, 123,
                "TickSkill", "HitSkill", "BlockSkill", "EndSkill",
                "!dead", "distance>35", "!air", "frost_bolt"
        );
        assertEquals("!dead", full.hitConditions());
        assertEquals("distance>35", full.stopConditions());
        assertEquals("!air", full.blockConditions());
        assertEquals("frost_bolt", full.betterModelId());

        BulletEngine.BulletConfig legacy = new BulletEngine.BulletConfig(
                BulletEngine.DisplayType.TEXT, "ARROW", "•", 1.5, 0.0, 30.0, 60, 0.5, 0.5, 0,
                "", "", "", ""
        );
        assertEquals("", legacy.hitConditions());
        assertEquals("", legacy.betterModelId());

        BulletEngine engine = new BulletEngine(null, null);
        engine.setMaxActiveBullets(64);
        assertEquals(64, engine.getMaxActiveBullets());
        engine.setMaxActiveBullets(99999);
        assertEquals(4096, engine.getMaxActiveBullets());
        engine.setMaxActiveBullets(0);
        assertEquals(1, engine.getMaxActiveBullets());
    }

    @Test
    void cinematicCatmullRomLookAtAndKeyframeParsing() {
        assertEquals(Easing.CATMULL_ROM, Easing.parse("CATMULL_ROM"));
        assertEquals(Easing.CATMULL_ROM, Easing.parse("catmull"));
        assertEquals(Easing.CATMULL_ROM, Easing.parse("spline"));

        assertEquals(10.0, CameraPath.catmullRom(0.0, 10.0, 20.0, 30.0, 0.0), 1e-6);
        assertEquals(20.0, CameraPath.catmullRom(0.0, 10.0, 20.0, 30.0, 1.0), 1e-6);
        assertEquals(15.0, CameraPath.catmullRom(0.0, 10.0, 20.0, 30.0, 0.5), 1e-6);

        float[] south = CameraPath.computeLookAtAngles(0, 0, 10);
        assertEquals(0.0f, south[0], 0.01f);
        assertEquals(0.0f, south[1], 0.01f);

        float[] east = CameraPath.computeLookAtAngles(10, 0, 0);
        assertEquals(-90.0f, east[0], 0.01f);

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", "spline_test");
        yaml.set("world", "world");
        yaml.set("points", List.of(
                Map.of("x", 0, "y", 70, "z", 0, "duration", 20, "easing", "CATMULL_ROM",
                        "look-at", "0,70,10", "sound", "ui.button.click", "title", "Intro", "subtitle", "Sub", "skill", "MySkill"),
                Map.of("x", 10, "y", 72, "z", 5, "duration", 20, "easing", "CATMULL_ROM", "look-at", "0,70,10"),
                Map.of("x", 20, "y", 70, "z", 10, "duration", 20, "easing", "LINEAR")
        ));
        CameraPath path = CinematicEngine.parsePathYaml("spline_test", yaml);
        assertEquals(3, path.points().size());
        assertEquals("0,70,10", path.points().get(0).lookAt());
        assertEquals("ui.button.click", path.points().get(0).sound());
        assertEquals("Intro", path.points().get(0).title());
        assertEquals("Sub", path.points().get(0).subtitle());
        assertEquals("MySkill", path.points().get(0).skill());
        assertEquals(0, path.segmentIndexAtTick(0));
        assertEquals(0, path.segmentIndexAtTick(19));
        assertEquals(1, path.segmentIndexAtTick(20));

        CameraPoint mid = path.sampleAtTick(10);
        assertNotNull(mid);
        assertTrue(mid.x() > 0.0 && mid.x() < 10.0);
    }

    @Test
    void auraEngineInvulnerableSilenceAbsorbDamagedSkillAndCleanup() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID entityId = UUID.randomUUID();

        AuraEngine.AuraConfig ward = new AuraEngine.AuraConfig(
                "ward", 200, 20, 1, 0,
                "", "", "", "", "",
                false, false, false,
                "", "", "", false, false,
                Set.of("INVULNERABLE", "SILENCE", "DAMAGE_ABSORB"),
                Map.of(), "", "", "", "", "", "", "",
                "CounterSkill", 25.0
        );
        engine.applyAura(entityId, ward, null, null);
        assertTrue(engine.isInvulnerable(entityId));
        assertTrue(engine.isSilenced(entityId));
        assertEquals(List.of("CounterSkill"), engine.onEntityDamagedSkill(entityId, 10.0));

        // Partial absorb: 10 absorbed, 15 remaining
        assertEquals(0.0, engine.tryAbsorbDamage(entityId, 10.0), 1e-6);
        assertTrue(engine.hasAura(entityId, "ward"));

        // Over-absorb: 15 absorbed, 5 leaks through, aura depleted & removed
        assertEquals(5.0, engine.tryAbsorbDamage(entityId, 20.0), 1e-6);
        assertFalse(engine.hasAura(entityId, "ward"));
        assertFalse(engine.isInvulnerable(entityId));
        assertFalse(engine.isSilenced(entityId));

        // Verify clearEntity cleans flags
        engine.applyAura(entityId, ward, null, null);
        engine.clearEntity(entityId);
        assertFalse(engine.isInvulnerable(entityId));
        assertFalse(engine.isSilenced(entityId));
    }

    @Test
    void customMenuPaginationAndAnimationHelpers() {
        assertEquals("DIAMOND_SWORD", CustomMenuEngine.resolveAnimatedMaterial("DIAMOND_SWORD", List.of(), 5));
        assertEquals("IRON_SWORD", CustomMenuEngine.resolveAnimatedMaterial("STONE", List.of("IRON_SWORD", "GOLD_SWORD"), 0));
        assertEquals("GOLD_SWORD", CustomMenuEngine.resolveAnimatedMaterial("STONE", List.of("IRON_SWORD", "GOLD_SWORD"), 1));
        assertEquals("IRON_SWORD", CustomMenuEngine.resolveAnimatedMaterial("STONE", List.of("IRON_SWORD", "GOLD_SWORD"), 2));

        assertEquals(1, CustomMenuEngine.computeNextPage(0, 2, "next"));
        assertEquals(2, CustomMenuEngine.computeNextPage(2, 2, "next"));
        assertEquals(0, CustomMenuEngine.computeNextPage(0, 2, "prev"));
        assertEquals(2, CustomMenuEngine.computeNextPage(0, 2, "page:2"));
        assertEquals(2, CustomMenuEngine.computeNextPage(0, 2, "page:99"));

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("title", "Paged Menu");
        yaml.set("rows", 3);
        yaml.set("buttons.a.slot", 10);
        yaml.set("buttons.a.page", 0);
        yaml.set("buttons.a.material", "STONE");
        yaml.set("buttons.a.frames", List.of("STONE", "DIRT"));
        yaml.set("buttons.a.click-sound", "ui.button.click");
        yaml.set("buttons.a.page-action", "next");
        yaml.set("buttons.b.slot", 10); // same slot on page 1 -> collision-safe
        yaml.set("buttons.b.page", 1);
        yaml.set("buttons.b.material", "GOLD_INGOT");

        CustomMenuDefinition def = CustomMenuEngine.parseMenuYaml("paged", yaml);
        assertEquals(2, def.buttons().size());
        boolean sawNext = def.buttons().values().stream().anyMatch(b -> "next".equals(b.pageAction()) && b.frames().size() == 2);
        boolean sawPage1 = def.buttons().values().stream().anyMatch(b -> b.page() == 1 && "GOLD_INGOT".equals(b.material()));
        assertTrue(sawNext);
        assertTrue(sawPage1);
    }

    @Test
    void dialogValidationAndNextDialogParsing() {
        DialogDefinition.DialogInputDef def = new DialogDefinition.DialogInputDef(
                "name", "TEXT", "Hero Name", "", 0f, 100f, List.of(), 3, 12, "^[A-Za-z0-9_]+$"
        );
        assertTrue(DialogEngine.validateInput(def, "ab").isPresent());
        assertTrue(DialogEngine.validateInput(def, "this_name_is_too_long").isPresent());
        assertTrue(DialogEngine.validateInput(def, "bad!name").isPresent());
        assertTrue(DialogEngine.validateInput(def, "Vanguard_1").isEmpty());

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("type", "MULTI_ACTION");
        yaml.set("title", "Wizard");
        yaml.set("inputs.hero.key", "hero");
        yaml.set("inputs.hero.type", "TEXT");
        yaml.set("inputs.hero.label", "Hero");
        yaml.set("inputs.hero.min-length", 3);
        yaml.set("inputs.hero.max-length", 10);
        yaml.set("inputs.hero.regex", "^[A-Z]+$");
        yaml.set("buttons.go.label", "Next");
        yaml.set("buttons.go.next-dialog", "step_two");

        DialogDefinition parsed = DialogEngine.parseDialogYaml("wiz", yaml);
        assertEquals(3, parsed.inputs().get(0).minLength());
        assertEquals(10, parsed.inputs().get(0).maxLength());
        assertEquals("^[A-Z]+$", parsed.inputs().get(0).regex());
        assertEquals("step_two", parsed.buttons().get(0).nextDialog());
    }

    @Test
    void packConverterPreviewIsReadOnlyAndExtractsInlineSections(@TempDir Path tempDir) throws IOException {
        Path packDir = tempDir.resolve("pack");
        Path skillsDir = packDir.resolve("Skills");
        Files.createDirectories(skillsDir);
        Path skillFile = skillsDir.resolve("demo.yml");
        Files.writeString(skillFile, String.join("\n",
                "TestSkill:",
                "  Skills:",
                "    - projectile{bounce=2;v=1.5} @target",
                "CustomMenus:",
                "  shop_menu:",
                "    title: Shop",
                "Dialogs:",
                "  welcome:",
                "    type: NOTICE",
                "Cinematics:",
                "  intro:",
                "    world: world"
        ), StandardCharsets.UTF_8);

        PackConverterEngine converter = new PackConverterEngine();
        PackConverterEngine.PreviewSummary preview = converter.previewDirectory(packDir);
        assertEquals(1, preview.filesScanned());
        assertTrue(preview.totalLinesChanged() >= 1);
        assertFalse(Files.exists(packDir.resolve("extracted")), "previewDirectory must be read-only");
        assertFalse(Files.exists(tempDir.resolve("output")), "previewDirectory must not create output");

        Path outDir = tempDir.resolve("out");
        int extracted = PackConverterEngine.extractInlineSections(Files.readString(skillFile, StandardCharsets.UTF_8), outDir, "demo");
        assertEquals(3, extracted);
        assertTrue(Files.exists(outDir.resolve("extracted/menus/demo.yml")));
        assertTrue(Files.exists(outDir.resolve("extracted/dialogs/demo.yml")));
        assertTrue(Files.exists(outDir.resolve("extracted/cinematics/demo.yml")));
    }
}
