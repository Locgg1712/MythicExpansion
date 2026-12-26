package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.damage.DamageAuditEntry;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.ChainProjectileState;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Paper regression proposals for 2b72d52. Uses the project's JUnit and Mockito dependencies.
 * Tests call real engines with simulated external APIs. Run from the project root.
 */
@Tag("contract")
class MythicExpansionPaperReviewTest {
    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    private static PackValidatorEngine validator() {
        return new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(variables()));
    }

    @Test
    void packagedWeaponUsesTriggerNamesAndDisplayTextAsMetadata() {
        var report = validator().validateDirectory(Path.of("packs/amethyst-spear"));
        assertTrue(report.filesScanned() >= 5, "Run with the full Amethyst Spear pack present");
        assertTrue(report.discoveredWeapons().size() >= 2, "Missing weapon fixtures");
        var incorrect = report.issues().stream().filter(i -> i.key().endsWith(".displayName")
                || i.message().contains("Trigger form 'LEFT_CLICK'")
                || i.message().contains("Trigger form 'RIGHT_CLICK'")).toList();
        assertTrue(incorrect.isEmpty(), () -> incorrect.toString());
    }

    @Test
    void missingSkillUnderRealWeaponFormIsAnError(@TempDir Path root) throws IOException {
        Files.writeString(Files.createDirectories(root.resolve("Skills")).resolve("valid.yml"),
                "RealSkill:\n  Skills: []\n");
        Files.writeString(Files.createDirectories(root.resolve("weapons")).resolve("spear.yml"), """
                weapons:
                  spear:
                    forms: [MELEE, RANGED]
                    defaultForm: MELEE
                    triggers:
                      LEFT_CLICK:
                        forms:
                          MELEE:
                            skill: MissingSkill
                          RANGED:
                            skill: RealSkill
                """);
        var report = validator().validateDirectory(root);
        assertTrue(report.errors().stream().anyMatch(e -> e.message().contains("MissingSkill")),
                () -> "Missing reference not diagnosed. " + report.issues());
    }

    @ParameterizedTest
    @ValueSource(strings = {"mxSkill{s=MissingSkill}", "mxChainMissile{onHitSkill=MissingSkill}"})
    void missingSkillReferencesAreReported(String action, @TempDir Path root) throws IOException {
        Files.writeString(Files.createDirectories(root.resolve("Skills")).resolve("a.yml"),
                "A:\n  Skills:\n    - " + action + " @target\n");
        var report = validator().validateDirectory(root);
        assertTrue(report.errors().stream().anyMatch(e -> e.message().contains("MissingSkill")),
                () -> "No diagnostic for " + action);
    }

    private static RaytraceEngine.RaytraceOutcome cast(double step, boolean solidAtX1) {
        var world = mock(World.class);
        var config = mock(PluginConfig.class);
        when(config.getMaxRaytraceRangeLimit()).thenReturn(100.0);
        when(config.getMaxRaytraceTargetsLimit()).thenReturn(20);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        var wall = mock(Block.class);
        var solid = mock(Material.class);
        when(solid.isSolid()).thenReturn(true);
        when(wall.getType()).thenReturn(solid);
        when(wall.getX()).thenReturn(1);
        var air = mock(Block.class);
        when(air.isPassable()).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenAnswer(a ->
                solidAtX1 && a.getArgument(0, Location.class).getBlockX() == 1 ? wall : air);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(a ->
                solidAtX1 && a.getArgument(0, Integer.class) == 1 ? wall : air);
        var scheduler = mock(SchedulerAdapter.class);
        when(scheduler.callAtLocationSync(any(), any(), any(), any()))
                .thenAnswer(a -> a.getArgument(2, Callable.class).call());
        var engine = new RaytraceEngine(config, null, null, null);
        engine.setSchedulerAdapter(null, scheduler);
        var cfg = new RaytraceEngine.RaytraceConfig(6.0, 0.1, step, false, 1, true, true,
                0, 1, null, null, null, null, null, null);
        return engine.castRay(null, new Location(world, 0.5, 0.5, 0.5), new Vector(1, 0, 0), cfg);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.25, 2.0})
    void wallOccludesAtTheSameDistanceForEveryStep(double step) {
        var result = cast(step, true);
        assertNotNull(result.blockHitLocation(), "Skipped the wall at x=1");
        assertEquals(0.5, result.distanceTraveled(), 1e-8);
    }

    @Test
    void unobstructedRayReportsItsFullRange() {
        var result = cast(2.0, false);
        assertAll(() -> assertEquals(6.0, result.distanceTraveled(), 1e-8),
                () -> assertEquals(6.5, result.endLocation().getX(), 1e-8));
    }

    @ParameterizedTest
    @ValueSource(doubles = {5.0, 12.0})
    void targetWithinTravelRangeSurvivesFirstHomingTick(double x) {
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        var config = mock(PluginConfig.class);
        when(config.getMaxChainTargetsLimit()).thenReturn(10);
        var scheduler = mock(SchedulerAdapter.class);
        var task = mock(SchedulerAdapter.CancellableTask.class);
        var tick = new AtomicReference<Runnable>();
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(a -> {
            tick.set(a.getArgument(1));
            return task;
        });
        var engine = new ChainMissileEngine(mock(Plugin.class), config, null, null, null);
        engine.setSchedulerAdapter(scheduler);
        var meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(meta.deepClone()).thenReturn(meta);
        var caster = mock(Entity.class);
        when(meta.getCaster().getEntity().getBukkitEntity()).thenReturn(caster);
        when(caster.getUniqueId()).thenReturn(UUID.randomUUID());
        when(caster.getLocation()).thenReturn(new Location(world, 0, 0, 0));
        when(caster.getWorld()).thenReturn(world);
        when(caster.isValid()).thenReturn(true);
        var target = mock(Entity.class);
        when(target.getLocation()).thenReturn(new Location(world, x, 0, 0));
        when(target.isValid()).thenReturn(true);
        when(target.getWorld()).thenReturn(world);
        var id = UUID.randomUUID();
        when(target.getUniqueId()).thenReturn(id);
        when(world.getEntity(id)).thenReturn(target);
        when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenAnswer(a -> Math.abs(x - a.getArgument(0, Location.class).getX()) <= a.getArgument(1, Double.class)
                        ? List.of(target) : List.of());
        var cfg = new ChainMissileEngine.ChainConfig(2, 5, 4, 0, 0.85, 40, null, null,
                null, "", "", "", true, false, false, false, false,
                ChainProjectileState.ChainMode.HOMING, 1.5, true);
        engine.startChain(meta, target, cfg);
        assertNotNull(tick.get());
        tick.get().run();
        verify(task, never()).cancel();
        engine.shutdown();
    }

    @Test
    void pinNameReachesTheSkillService() {
        var service = mock(MetaSkillParameterService.class);
        var config = mock(MythicLineConfig.class);
        when(config.getString(any(String[].class), anyString())).thenAnswer(a -> {
            String key = a.getArgument(0, String[].class)[0];
            return switch (key) {
                case "skill" -> "FireBolt";
                case "origin" -> "pin:arena01";
                default -> a.getArgument(1, String.class);
            };
        });
        var meta = mock(SkillMetadata.class);
        new MxSkillMechanic(service, variables(), config).cast(meta);
        var passed = ArgumentCaptor.forClass(OriginSpec.class);
        verify(service).invokeSkill(eq("FireBolt"), same(meta), isNull(), isNull(),
                anyMap(), anyMap(), anyBoolean(), passed.capture());
        assertEquals(OriginSpec.OriginType.PIN, passed.getValue().type());
        assertEquals("arena01", passed.getValue().targeterExpression(), "Pin ID was lost");
    }

    // Proposed retention policy for internal use. Replace with a clock-based test if using a TTL.
    @Test
    void clearedVictimDoesNotLeaveUnboundedCastHistory() {
        var engine = new DamageEngine(mock(PluginConfig.class));
        var victim = UUID.randomUUID();
        for (int i = 0; i < 10_000; i++) {
            engine.recordAudit(new DamageAuditEntry("cast" + i, i, null, victim, "test",
                    DamageElement.PHYSICAL, 1, false, 0, 1, 0));
        }
        assertEquals(32, engine.getRecentAudits(victim).size());
        assertTrue(engine.getAuditByCastId("cast9999").isPresent());
        engine.clearEntity(victim);
        assertTrue(engine.getRecentAudits(victim).isEmpty());
        long retained = IntStream.range(0, 10_000)
                .filter(i -> engine.getAuditByCastId("cast" + i).isPresent()).count();
        assertEquals(0, retained, "Cast IDs still reachable after cleanup");
    }
}
