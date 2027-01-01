package dev.mythicexpansion.contract;

import dev.mythicexpansion.api.ApiStability;
import dev.mythicexpansion.api.DefaultMythicExpansionApi;
import dev.mythicexpansion.api.MythicExpansionApi;
import dev.mythicexpansion.core.debug.SkillTraceEngine;
import dev.mythicexpansion.core.integration.ModelHitboxSyncEngine;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.core.registry.CompatibilityLevel;
import dev.mythicexpansion.modules.combat.CombatStateEngine;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class Milestone40ApiAndMigrationContractTest {

    @Test
    void apiContractIsFrozenAtVersion40WithStableAnnotation() {
        assertEquals("4.0", MythicExpansionApi.API_VERSION);
        ApiStability stability = MythicExpansionApi.class.getAnnotation(ApiStability.class);
        assertNotNull(stability, "MythicExpansionApi must carry @ApiStability");
        assertEquals(ApiStability.Level.STABLE, stability.level());
        assertEquals("4.0", stability.since());

        ComponentRegistry registry = new ComponentRegistry(null);
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC,
                "mxSound",
                List.of(),
                "skill",
                CompatibilityLevel.FULL,
                "Plays namespaced or vanilla sounds",
                ""
        ));
        PackValidatorEngine validator = new PackValidatorEngine();
        WeaponRegistry weaponRegistry = new WeaponRegistry(null, null);
        WeaponSkillEngine weaponSkillEngine = new WeaponSkillEngine(weaponRegistry, new WeaponCooldownManager(), new VariableStore(), false);
        PinEngine pinEngine = new PinEngine(null);
        CombatStateEngine combatStateEngine = new CombatStateEngine();
        SkillTraceEngine skillTraceEngine = new SkillTraceEngine();
        EngineProfiler engineProfiler = new EngineProfiler();
        ModelHitboxSyncEngine hitboxSyncEngine = new ModelHitboxSyncEngine();

        MythicExpansionApi api = new DefaultMythicExpansionApi(
                "4.0.0",
                registry,
                validator,
                weaponRegistry,
                weaponSkillEngine,
                pinEngine,
                combatStateEngine,
                skillTraceEngine,
                engineProfiler,
                hitboxSyncEngine
        );

        assertEquals("4.0", api.apiVersion());
        assertEquals("4.0.0", api.pluginVersion());
        assertSame(registry, api.componentRegistry());
        assertSame(validator, api.packValidator());
        assertSame(weaponRegistry, api.weaponRegistry());
        assertSame(weaponSkillEngine, api.weaponSkillEngine());
        assertSame(pinEngine, api.pinEngine());
        assertSame(combatStateEngine, api.combatStateEngine());
        assertSame(skillTraceEngine, api.skillTraceEngine());
        assertSame(engineProfiler, api.engineProfiler());
        assertSame(hitboxSyncEngine, api.modelHitboxSyncEngine());

        var frozen = api.frozenStableComponentIds();
        assertTrue(frozen.contains("mxSound"));
        assertThrows(UnsupportedOperationException.class, () -> frozen.add("illegal"));
    }

    @Test
    void legacyPacksStillValidateWithZeroErrors() {
        PackValidatorEngine validator = new PackValidatorEngine();

        var spear = validator.validateDirectory(Path.of("packs/amethyst-spear"));
        assertFalse(spear.hasErrors(), () -> "Amethyst Spear validation errors:\n"
                + String.join("\n", spear.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));

        var shadow = validator.validateDirectory(Path.of("src/test/resources/packs/shadowmancer"));
        assertFalse(shadow.hasErrors(), () -> "Shadowmancer validation errors:\n"
                + String.join("\n", shadow.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));
    }

    @Test
    void migrationValidatorPinpointsExactFieldsAndReplacementsForLegacyPack(@TempDir Path dir) throws IOException {
        Path skillsDir = dir.resolve("Skills");
        Path weaponsDir = dir.resolve("weapons");
        Files.createDirectories(skillsDir);
        Files.createDirectories(weaponsDir);

        Files.writeString(dir.resolve("packinfo.yml"), """
                name: LegacyPack
                dependencies:
                  - MythicMobsPremium
                """);
        Files.writeString(weaponsDir.resolve("legacy.yml"), """
                weapons:
                  OldBlade:
                    forms: [DEFAULT]
                    defaultForm: DEFAULT
                    triggers:
                      DEFAULT:
                        LEFT_CLICK: LegacySkill
                """);
        Files.writeString(skillsDir.resolve("legacy.yml"), """
                LegacySkill:
                  Skills:
                    - mxPotion{type=SLOW;duration=40;level=1} @target
                    - mxSound{sound=ENTITY_BLAZE_SHOOT;volume=1.0} @self
                    - mxPin{id=mark;action=SET} @self
                """);

        PackValidatorEngine validator = new PackValidatorEngine();

        var dirReport = validator.validateDirectory(dir);
        assertFalse(dirReport.hasErrors());
        assertTrue(dirReport.warnings().stream().anyMatch(w ->
                w.message().contains("SLOW") && w.message().contains("SLOWNESS")));

        PackValidatorEngine.MigrationReport report = validator.validateForMigration(dir);
        assertFalse(report.validationReport().hasErrors());
        assertFalse(report.isReadyFor40());
        assertTrue(report.formatSummary().contains("migration hint"));

        List<PackValidatorEngine.MigrationHint> hints = report.hints();
        assertTrue(hints.stream().anyMatch(h ->
                        h.field().contains("triggers.DEFAULT") && h.suggestedReplacement().contains("triggers.<TRIGGER>.forms.DEFAULT")),
                () -> "Missing triggers hint in: " + hints);
        assertTrue(hints.stream().anyMatch(h ->
                        h.field().contains("mxPotion.type") && h.currentValue().equalsIgnoreCase("SLOW")
                                && h.suggestedReplacement().equals("SLOWNESS")),
                () -> "Missing mxPotion hint in: " + hints);
        assertTrue(hints.stream().anyMatch(h ->
                        h.field().contains("dependencies") && h.currentValue().contains("MythicMobsPremium")
                                && h.suggestedReplacement().contains("MythicExpansion")),
                () -> "Missing MythicMobsPremium hint in: " + hints);
        assertTrue(hints.stream().anyMatch(h ->
                        h.field().contains("mxSound.sound") && h.currentValue().equals("ENTITY_BLAZE_SHOOT")
                                && h.suggestedReplacement().equals("minecraft:entity.blaze.shoot")),
                () -> "Missing mxSound hint in: " + hints);
        assertTrue(hints.stream().anyMatch(h ->
                        h.field().contains("mxPin") && h.suggestedReplacement().contains("scope=caster")
                                && h.suggestedReplacement().contains("duration")),
                () -> "Missing mxPin hint in: " + hints);
    }

    @Test
    void migrationGuideDocumentExistsAndCoversApiFreezeAndLegacyFields() throws IOException {
        Path doc = Path.of("docs/MIGRATION_4_0.md");
        assertTrue(Files.exists(doc), "docs/MIGRATION_4_0.md must exist");
        String content = Files.readString(doc, StandardCharsets.UTF_8);
        assertTrue(content.contains("4.0"));
        assertTrue(content.contains("MythicExpansionApi"));
        assertTrue(content.contains("triggers"));
        assertTrue(content.contains("mxPotion"));
        assertTrue(content.contains("mxSound"));
        assertTrue(content.contains("mxPin"));
        assertTrue(content.contains("/mx validate migrate"));
    }
}
