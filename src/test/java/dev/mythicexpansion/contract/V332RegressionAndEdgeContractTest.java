package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.damage.DamageAuditEntry;
import dev.mythicexpansion.modules.damage.DamageCalculationRequest;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.damage.DamageModifierProfile;
import dev.mythicexpansion.modules.damage.MythicDamageListener;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.ChainProjectileState;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.scaling.MobScalingListener;
import dev.mythicexpansion.modules.scaling.ScalingEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxExecMechanic;
import dev.mythicexpansion.modules.skill.MxMathMechanic;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.adapters.AbstractWorld;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.damage.DamageMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicDamageEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class V332RegressionAndEdgeContractTest {

    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    private static PackValidatorEngine validator() {
        return new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(variables()));
    }

    private static World mockWorldWithSolidPredicate(java.util.function.Predicate<int[]> isSolidVoxel) {
        World w = mock(World.class);
        when(w.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        Material stone = mock(Material.class);
        when(stone.isSolid()).thenReturn(true);
        when(stone.isAir()).thenReturn(false);
        when(stone.name()).thenReturn("STONE");
        Block wall = mock(Block.class);
        when(wall.getType()).thenReturn(stone);
        Block air = mock(Block.class);
        when(air.isPassable()).thenReturn(true);
        when(w.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(a -> {
            int bx = a.getArgument(0, Integer.class);
            int by = a.getArgument(1, Integer.class);
            int bz = a.getArgument(2, Integer.class);
            return isSolidVoxel.test(new int[]{bx, by, bz}) ? wall : air;
        });
        return w;
    }

    private static LivingEntity mockMob(World world, double x, double y, double z) {
        LivingEntity e = mock(LivingEntity.class);
        UUID id = UUID.randomUUID();
        when(e.getUniqueId()).thenReturn(id);
        when(e.isValid()).thenReturn(true);
        when(e.isDead()).thenReturn(false);
        when(e.getWorld()).thenReturn(world);
        when(e.getLocation()).thenReturn(new Location(world, x, y, z));
        when(e.getEyeLocation()).thenReturn(new Location(world, x, y + 1.6, z));
        when(e.getBoundingBox()).thenReturn(new BoundingBox(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3));
        when(world.getEntity(id)).thenReturn(e);
        return e;
    }

    private static RaytraceEngine newRaytraceEngine(DamageEngine damage, MetaSkillParameterService skillService) {
        var scheduler = mock(SchedulerAdapter.class);
        when(scheduler.callAtLocationSync(any(), any(), any(), any()))
                .thenAnswer(a -> a.getArgument(2, Callable.class).call());
        var engine = new RaytraceEngine(PluginConfig.defaults(), damage, null, skillService);
        engine.setSchedulerAdapter(null, scheduler);
        return engine;
    }

    private static RaytraceEngine.RaytraceConfig rayCfg(double range, double width, boolean penetrate, int maxTargets) {
        return new RaytraceEngine.RaytraceConfig(range, width, 0.25, penetrate, maxTargets, true, false,
                10, 1, DamageElement.PHYSICAL, null, null, "OnHit", "", "OnBlock");
    }

    // -------------------------------------------------------------------------
    // Issue 1: Wide-beam raytrace occlusion & LOS edge cases
    // -------------------------------------------------------------------------

    @Test
    void raytraceWideBeamHandlesFrontBehindEdgeDiagonalAndSlotPriority() {
        // Wall at x=1, z in [0, 0] (i.e. x in [1,2], z in [0,1]).
        World w = mockWorldWithSolidPredicate(v -> v[0] == 1 && v[2] == 0);
        LivingEntity inFront = mockMob(w, 0.8, 0.0, 0.5);   // x in [0.5, 1.1] -> starts before wall
        LivingEntity behind = mockMob(w, 2.4, 0.0, 0.5);    // occluded behind wall
        LivingEntity edgeExposed = mockMob(w, 2.4, 0.0, 1.5); // x in [2.1,2.7], z in [1.2,1.8] past edge

        DamageEngine damage = mock(DamageEngine.class);
        MetaSkillParameterService skills = mock(MetaSkillParameterService.class);
        RaytraceEngine engine = newRaytraceEngine(damage, skills);

        // 1a. Target in front of wall is hit by both narrow and wide beams.
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(inFront));
        var frontNarrow = engine.castRay(null, new Location(w, 0.0, 0.5, 0.5), new Vector(1, 0, 0), rayCfg(8, 0.25, false, 1));
        var frontWide = engine.castRay(null, new Location(w, 0.0, 0.5, 0.5), new Vector(1, 0, 0), rayCfg(8, 1.25, false, 1));
        assertEquals(List.of(inFront), frontNarrow.hitEntities());
        assertEquals(List.of(inFront), frontWide.hitEntities());

        // 1b. Wide beam in open air still hits off-center target.
        World open = mockWorldWithSolidPredicate(v -> false);
        LivingEntity offCenter = mockMob(open, 4.0, 0.0, 1.2); // z in [0.9, 1.5], beam at z=0.5
        when(open.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(offCenter));
        var openWide = engine.castRay(null, new Location(open, 0.0, 0.5, 0.5), new Vector(1, 0, 0), rayCfg(8, 0.8, false, 1));
        assertEquals(List.of(offCenter), openWide.hitEntities());

        // 1c. Partial wall edge: exposed target beside wall edge is hit, occluded behind wall is NOT.
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(behind, edgeExposed));
        var edgeRes = engine.castRay(null, new Location(w, 0.0, 0.5, 1.5), new Vector(1, 0, 0), rayCfg(8, 1.25, true, 5));
        assertEquals(List.of(edgeExposed), edgeRes.hitEntities());

        // 1d. Occluded target behind wall cannot steal maxTargets=1 slot from valid closer target.
        clearInvocations(damage, skills);
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(behind, inFront));
        var slotRes = engine.castRay(null, new Location(w, 0.0, 0.5, 0.5), new Vector(1, 0, 0), rayCfg(8, 1.25, false, 1));
        assertEquals(List.of(inFront), slotRes.hitEntities());
        verify(damage, never()).applyDamage(any(), same(behind), any(), any());
        verify(damage, times(1)).applyDamage(any(), same(inFront), any(), any());

        // 1e. Diagonal shot: blocked when wall intersects LOS, hits when diagonal clears wall.
        World diagWall = mockWorldWithSolidPredicate(v -> v[0] == 2 && v[2] == 2);
        LivingEntity diagTarget = mockMob(diagWall, 3.5, 0.0, 3.5);
        when(diagWall.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(diagTarget));
        var diagBlocked = engine.castRay(null, new Location(diagWall, 0.5, 0.5, 0.5), new Vector(1, 0, 1), rayCfg(10, 1.25, false, 1));
        assertTrue(diagBlocked.hitEntities().isEmpty());

        LivingEntity diagTargetClear = mockMob(diagWall, 2.5, 0.0, 4.5);
        when(diagWall.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(diagTargetClear));
        var diagClear = engine.castRay(null, new Location(diagWall, 0.5, 0.5, 2.5), new Vector(1, 0, 1), rayCfg(10, 0.6, false, 1));
        assertEquals(List.of(diagTargetClear), diagClear.hitEntities());

        // 1f. Pure traceContinuous with wide beam respects solidBlocks occlusion.
        UUID behindId = UUID.randomUUID();
        UUID clearId = UUID.randomUUID();
        var cont = RaytraceEngine.traceContinuous(
                new Vector(0.5, 0.5, 0.5),
                new Vector(1.0, 0.0, 0.0),
                8.0,
                1.25,
                true,
                5,
                List.of(
                        new RaytraceEngine.RayEntityCandidate(behindId, new BoundingBox(2.1, 0, 0.2, 2.7, 1.8, 0.8), true),
                        new RaytraceEngine.RayEntityCandidate(clearId, new BoundingBox(0.6, 0, 0.2, 0.9, 1.8, 0.8), true)
                ),
                List.of(new BoundingBox(1.0, 0.0, 0.0, 2.0, 2.0, 1.0))
        );
        assertEquals(1, cont.hits().size());
        assertEquals(clearId, cont.hits().get(0).entityId());
    }

    // -------------------------------------------------------------------------
    // Issue 2: Homing chain lazy impact-centered search & retargeting
    // -------------------------------------------------------------------------

    @Test
    void homingChainQueriesLazilyAtImpactOrRetargetAndFiresEndOnce() {
        World w = mock(World.class);
        when(w.getName()).thenReturn("world");
        LivingEntity a = mockMob(w, 6, 0, 0.5);
        LivingEntity b = mockMob(w, 10.5, 0, 0.5);
        LivingEntity c = mockMob(w, 14.5, 0, 0.5);
        List<LivingEntity> allMobs = List.of(a, b, c);
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenAnswer(call -> {
                    Location p = call.getArgument(0);
                    double r = call.getArgument(1);
                    return allMobs.stream()
                            .filter(m -> m.isValid() && !m.isDead())
                            .filter(m -> Math.abs(m.getLocation().getX() - p.getX()) <= r + 1e-6)
                            .toList();
                });

        Entity caster = mock(Entity.class);
        when(caster.getWorld()).thenReturn(w);
        when(caster.getUniqueId()).thenReturn(UUID.randomUUID());
        when(caster.isValid()).thenReturn(true);
        when(caster.getLocation()).thenReturn(new Location(w, 0, 1.6, 0.5));
        SkillMetadata meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(meta.deepClone()).thenReturn(meta);
        when(meta.getCaster().getEntity().getBukkitEntity()).thenReturn(caster);

        AtomicReference<Runnable> tick = new AtomicReference<>();
        AtomicBoolean cancelled = new AtomicBoolean();
        SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(call -> {
            tick.set(call.getArgument(1));
            return (SchedulerAdapter.CancellableTask) () -> cancelled.set(true);
        });
        DamageEngine damage = mock(DamageEngine.class);
        MetaSkillParameterService skillService = mock(MetaSkillParameterService.class);
        ChainMissileEngine engine = new ChainMissileEngine(mock(Plugin.class), PluginConfig.defaults(), damage, null, skillService);
        engine.setSchedulerAdapter(scheduler);

        // High speed (6.0): hits A on tick 1, searches near A (x=6, r=5) -> finds B at 10.5 (edge).
        var cfg = new ChainMissileEngine.ChainConfig(3, 5.0, 0, 10, 0.85, 60, DamageElement.LIGHTNING,
                null, null, "", "", "EndSkill", true, false, false, false, true,
                ChainProjectileState.ChainMode.HOMING, 6.0, true);
        engine.startChain(meta, a, cfg);

        tick.get().run(); // hits A at x=6, queries around x=6, locks B
        verify(w, times(1)).getNearbyEntities(any(Location.class), eq(5.0), eq(5.0), eq(5.0));
        verify(damage).applyDamage(same(caster), same(a), any(), any());

        // Mid-flight death of B -> retargets lazily at current position (x=6) -> finds C?
        // Move projectile closer by running no extra search while B is alive? With speed 6.0, B is 4.5 away,
        // so test a slower flight tick with zero nearby calls separately below.
        when(b.isDead()).thenReturn(true);
        tick.get().run(); // B dead -> retarget from x=6, radius 5 doesn't reach C at 14.5 -> finishes cleanly once
        assertTrue(cancelled.get());
        // Calling tick again after end must NOT invoke EndSkill a second time
        tick.get().run();
        verify(skillService, times(1)).invokeSkill(eq("EndSkill"), any(), any(), any(), anyMap(), anyBoolean(), any());
        verify(damage, never()).applyDamage(same(caster), same(b), any(), any());
    }

    @Test
    void homingChainSkipsNearbyQueriesDuringNormalFlightAndRetargetsFromFlightPosition() {
        World w = mock(World.class);
        when(w.getName()).thenReturn("world");
        LivingEntity a = mockMob(w, 10, 0, 0.5);
        LivingEntity b = mockMob(w, 10, 0, 4.5); // within r=5 of flight position x=10 and x=8
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenAnswer(call -> {
                    Location p = call.getArgument(0);
                    double r = call.getArgument(1);
                    return List.of(a, b).stream()
                            .filter(m -> !m.isDead() && m.getEyeLocation().toVector().distanceSquared(p.toVector()) <= r * r + 1e-6)
                            .toList();
                });

        Entity caster = mock(Entity.class);
        when(caster.getWorld()).thenReturn(w);
        when(caster.getUniqueId()).thenReturn(UUID.randomUUID());
        when(caster.isValid()).thenReturn(true);
        when(caster.getLocation()).thenReturn(new Location(w, 0, 1.6, 0.5));
        SkillMetadata meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(meta.deepClone()).thenReturn(meta);
        when(meta.getCaster().getEntity().getBukkitEntity()).thenReturn(caster);

        AtomicReference<Runnable> tick = new AtomicReference<>();
        AtomicBoolean cancelled = new AtomicBoolean();
        SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(call -> {
            tick.set(call.getArgument(1));
            return (SchedulerAdapter.CancellableTask) () -> cancelled.set(true);
        });
        DamageEngine damage = mock(DamageEngine.class);
        ChainMissileEngine engine = new ChainMissileEngine(mock(Plugin.class), PluginConfig.defaults(), damage, null, null);
        engine.setSchedulerAdapter(scheduler);

        var cfg = new ChainMissileEngine.ChainConfig(2, 5.0, 0, 10, 0.85, 60, DamageElement.LIGHTNING,
                null, null, "", "", "", true, false, false, false, true,
                ChainProjectileState.ChainMode.HOMING, 2.5, true);
        engine.startChain(meta, a, cfg);

        // 3 normal flight ticks (x=2.5, x=5.0, x=7.5): zero getNearbyEntities calls!
        tick.get().run();
        tick.get().run();
        tick.get().run();
        verify(w, never()).getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble());

        // A dies mid-flight when projectile is at x=7.5 -> single retarget query finds B at (10, 1.6, 4.5) (dist ~4.71 <= 5)
        when(a.isDead()).thenReturn(true);
        tick.get().run();
        verify(w, times(1)).getNearbyEntities(any(Location.class), eq(5.0), eq(5.0), eq(5.0));

        for (int i = 0; i < 6 && !cancelled.get(); i++) tick.get().run();
        assertTrue(cancelled.get());
        verify(damage, never()).applyDamage(same(caster), same(a), any(), any());
        verify(damage).applyDamage(same(caster), same(b), any(), any());
    }

    // -------------------------------------------------------------------------
    // Issue 3: PackValidatorEngine scoped conditions & examples discovery
    // -------------------------------------------------------------------------

    @Test
    void validatorScopesConditionsPerComponentAndValidatesExamplesAndSpearPack(@TempDir Path root) throws IOException {
        Path skills = Files.createDirectories(root.resolve("Skills"));
        Files.writeString(skills.resolve("cases.yml"), """
                ValidMixed:
                  Skills:
                    - mxProjectile{hitConditions="isLiving";blockConditions="solid";stopConditions="y<10"} @mxLocationsInRadius{r=4;cond="passable AND y>=60"}
                BadEntity:
                  Skills:
                    - mxProjectile{hitConditions="bogusEntityPred"} @mxLocationsInRadius{r=4;cond="passable"}
                BadLocation:
                  Skills:
                    - mxProjectile{hitConditions="isLiving"} @mxLocationsInRadius{r=4;cond="isLiving"}
                BadBlockCond:
                  Skills:
                    - mxProjectile{blockConditions="isLiving"} @target
                """);
        var report = validator().validateDirectory(root);
        assertEquals(3, report.errors().size(), () -> "Expected 3 errors, got: " + report.errors());
        assertTrue(report.errors().stream().anyMatch(e -> e.key().equalsIgnoreCase("hitConditions") && e.message().contains("bogusEntityPred")));
        assertTrue(report.errors().stream().anyMatch(e -> e.key().equalsIgnoreCase("cond") && e.message().contains("isLiving")));
        assertTrue(report.errors().stream().anyMatch(e -> e.key().equalsIgnoreCase("blockConditions") && e.message().contains("isLiving")));

        // Entire examples/ directory validates with zero errors (discovers RingPointImpact inline).
        var examplesReport = validator().validateDirectory(Path.of("examples"));
        assertTrue(examplesReport.errors().isEmpty(), () -> "Unexpected errors in examples/: " + examplesReport.errors());
        assertTrue(examplesReport.discoveredSkills().contains("RingPointImpact"));

        // Amethyst Spear pack remains 18 skills, 2 weapons, 0 errors, 0 warnings.
        var spearReport = validator().validateDirectory(Path.of("packs/amethyst-spear"));
        assertEquals(18, spearReport.discoveredSkills().size());
        assertEquals(2, spearReport.discoveredWeapons().size());
        assertTrue(spearReport.issues().isEmpty(), () -> "Unexpected issues in spear pack: " + spearReport.issues());
    }

    // -------------------------------------------------------------------------
    // Issue 4: Unified PIN origin handling across mxOrigin, mxExec, mxSkill
    // -------------------------------------------------------------------------

    @Test
    void pinOriginsHonorOffsetsMissingCancelSameWorldAndFallbackAcrossAllMechanics() {
        PinEngine pinEngine = new PinEngine(null);
        pinEngine.setLocation("altar", "world", 10.0, 64.0, 20.0);
        pinEngine.setLocation("nether_pin", "world_nether", 50.0, 70.0, 50.0);

        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Entity caster = mock(Entity.class);
        when(caster.getWorld()).thenReturn(world);
        when(caster.getLocation()).thenReturn(new Location(world, 3.0, 65.0, 4.0));
        SkillCaster skillCaster = mock(SkillCaster.class);
        AbstractEntity absCaster = mock(AbstractEntity.class);
        when(absCaster.getBukkitEntity()).thenReturn(caster);
        when(skillCaster.getEntity()).thenReturn(absCaster);

        SkillMetadata meta = mock(SkillMetadata.class);
        AbstractLocation prev = new AbstractLocation((AbstractWorld) null, 11, 12, 13);
        when(meta.getCaster()).thenReturn(skillCaster);
        when(meta.getOrigin()).thenReturn(prev);
        when(meta.deepClone()).thenReturn(meta);

        // 4a. mxOrigin with existing pin + offsets (x=1, y=2, z=-3, forward=0)
        var okCfg = mockLineConfig(Map.of("type", "pin:altar", "ox", "1", "oy", "2", "oz", "-3", "onEmptyOrigin", "CANCEL"));
        var mxOriginOk = new MxMathMechanic.MxOriginMechanic(variables(), pinEngine, okCfg);
        try (var adapter = mockStatic(BukkitAdapter.class)) {
            var adaptedCap = ArgumentCaptor.forClass(Location.class);
            adapter.when(() -> BukkitAdapter.adapt(adaptedCap.capture())).thenReturn(prev);
            assertEquals(SkillResult.SUCCESS, mxOriginOk.cast(meta));
            assertEquals(11.0, adaptedCap.getValue().getX(), 1e-6);
            assertEquals(66.0, adaptedCap.getValue().getY(), 1e-6);
            assertEquals(17.0, adaptedCap.getValue().getZ(), 1e-6);
            verify(meta).setMetadata(MythicMobsContextBuilder.CUSTOM_ORIGIN_SET_KEY, Boolean.TRUE);
        }

        // 4b. Deleted pin + CANCEL leaves metadata untouched
        clearInvocations(meta);
        pinEngine.remove("altar");
        var cancelCfg = mockLineConfig(Map.of("type", "pin:altar", "onEmptyOrigin", "CANCEL"));
        var mxOriginCancel = new MxMathMechanic.MxOriginMechanic(variables(), pinEngine, cancelCfg);
        assertEquals(SkillResult.INVALID_TARGET, mxOriginCancel.cast(meta));
        verify(meta, never()).setOrigin(any(AbstractLocation.class));
        verify(meta, never()).setMetadata(anyString(), any());

        // 4c. Cross-world pin + sameWorld=true + CANCEL
        var sameWorldCancelCfg = mockLineConfig(Map.of("type", "pin:nether_pin", "sameWorld", "true", "onEmptyOrigin", "CANCEL"));
        var mxOriginSameWorld = new MxMathMechanic.MxOriginMechanic(variables(), pinEngine, sameWorldCancelCfg);
        assertEquals(SkillResult.INVALID_TARGET, mxOriginSameWorld.cast(meta));

        // 4d. Cross-world pin + sameWorld=true + FALLBACK_CASTER
        var fbCasterCfg = mockLineConfig(Map.of("type", "pin:nether_pin", "sameWorld", "true", "onEmptyOrigin", "FALLBACK_CASTER"));
        var mxOriginFb = new MxMathMechanic.MxOriginMechanic(variables(), pinEngine, fbCasterCfg);
        try (var adapter = mockStatic(BukkitAdapter.class)) {
            var adaptedCap = ArgumentCaptor.forClass(Location.class);
            adapter.when(() -> BukkitAdapter.adapt(adaptedCap.capture())).thenReturn(prev);
            assertEquals(SkillResult.SUCCESS, mxOriginFb.cast(meta));
            assertEquals(3.0, adaptedCap.getValue().getX(), 1e-6);
            assertEquals(65.0, adaptedCap.getValue().getY(), 1e-6);
            assertEquals(4.0, adaptedCap.getValue().getZ(), 1e-6);
        }

        // 4e. mxExec with missing pin + CANCEL aborts before looking up mechanic / mutating metadata
        clearInvocations(meta);
        when(absCaster.getLocation()).thenReturn(prev);
        var execCfg = mockLineConfig(Map.of("line", "damage{amount=5}", "origin", "pin:absent", "onEmptyOrigin", "CANCEL"));
        var mxExec = new MxExecMechanic(variables(), new TargeterConditionEvaluator(variables()), pinEngine, execCfg);
        try (var adapter = mockStatic(BukkitAdapter.class)) {
            adapter.when(() -> BukkitAdapter.adapt(any(AbstractLocation.class)))
                    .thenReturn(new Location(world, 3.0, 65.0, 4.0));
            assertEquals(SkillResult.INVALID_TARGET, mxExec.cast(meta));
        }
        verify(meta, never()).deepClone();

        // 4f. MetaSkillParameterService honors deleted pin & sameWorld CANCEL
        MetaSkillParameterService service = new MetaSkillParameterService(variables());
        service.setPinEngine(pinEngine);
        assertNull(service.prepareChildMetadata(meta, null, null, Map.of(), true,
                OriginSpec.parse("pin:altar", null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", false)));
        assertNull(service.prepareChildMetadata(meta, null, null, Map.of(), true,
                OriginSpec.parse("pin:nether_pin", null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", true)));
    }

    private static MythicLineConfig mockLineConfig(Map<String, String> values) {
        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), anyString())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) return values.get(k);
            }
            return call.getArgument(1);
        });
        when(cfg.getBoolean(any(String[].class), anyBoolean())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) return Boolean.parseBoolean(values.get(k));
            }
            return call.getArgument(1);
        });
        return cfg;
    }

    // -------------------------------------------------------------------------
    // Follow-up: MobScalingListener.onEntityTeleport & DamageAuditEntry
    // -------------------------------------------------------------------------

    @Test
    void teleportScalingPreservesProportionalHealthAndRespectsCancellation() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("scaling.enabled", true);
        yaml.set("scaling.worlds.world_a.health-equation", "base");
        yaml.set("scaling.worlds.world_b.health-equation", "base * 2");
        yaml.set("scaling.min-health", 1.0);
        yaml.set("scaling.max-health", 10_000.0);
        PluginConfig cfg = PluginConfig.load(yaml, null);
        MobScalingListener listener = new MobScalingListener(new ScalingEngine(ExpressionEngine.defaultEngine(), cfg));

        World worldA = mock(World.class);
        when(worldA.getName()).thenReturn("world_a");
        World worldB = mock(World.class);
        when(worldB.getName()).thenReturn("world_b");

        double[] maxHp = {100.0};
        double[] hp = {20.0};
        LivingEntity mob = mock(LivingEntity.class);
        when(mob.getUniqueId()).thenReturn(UUID.randomUUID());
        when(mob.getWorld()).thenReturn(worldA);
        when(mob.getHealth()).thenAnswer(a -> hp[0]);
        doAnswer(a -> { hp[0] = a.getArgument(0, Double.class); return null; }).when(mob).setHealth(anyDouble());
        AttributeInstance maxAttr = mock(AttributeInstance.class);
        when(maxAttr.getBaseValue()).thenAnswer(a -> maxHp[0]);
        when(maxAttr.getValue()).thenAnswer(a -> maxHp[0]);
        doAnswer(a -> { maxHp[0] = a.getArgument(0, Double.class); return null; }).when(maxAttr).setBaseValue(anyDouble());
        try (var regStatic = mockStatic(io.papermc.paper.registry.RegistryAccess.class)) {
            io.papermc.paper.registry.RegistryAccess fakeAccess = (io.papermc.paper.registry.RegistryAccess) java.lang.reflect.Proxy.newProxyInstance(
                    io.papermc.paper.registry.RegistryAccess.class.getClassLoader(),
                    new Class<?>[]{io.papermc.paper.registry.RegistryAccess.class},
                    (proxy, method, args) -> {
                        if ("getRegistry".equals(method.getName()) && args != null && args.length == 1) {
                            boolean isAttr = (args[0] instanceof io.papermc.paper.registry.RegistryKey<?> key
                                    && "attribute".equalsIgnoreCase(key.key().value()))
                                    || args[0] == Attribute.class;
                            Class<?> entryClass = isAttr
                                    ? Attribute.class
                                    : (args[0] instanceof Class<?> cls && cls.isInterface() ? cls : org.bukkit.Keyed.class);
                            return java.lang.reflect.Proxy.newProxyInstance(
                                    org.bukkit.Registry.class.getClassLoader(),
                                    new Class<?>[]{org.bukkit.Registry.class},
                                    (rProxy, rMethod, rArgs) -> switch (rMethod.getName()) {
                                        case "getOrThrow", "get" -> java.lang.reflect.Proxy.newProxyInstance(
                                                entryClass.getClassLoader(),
                                                new Class<?>[]{entryClass},
                                                (eProxy, eMethod, eArgs) -> switch (eMethod.getName()) {
                                                    case "getKey", "key" -> rArgs != null && rArgs.length > 0 ? rArgs[0] : null;
                                                    case "toString" -> isAttr ? "mock_attr:" + (rArgs != null && rArgs.length > 0 ? rArgs[0] : "") : "mock_entry";
                                                    case "hashCode" -> System.identityHashCode(eProxy);
                                                    case "equals" -> eProxy == (eArgs != null && eArgs.length > 0 ? eArgs[0] : null);
                                                    default -> null;
                                                });
                                        case "iterator" -> java.util.Collections.emptyIterator();
                                        case "stream" -> java.util.stream.Stream.empty();
                                        default -> null;
                                    });
                        }
                        return null;
                    });
            regStatic.when(io.papermc.paper.registry.RegistryAccess::registryAccess).thenReturn(fakeAccess);
            when(mob.getAttribute(Attribute.MAX_HEALTH)).thenReturn(maxAttr);

            // Spawn in world_a (100/100) then wound to 20/100 HP before teleporting.
            listener.applyToEntity(mob, "WoundedMob", 1.0, 1.0, "world_a", 0.0, false);
            hp[0] = 20.0;

            // Cancelled teleport keeps 20/100 unchanged.
            EntityTeleportEvent cancelled = new EntityTeleportEvent(mob, new Location(worldA, 0, 64, 0), new Location(worldB, 0, 64, 0));
            cancelled.setCancelled(true);
            listener.onEntityTeleport(cancelled);
            assertEquals(100.0, maxHp[0], 1e-9);
            assertEquals(20.0, hp[0], 1e-9);

            // Allowed teleport scales 20/100 -> 40/200.
            EntityTeleportEvent allowed = new EntityTeleportEvent(mob, new Location(worldA, 0, 64, 0), new Location(worldB, 0, 64, 0));
            listener.onEntityTeleport(allowed);
            assertEquals(200.0, maxHp[0], 1e-9);
            assertEquals(40.0, hp[0], 1e-9);
        }
    }

    @Test
    void damageAuditDistinguishesMeasuredZeroArmorMitigationAndUnmeasuredEvents() {
        DamageEngine engine = new DamageEngine(PluginConfig.defaults(), () -> 2_000L);
        UUID victimId = UUID.randomUUID();
        double[] hp = {50.0};
        LivingEntity armored = mock(LivingEntity.class);
        when(armored.getUniqueId()).thenReturn(victimId);
        when(armored.isValid()).thenReturn(true);
        when(armored.isDead()).thenReturn(false);
        when(armored.getHealth()).thenAnswer(a -> hp[0]);
        // Simulate 60% armor reduction on damage(10) -> HP drops by 4.
        doAnswer(a -> { hp[0] = Math.max(0.0, hp[0] - (a.getArgument(0, Double.class) * 0.4)); return null; })
                .when(armored).damage(anyDouble(), nullable(Entity.class));

        var armoredReq = new DamageCalculationRequest(
                10.0, DamageElement.PHYSICAL, 1.0, 0.0, 1.5,
                false, false, false, null, victimId, "test",
                Map.of(), Map.of(), Set.of(), "cast-armor"
        );
        engine.applyDamage(null, armored, armoredReq, null);
        DamageAuditEntry armorAudit = engine.getAuditByCastId("cast-armor").orElseThrow();
        assertTrue(armorAudit.isActualHealthLostMeasured());
        assertEquals(10.0, armorAudit.computedDamage(), 1e-9);
        assertEquals(4.0, armorAudit.actualHealthLost(), 1e-9);

        // External plugin cancels damage: victim.damage leaves HP unchanged -> measured 0.0 loss.
        doNothing().when(armored).damage(anyDouble(), nullable(Entity.class));
        var extCancelReq = new DamageCalculationRequest(
                10.0, DamageElement.PHYSICAL, 1.0, 0.0, 1.5,
                false, false, false, null, victimId, "test",
                Map.of(), Map.of(), Set.of(), "cast-ext-cancel"
        );
        engine.applyDamage(null, armored, extCancelReq, null);
        DamageAuditEntry extCancelAudit = engine.getAuditByCastId("cast-ext-cancel").orElseThrow();
        assertTrue(extCancelAudit.isActualHealthLostMeasured());
        assertEquals(0.0, extCancelAudit.actualHealthLost(), 1e-9);

        // MythicDamageListener records UNMEASURED_HEALTH_LOSS when not cancelled, and measured 0.0 when blocked/immune.
        MythicDamageListener listener = new MythicDamageListener(engine, null);
        AbstractEntity target = mock(AbstractEntity.class);
        UUID eventVictim = UUID.randomUUID();
        when(target.getUniqueId()).thenReturn(eventVictim);
        DamageMetadata dMeta = mock(DamageMetadata.class);
        when(dMeta.getElement()).thenReturn("FIRE");
        when(dMeta.getMultiplier()).thenReturn(1.0);
        MythicDamageEvent event = mock(MythicDamageEvent.class);
        when(event.getTarget()).thenReturn(target);
        when(event.getDamageMetadata()).thenReturn(dMeta);
        when(event.getDamage()).thenReturn(12.0);
        when(event.isCancelled()).thenReturn(false);

        try (var mythic = mockStatic(MythicBukkit.class)) {
            mythic.when(MythicBukkit::inst).thenReturn(null);
            listener.onMythicDamage(event);
            List<DamageAuditEntry> audits = engine.getRecentAudits(eventVictim);
            assertEquals(1, audits.size());
            assertFalse(audits.get(0).isActualHealthLostMeasured());
            assertTrue(Double.isNaN(audits.get(0).actualHealthLost()));

            // Immune profile -> cancelled, measured 0.0
            engine.setEntityProfile(eventVictim, new DamageModifierProfile(
                    Map.of("FIRE", 0.0), Set.of("FIRE"), Map.of()
            ));
            listener.onMythicDamage(event);
            DamageAuditEntry immuneAudit = engine.getRecentAudits(eventVictim).get(0);
            assertTrue(immuneAudit.cancelled());
            assertTrue(immuneAudit.isActualHealthLostMeasured());
            assertEquals(0.0, immuneAudit.actualHealthLost(), 1e-9);
        }
    }
}
