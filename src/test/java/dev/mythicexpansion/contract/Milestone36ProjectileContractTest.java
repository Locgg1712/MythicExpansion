package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ProjectileConfig;
import dev.mythicexpansion.modules.projectile.ProjectileEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.adapters.AbstractWorld;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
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

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone36ProjectileContractTest {

    private static World mockWorldWithWallAtX(int wallX) {
        World w = mock(World.class);
        when(w.getName()).thenReturn("world");
        when(w.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);

        Material stone = mock(Material.class);
        when(stone.isSolid()).thenReturn(true);
        Material air = mock(Material.class);
        when(air.isSolid()).thenReturn(false);

        when(w.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(inv -> {
            int bx = inv.getArgument(0, Integer.class);
            int by = inv.getArgument(1, Integer.class);
            int bz = inv.getArgument(2, Integer.class);
            Block b = mock(Block.class);
            when(b.getX()).thenReturn(bx);
            when(b.getY()).thenReturn(by);
            when(b.getZ()).thenReturn(bz);
            when(b.getWorld()).thenReturn(w);
            when(b.getType()).thenReturn(bx == wallX ? stone : air);
            when(b.getLocation()).thenReturn(new Location(w, bx, by, bz));
            return b;
        });
        return w;
    }

    private static LivingEntity mockMob(World w, double x, double y, double z) {
        LivingEntity e = mock(LivingEntity.class);
        UUID id = UUID.randomUUID();
        when(e.getUniqueId()).thenReturn(id);
        when(e.isValid()).thenReturn(true);
        when(e.isDead()).thenReturn(false);
        when(e.getWorld()).thenReturn(w);
        when(e.getLocation()).thenReturn(new Location(w, x, y, z));
        when(e.getEyeLocation()).thenReturn(new Location(w, x, y + 1.5, z));
        when(e.getBoundingBox()).thenReturn(new BoundingBox(x - 0.35, y, z - 0.35, x + 0.35, y + 1.8, z + 0.35));
        return e;
    }

    private static ProjectileConfig cfg(
            double velocity,
            int maxBounces,
            int piercing,
            boolean homing,
            boolean targetSwitch,
            boolean stopAtBlock,
            int immuneDelayTicks,
            double maxTurnDegPerTick
    ) {
        return new ProjectileConfig(
                velocity, 0.0, maxBounces, 1.0, 1.0, false,
                40, 100.0, piercing, homing, 1.0, 20.0, targetSwitch,
                0.75, 10.0, DamageElement.PHYSICAL, null, null,
                "OnBounce", "OnHit", "OnHitBlock", "", "OnEnd",
                stopAtBlock, true, true, false, false, false, false,
                immuneDelayTicks, null, null, maxTurnDegPerTick
        );
    }

    private static SkillMetadata mockMeta(World w) {
        SkillMetadata meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(meta.deepClone()).thenReturn(meta);
        Entity caster = mock(Entity.class);
        UUID cid = UUID.randomUUID();
        when(caster.getUniqueId()).thenReturn(cid);
        when(caster.getWorld()).thenReturn(w);
        when(caster.getLocation()).thenReturn(new Location(w, 0.5, 64.5, 0.5));
        when(meta.getCaster().getEntity().getUniqueId()).thenReturn(cid);
        when(meta.getCaster().getEntity().getBukkitEntity()).thenReturn(caster);
        return meta;
    }

    @Test
    void steerWithTurnLimitClampsAngularDeflectionAndPreservesSpeed() {
        Vector current = new Vector(2.0, 0.0, 0.0);
        Vector steered = ProjectileEngine.steerWithTurnLimit(current, new Vector(0, 0, 0), new Vector(0, 0, 10), 1.0, 15.0);
        assertEquals(2.0, steered.length(), 1e-6);
        double angleDeg = Math.toDegrees(current.clone().normalize().angle(steered.clone().normalize()));
        assertEquals(15.0, angleDeg, 1e-2);
        assertTrue(steered.getZ() > 0.0);

        // Antiparallel 180-degree target still respects 15-degree turn limit and keeps speed
        Vector anti = ProjectileEngine.steerWithTurnLimit(current, new Vector(0, 0, 0), new Vector(-10, 0, 0), 1.0, 15.0);
        assertEquals(2.0, anti.length(), 1e-6);
        double antiAngle = Math.toDegrees(current.clone().normalize().angle(anti.clone().normalize()));
        assertEquals(15.0, antiAngle, 1e-2);

        // Parallel target keeps exact direction
        Vector parallel = ProjectileEngine.steerWithTurnLimit(current, new Vector(0, 0, 0), new Vector(10, 0, 0), 1.0, 15.0);
        assertEquals(2.0, parallel.getX(), 1e-6);
        assertEquals(0.0, parallel.getZ(), 1e-6);

        // Zero turn limit falls back to unbounded BouncePhysics.steerHoming
        Vector unlimited = ProjectileEngine.steerWithTurnLimit(current, new Vector(0, 0, 0), new Vector(0, 0, 10), 1.0, 0.0);
        assertEquals(2.0, unlimited.getZ(), 1e-5);
    }

    @Test
    void highSpeedProjectileStopsAtThinWallBouncesAccuratelyAndNeverHitsBehindWall() {
        World w = mockWorldWithWallAtX(5);
        Location start = new Location(w, 0.5, 64.5, 0.5);
        Vector delta = new Vector(12.0, 0.0, 0.0);

        // Direct DDA sweep stops at x=5 with normal (-1, 0, 0)
        var hit = ProjectileEngine.sweepFirstSolidBlock(w, start, delta, cfg(12.0, 0, 0, false, false, true, 1, 0.0), null);
        assertNotNull(hit);
        assertEquals(5, hit.block().getX());
        assertEquals(-1.0, hit.normal().getX(), 1e-6);
        assertTrue(hit.hitLocation().getX() <= 5.05);

        // Full launch test: stops at wall, fires OnHitBlock and OnEnd once, does NOT hit mob behind wall at x=7.5.
        LivingEntity behindWall = mockMob(w, 7.5, 64.0, 0.5);
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(behindWall));

        AtomicReference<Runnable> tick = new AtomicReference<>();
        SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(inv -> {
            tick.set(inv.getArgument(1));
            return (SchedulerAdapter.CancellableTask) () -> {};
        });
        DamageEngine damage = mock(DamageEngine.class);
        MetaSkillParameterService skills = mock(MetaSkillParameterService.class);
        var eval = new TargeterConditionEvaluator(new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null));
        ProjectileEngine engine = new ProjectileEngine(mock(Plugin.class), PluginConfig.defaults(), damage, eval, skills);
        engine.setSchedulerAdapter(scheduler);

        try (var adapter = mockStatic(BukkitAdapter.class)) {
            adapter.when(() -> BukkitAdapter.adapt(any(Entity.class))).thenAnswer(inv -> mock(AbstractEntity.class));
            adapter.when(() -> BukkitAdapter.adapt(any(Location.class))).thenAnswer(inv -> {
                Location l = inv.getArgument(0);
                AbstractWorld aw = mock(AbstractWorld.class);
                return new AbstractLocation(aw, l.getX(), l.getY(), l.getZ());
            });

            engine.launch(mockMeta(w), start, new Vector(1, 0, 0), null, cfg(12.0, 0, 0, false, false, true, 1, 0.0));
            tick.get().run();

            verify(damage, never()).applyDamage(any(), same(behindWall), any(), any());
            verify(skills, times(1)).invokeSkill(eq("OnHitBlock"), any(), isNull(), any(), anyMap(), anyBoolean(), isNull());
            verify(skills, times(1)).invokeSkill(eq("OnEnd"), any(), isNull(), any(), anyMap(), anyBoolean(), isNull());
            assertEquals(0, engine.activeCount());

            // When stopAtBlock=false, projectile passes straight through wall and hits mob at x=7.5.
            clearInvocations(damage, skills);
            engine.launch(mockMeta(w), start, new Vector(1, 0, 0), null, cfg(12.0, 0, 0, false, false, false, 1, 0.0));
            tick.get().run();
            verify(damage, times(1)).applyDamage(any(), same(behindWall), any(), any());

            // When maxBounces=1, bounces off wall without tunneling through.
            clearInvocations(damage, skills);
            engine.launch(mockMeta(w), start, new Vector(1, 0, 0), null, cfg(12.0, 1, 0, false, false, true, 1, 0.0));
            tick.get().run();
            verify(damage, never()).applyDamage(any(), same(behindWall), any(), any());
            verify(skills, times(1)).invokeSkill(eq("OnBounce"), any(), isNull(), any(), anyMap(), anyBoolean(), isNull());
            assertEquals(1, engine.activeCount());
        }
    }

    @Test
    void highSpeedPiercingProjectileNeverHitsSameEntityTwiceInOneTick() {
        World w = mockWorldWithWallAtX(999);
        LivingEntity a = mockMob(w, 2.0, 64.0, 0.5);
        LivingEntity b = mockMob(w, 4.0, 64.0, 0.5);
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(a, b));

        AtomicReference<Runnable> tick = new AtomicReference<>();
        SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(inv -> {
            tick.set(inv.getArgument(1));
            return (SchedulerAdapter.CancellableTask) () -> {};
        });
        DamageEngine damage = mock(DamageEngine.class);
        MetaSkillParameterService skills = mock(MetaSkillParameterService.class);
        var eval = new TargeterConditionEvaluator(new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null));
        ProjectileEngine engine = new ProjectileEngine(mock(Plugin.class), PluginConfig.defaults(), damage, eval, skills);
        engine.setSchedulerAdapter(scheduler);

        try (var adapter = mockStatic(BukkitAdapter.class)) {
            adapter.when(() -> BukkitAdapter.adapt(any(Entity.class))).thenAnswer(inv -> mock(AbstractEntity.class));
            adapter.when(() -> BukkitAdapter.adapt(any(Location.class))).thenAnswer(inv -> {
                Location l = inv.getArgument(0);
                AbstractWorld aw = mock(AbstractWorld.class);
                return new AbstractLocation(aw, l.getX(), l.getY(), l.getZ());
            });

            engine.launch(mockMeta(w), new Location(w, 0.5, 64.5, 0.5), new Vector(1, 0, 0), null,
                    cfg(6.0, 0, 3, false, false, false, 0, 0.0));
            tick.get().run();

            verify(damage, times(1)).applyDamage(any(), same(a), any(), any());
            verify(damage, times(1)).applyDamage(any(), same(b), any(), any());
        }
    }

    @Test
    void homingReacquiresAliveSameWorldTargetWhenCurrentTargetDies() {
        World w = mockWorldWithWallAtX(999);
        World otherWorld = mock(World.class);
        when(otherWorld.getName()).thenReturn("other");
        LivingEntity deadInitial = mockMob(w, 3.0, 64.0, 0.5);
        when(deadInitial.isDead()).thenReturn(true);
        LivingEntity wrongWorld = mockMob(otherWorld, 2.0, 64.0, 0.5);
        LivingEntity validReacquire = mockMob(w, 5.0, 64.0, 3.0);
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(deadInitial, wrongWorld, validReacquire));

        AtomicReference<Runnable> tick = new AtomicReference<>();
        SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(inv -> {
            tick.set(inv.getArgument(1));
            return (SchedulerAdapter.CancellableTask) () -> {};
        });
        DamageEngine damage = mock(DamageEngine.class);
        MetaSkillParameterService skills = mock(MetaSkillParameterService.class);
        var eval = new TargeterConditionEvaluator(new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null));
        ProjectileEngine engine = new ProjectileEngine(mock(Plugin.class), PluginConfig.defaults(), damage, eval, skills);
        engine.setSchedulerAdapter(scheduler);

        try (var adapter = mockStatic(BukkitAdapter.class)) {
            adapter.when(() -> BukkitAdapter.adapt(any(Entity.class))).thenAnswer(inv -> mock(AbstractEntity.class));
            adapter.when(() -> BukkitAdapter.adapt(any(Location.class))).thenAnswer(inv -> {
                Location l = inv.getArgument(0);
                AbstractWorld aw = mock(AbstractWorld.class);
                return new AbstractLocation(aw, l.getX(), l.getY(), l.getZ());
            });

            engine.launch(mockMeta(w), new Location(w, 0.5, 64.5, 0.5), new Vector(1, 0, 0), deadInitial,
                    cfg(2.0, 0, 0, true, true, false, 1, 35.0));
            for (int i = 0; i < 6 && engine.activeCount() > 0; i++) {
                tick.get().run();
            }
            verify(damage, never()).applyDamage(any(), same(deadInitial), any(), any());
            verify(damage, never()).applyDamage(any(), same(wrongWorld), any(), any());
            verify(damage, times(1)).applyDamage(any(), same(validReacquire), any(), any());
        }
    }
}
