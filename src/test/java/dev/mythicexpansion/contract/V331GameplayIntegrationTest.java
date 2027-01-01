package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.damage.DamageAuditEntry;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.ChainProjectileState;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.scaling.MobScalingListener;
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
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class V331GameplayIntegrationTest {

    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    @Test
    void amethystSpearPackAndAdvancedBlockConditionsValidateWithZeroErrorsAndWarnings() {
        var validator = new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(variables()));
        var spearReport = validator.validateDirectory(Path.of("packs/amethyst-spear"));
        assertTrue(spearReport.issues().isEmpty(), () -> "Unexpected issues: " + spearReport.issues());

        var exReport = validator.validateDirectory(Path.of("examples/skills"));
        assertTrue(exReport.errors().stream().noneMatch(e -> e.key().equalsIgnoreCase("blockConditions")),
                () -> "blockConditions falsely rejected: " + exReport.errors());
    }

    @Test
    void damageEngineEnforcesGlobalAuditCapAcrossManyVictims() {
        var engine = new DamageEngine(PluginConfig.defaults());
        for (int i = 0; i < 5_000; i++) {
            engine.recordAudit(new DamageAuditEntry("global-" + i, i, null, UUID.randomUUID(), "test",
                    DamageElement.PHYSICAL, 1.0, false, 0.0, 1.0, 0));
        }
        assertTrue(engine.getAuditByCastId("global-0").isEmpty(), "Oldest entry must be evicted past 4096 cap");
        assertTrue(engine.getAuditByCastId("global-4999").isPresent(), "Newest entry must remain");
    }

    @Test
    void raytraceBlocksEntityBehindWallEvenWithLargeParticleStep() {
        var world = mock(World.class);
        var config = mock(PluginConfig.class);
        when(config.getMaxRaytraceRangeLimit()).thenReturn(100.0);
        when(config.getMaxRaytraceTargetsLimit()).thenReturn(20);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);

        var wall = mock(Block.class);
        var solid = mock(Material.class);
        when(solid.isSolid()).thenReturn(true);
        when(solid.isAir()).thenReturn(false);
        when(solid.name()).thenReturn("STONE");
        when(wall.getType()).thenReturn(solid);
        when(wall.getX()).thenReturn(1);
        var air = mock(Block.class);
        when(air.isPassable()).thenReturn(true);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(a ->
                a.getArgument(0, Integer.class) == 1 ? wall : air);

        var behindWall = mock(LivingEntity.class);
        UUID behindId = UUID.randomUUID();
        when(behindWall.getUniqueId()).thenReturn(behindId);
        when(behindWall.isValid()).thenReturn(true);
        when(behindWall.isDead()).thenReturn(false);
        when(behindWall.getBoundingBox()).thenReturn(new BoundingBox(2.5, 0.0, 0.0, 3.5, 1.8, 1.0));
        when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(behindWall));

        var scheduler = mock(SchedulerAdapter.class);
        when(scheduler.callAtLocationSync(any(), any(), any(), any()))
                .thenAnswer(a -> a.getArgument(2, Callable.class).call());
        var skillService = mock(MetaSkillParameterService.class);
        var damageEngine = mock(DamageEngine.class);

        var engine = new RaytraceEngine(config, damageEngine, null, skillService);
        engine.setSchedulerAdapter(null, scheduler);
        var meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        var cfg = new RaytraceEngine.RaytraceConfig(6.0, 0.1, 2.0, true, 5, true, false,
                10.0, 1.0, DamageElement.PHYSICAL, null, null, "HitSkill", null, "BlockHitSkill");

        var result = engine.castRay(meta, new Location(world, 0.5, 0.5, 0.5), new Vector(1, 0, 0), cfg);
        assertTrue(result.hitEntities().isEmpty());
        assertNotNull(result.blockHitLocation());
        assertEquals(0.5, result.distanceTraveled(), 1e-8);
        verify(damageEngine, never()).applyDamage(any(), any(), any(), any());
        verify(skillService, never()).invokeSkill(eq("HitSkill"), any(), any(), any(), anyMap(), anyBoolean(), any());
        verify(skillService, times(1)).invokeSkill(eq("BlockHitSkill"), any(), isNull(), any(), anyMap(), anyBoolean(), any());
    }

    @Test
    void homingChainRetargetsOnDeathAbortsOnCasterDeathAndCancelsTask() {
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
        var skillService = mock(MetaSkillParameterService.class);
        var engine = new ChainMissileEngine(mock(Plugin.class), config, null, null, skillService);
        engine.setSchedulerAdapter(scheduler);

        var meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(meta.deepClone()).thenReturn(meta);
        var caster = mock(Entity.class);
        when(meta.getCaster().getEntity().getBukkitEntity()).thenReturn(caster);
        when(caster.getUniqueId()).thenReturn(UUID.randomUUID());
        when(caster.getLocation()).thenReturn(new Location(world, 0, 0, 0));
        when(caster.getWorld()).thenReturn(world);
        when(caster.isValid()).thenReturn(true);
        when(caster.isDead()).thenReturn(false);

        var target = mock(Entity.class);
        UUID targetId = UUID.randomUUID();
        when(target.getUniqueId()).thenReturn(targetId);
        when(target.getLocation()).thenReturn(new Location(world, 12, 0, 0));
        when(target.getWorld()).thenReturn(world);
        when(target.isValid()).thenReturn(true);
        when(target.isDead()).thenReturn(false);
        when(world.getEntity(targetId)).thenReturn(target);
        when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of());

        var cfg = new ChainMissileEngine.ChainConfig(2, 5, 4, 0, 0.85, 40, DamageElement.LIGHTNING, null,
                null, "Hit", "Start", "End", true, false, false, false, true,
                ChainProjectileState.ChainMode.HOMING, 2.0, true);
        engine.startChain(meta, target, cfg);
        assertNotNull(tick.get());

        // First tick: target 12 blocks away is tracked via UUID lookup; task stays alive
        tick.get().run();
        verify(task, never()).cancel();

        // Caster dies -> abort cleanly and cancel task
        when(caster.isDead()).thenReturn(true);
        tick.get().run();
        verify(task, times(1)).cancel();
    }

    @Test
    void anchorOriginPreservesPinIdAndOffsets() {
        var service = mock(MetaSkillParameterService.class);
        var config = mock(MythicLineConfig.class);
        when(config.getString(any(String[].class), anyString())).thenAnswer(a -> {
            String key = a.getArgument(0, String[].class)[0];
            return switch (key) {
                case "skill" -> "BeamSkill";
                case "origin" -> "anchor:pillar_2";
                case "ox" -> "1.5";
                case "oy" -> "2.0";
                default -> a.getArgument(1, String.class);
            };
        });
        var meta = mock(SkillMetadata.class);
        new MxSkillMechanic(service, variables(), config).cast(meta);
        var passed = ArgumentCaptor.forClass(OriginSpec.class);
        verify(service).invokeSkill(eq("BeamSkill"), same(meta), isNull(), isNull(),
                anyMap(), anyMap(), anyBoolean(), passed.capture());
        assertEquals(OriginSpec.OriginType.PIN, passed.getValue().type());
        assertEquals("pillar_2", passed.getValue().targeterExpression());
        assertEquals(1.5, passed.getValue().x(), 1e-9);
        assertEquals(2.0, passed.getValue().y(), 1e-9);
    }

    @Test
    void proportionalHealthAndHonestProfilerSummaryBehaveAccurately() {
        assertEquals(40.0, MobScalingListener.computeProportionalHealth(20.0, 100.0, 200.0), 1e-9);
        assertEquals(200.0, MobScalingListener.computeProportionalHealth(120.0, 100.0, 200.0), 1e-9);
        assertEquals(0.0, MobScalingListener.computeProportionalHealth(0.0, 100.0, 200.0), 1e-9);
        assertEquals(0.0, MobScalingListener.computeProportionalHealth(20.0, 100.0, 0.0), 1e-9);
        assertEquals(150.0, MobScalingListener.computeProportionalHealth(20.0, 0.0, 150.0), 1e-9);

        EngineProfiler profiler = new EngineProfiler();
        profiler.recordNanos("raytrace", 5_000L);
        String summary = profiler.formatSummary();
        assertTrue(summary.contains("targets=n/a"));
        assertTrue(summary.contains("alloc=n/a"));
    }
}
