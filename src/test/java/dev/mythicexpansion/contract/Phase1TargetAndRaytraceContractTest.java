package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.MxFilterTargeter;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class Phase1TargetAndRaytraceContractTest {

    @Test
    void packValidatorCatchesMisspelledSkillInLastFileAndDuplicateKeys(@TempDir Path dir) throws IOException {
        Path skillsDir = dir.resolve("MythicMobs/Skills");
        Path weaponsDir = dir.resolve("MythicExpansion/weapons");
        Files.createDirectories(skillsDir);
        Files.createDirectories(weaponsDir);

        Files.writeString(skillsDir.resolve("a_skills.yml"), """
                FrostSlash:
                  Skills:
                    - mxMath{expr="1 + 2 * 3"} @self
                """);
        Files.writeString(dir.resolve("packinfo.yml"), """
                name: SamplePack
                dependencies:
                  - MythicMobsPremium
                """);
        Files.writeString(weaponsDir.resolve("z_weapons.yml"), """
                weapons:
                  FrostBlade:
                    displayName: "Frost Blade"
                    forms:
                      - DEFAULT
                    defaultForm: DEFAULT
                    triggers:
                      DEFAULT:
                        LEFT_CLICK: FrostSlsh
                """);

        PackValidatorEngine validator = new PackValidatorEngine();
        PackValidatorEngine.ValidationReport report = validator.validateDirectory(dir);
        assertTrue(report.hasErrors());
        assertEquals(1, report.errors().size());
        PackValidatorEngine.ValidationIssue err = report.errors().get(0);
        assertTrue(err.file().toString().endsWith("z_weapons.yml"));
        assertTrue(err.line() > 0);
        assertTrue(err.key().contains("LEFT_CLICK"));
        assertTrue(err.message().contains("FrostSlsh"));
        assertEquals(1, report.warnings().size());
        assertTrue(err.format().contains("z_weapons.yml:"));
        assertTrue(report.formatSummary().contains("1 error(s)"));

        // Duplicate key detection
        Path dupFile = weaponsDir.resolve("dup.yml");
        Files.writeString(dupFile, "weapons:\n  A:\n    defaultForm: X\n  A:\n    defaultForm: Y\n");
        PackValidatorEngine.ValidationReport dupReport = validator.validateDirectory(dir);
        assertTrue(dupReport.errors().stream().anyMatch(i ->
                i.file().getFileName().toString().equals("dup.yml") && i.key().equals("A") && i.line() > 0));
    }

    @Test
    void packValidatorFlagsDuplicateWeaponsBadDefaultFormBadConditionsAndBadMath(@TempDir Path dir) throws IOException {
        Path skillsDir = dir.resolve("Skills");
        Path weaponsDir = dir.resolve("weapons");
        Path menusDir = dir.resolve("menus");
        Files.createDirectories(skillsDir);
        Files.createDirectories(weaponsDir);
        Files.createDirectories(menusDir);

        Files.writeString(skillsDir.resolve("s.yml"), """
                GoodSkill:
                  Skills:
                    - mxRaytrace{conditions="isLiving AND mysteryFlag"} @target
                    - mxMath{expr="1 + ("} @self
                    - mxSkill{s=MissingSubSkill} @self
                """);
        Files.writeString(weaponsDir.resolve("w1.yml"), """
                weapons:
                  Blade:
                    forms: [BASE]
                    defaultForm: MISSING_FORM
                    triggers:
                      OTHER_FORM:
                        RIGHT_CLICK: GoodSkill
                """);
        Files.writeString(weaponsDir.resolve("w2.yml"), """
                weapons:
                  Blade:
                    forms: [BASE]
                    defaultForm: BASE
                """);
        Files.writeString(menusDir.resolve("m.yml"), """
                items:
                  btn:
                    skill: MissingMenuSkill
                """);

        PackValidatorEngine validator = new PackValidatorEngine(ExpressionEngine.defaultEngine(),
                new TargeterConditionEvaluator(new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null)));
        var report = validator.validateDirectory(dir, Set.of("ExternalSkill"));
        assertTrue(report.hasErrors());
        assertTrue(report.errors().stream().anyMatch(i -> i.message().contains("mysteryFlag")));
        assertTrue(report.errors().stream().anyMatch(i -> i.message().contains("Invalid math expression")));
        assertTrue(report.errors().stream().anyMatch(i -> i.message().contains("MissingSubSkill")));
        assertTrue(report.errors().stream().anyMatch(i -> i.message().contains("MissingMenuSkill")));
        assertTrue(report.errors().stream().anyMatch(i -> i.message().contains("defaultForm 'MISSING_FORM'")));
        assertTrue(report.errors().stream().anyMatch(i -> i.message().contains("Duplicate weapon ID 'Blade'")));
        assertTrue(report.warnings().stream().anyMatch(i -> i.message().contains("OTHER_FORM")));
        assertTrue(validator.validateDirectory(dir.resolve("missing-dir")).hasErrors());
    }

    @Test
    void failedReloadKeepsPreviousWeaponsActive(@TempDir Path dir) throws IOException {
        WeaponRegistry registry = new WeaponRegistry(null, null, null);
        Files.writeString(dir.resolve("good.yml"), """
                weapons:
                  SolarEdge:
                    forms: [DEFAULT]
                    defaultForm: DEFAULT
                    mythicItem: SolarEdgeItem
                """, StandardCharsets.UTF_8);
        assertEquals(1, registry.loadFromDirectory(dir, 350, 15));
        assertTrue(registry.getById("SolarEdge").isPresent());
        assertTrue(registry.lastLoadError().isEmpty());

        Files.writeString(dir.resolve("broken.yml"), "not_weapons:\n  foo: bar\n", StandardCharsets.UTF_8);
        assertEquals(1, registry.loadFromDirectory(dir, 350, 15));
        assertTrue(registry.getById("SolarEdge").isPresent());
        assertTrue(registry.lastLoadError().isPresent());
        assertTrue(registry.lastLoadError().get().contains("broken.yml"));
    }

    @Test
    void filterEvaluatesPerTargetBeforeSortingAndLimiting() {
        record DummyPlayer(String name, double health, double distance) {}
        DummyPlayer closeLowHp = new DummyPlayer("CloseLow", 8.0, 3.0);
        DummyPlayer farHighHp = new DummyPlayer("FarHigh", 16.0, 12.0);
        DummyPlayer veryFarHighHp = new DummyPlayer("VeryFarHigh", 18.0, 20.0);

        List<DummyPlayer> selected = MxFilterTargeter.selectFilteredAndSorted(
                List.of(closeLowHp, veryFarHighHp, farHighHp),
                p -> p.health() > 10.0,
                Comparator.comparingDouble(DummyPlayer::distance),
                List::of,
                1
        );
        assertEquals(1, selected.size());
        assertEquals("FarHigh", selected.get(0).name());

        // Fallback applies only when zero candidates pass
        List<DummyPlayer> fb = MxFilterTargeter.selectFilteredAndSorted(
                List.of(closeLowHp),
                p -> p.health() > 50.0,
                Comparator.comparingDouble(DummyPlayer::distance),
                () -> List.of(farHighHp),
                1
        );
        assertEquals(List.of(farHighHp), fb);
    }

    @Test
    void staticConditionValidatorAcceptsBuiltInsAndRejectsUnsupportedPredicates() {
        assertTrue(TargeterConditionEvaluator.validateBuiltInCondition("isLiving AND health>10 AND !onFire").isEmpty());
        assertTrue(TargeterConditionEvaluator.validateBuiltInCondition("hasPermission:boss.hit OR (distance<=20 AND entityType:ZOMBIE)").isEmpty());
        assertTrue(TargeterConditionEvaluator.validateBuiltInCondition("expr:<caster.var.a>>5").isEmpty());
        assertTrue(TargeterConditionEvaluator.validateBuiltInCondition("").isEmpty());

        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("isLiving AND bogusFlag").isEmpty());
        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("unknownKey:val").isEmpty());
        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("speed>5").isEmpty());
        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("health>").isEmpty());
        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("expr:1+2").isEmpty());
        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("false OR").isEmpty());
        assertFalse(TargeterConditionEvaluator.validateBuiltInCondition("hasPermission:").isEmpty());

        TargeterConditionEvaluator eval = new TargeterConditionEvaluator(
                new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null));
        eval.registerEntityPredicate("customtag", (ctx, v) -> true);
        eval.registerLocationPredicate("zone", (ctx, v) -> true);
        assertTrue(eval.validateCondition(ConditionExpressionParser.parse("customtag:boss")).isEmpty());
        assertTrue(eval.validateLocationCondition(ConditionExpressionParser.parse("solid AND zone:arena AND y>60")).isEmpty());
        assertFalse(eval.validateLocationCondition(ConditionExpressionParser.parse("health>10")).isEmpty());
    }

    @Test
    void continuousRaytraceSeparatesRangeAndDamageAndRespectsWalls() {
        UUID t29 = UUID.randomUUID();
        UUID t31 = UUID.randomUUID();
        UUID invalid = UUID.randomUUID();
        List<RaytraceEngine.RayEntityCandidate> candidates = List.of(
                new RaytraceEngine.RayEntityCandidate(t31, new BoundingBox(30.5, 0.0, -0.5, 31.5, 2.0, 0.5), true),
                new RaytraceEngine.RayEntityCandidate(invalid, new BoundingBox(5.0, 0.0, -0.5, 6.0, 2.0, 0.5), false),
                new RaytraceEngine.RayEntityCandidate(t29, new BoundingBox(28.5, 0.0, -0.5, 29.5, 2.0, 0.5), true),
                new RaytraceEngine.RayEntityCandidate(t29, new BoundingBox(28.5, 0.0, -0.5, 29.5, 2.0, 0.5), true) // duplicate ignored
        );

        Vector origin = new Vector(0.0, 1.0, 0.0);
        Vector dir = new Vector(1.0, 0.0, 0.0);

        // Range 30: only target at 29 blocks is hit, strictly once; target at 31 blocks is out of range
        var openResult = RaytraceEngine.traceContinuous(origin, dir, 30.0, 0.25, true, 5, candidates, List.of());
        assertEquals(1, openResult.hits().size());
        assertEquals(t29, openResult.hits().get(0).entityId());
        assertEquals(28.25, openResult.hits().get(0).distance(), 1e-6);
        assertEquals(-1.0, openResult.blockHitDistance(), 1e-6);

        // Adding wall at x=15..16 strictly blocks the ray before reaching target at 29 blocks
        BoundingBox wall = new BoundingBox(15.0, 0.0, -2.0, 16.0, 4.0, 2.0);
        var blockedResult = RaytraceEngine.traceContinuous(origin, dir, 30.0, 0.25, true, 5, candidates, List.of(wall));
        assertTrue(blockedResult.hits().isEmpty());
        assertEquals(15.0, blockedResult.blockHitDistance(), 1e-6);
        assertEquals(15.0, blockedResult.traveledDistance(), 1e-6);

        // Zero direction or range returns empty cleanly
        var empty = RaytraceEngine.traceContinuous(origin, new Vector(0, 0, 0), 30.0, 0.25, false, 1, candidates, List.of());
        assertTrue(empty.hits().isEmpty());
        assertEquals(0.0, empty.traveledDistance(), 1e-6);

        // Headshot detection + non-penetrating stops at first target
        UUID closeHead = UUID.randomUUID();
        var headShot = RaytraceEngine.traceContinuous(
                new Vector(0.0, 1.8, 0.0), dir, 30.0, 0.0, false, 5,
                List.of(
                        new RaytraceEngine.RayEntityCandidate(closeHead, new BoundingBox(10.0, 0.0, -0.5, 11.0, 2.0, 0.5), true),
                        new RaytraceEngine.RayEntityCandidate(t29, new BoundingBox(28.5, 0.0, -0.5, 29.5, 2.0, 0.5), true)
                ),
                List.of()
        );
        assertEquals(1, headShot.hits().size());
        assertEquals(closeHead, headShot.hits().get(0).entityId());
        assertTrue(headShot.hits().get(0).headshot());
        assertEquals(10.0, headShot.traveledDistance(), 1e-6);
    }
}
