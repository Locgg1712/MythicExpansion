package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.ChainProjectileState;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxMathMechanic;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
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
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Independent follow-up tests for 9145d97. Paper and Mythic APIs are mocked. */
@Tag("contract")
class Paper331EdgeTest {
    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    private static LivingEntity mob(World world, double x) {
        LivingEntity e = mock(LivingEntity.class);
        UUID id = UUID.randomUUID();
        when(e.getUniqueId()).thenReturn(id);
        when(e.isValid()).thenReturn(true);
        when(e.getWorld()).thenReturn(world);
        when(e.getLocation()).thenReturn(new Location(world, x, 0, 0.5));
        when(e.getEyeLocation()).thenReturn(new Location(world, x, 1.6, 0.5));
        when(e.getBoundingBox()).thenReturn(new BoundingBox(x - 0.3, 0, 0.2, x + 0.3, 1.8, 0.8));
        when(world.getEntity(id)).thenReturn(e);
        return e;
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.25, 1.25})
    void solidWallShieldsEntireMobRegardlessOfBeamWidth(double width) {
        World w = mock(World.class);
        when(w.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        Block wall = mock(Block.class);
        Material stone = mock(Material.class);
        when(stone.isSolid()).thenReturn(true);
        when(wall.getType()).thenReturn(stone);
        when(wall.getX()).thenReturn(1);
        Block air = mock(Block.class);
        when(air.isPassable()).thenReturn(true);
        // A solid plane occupies x in [1,2]. The mob starts at x=2.1.
        when(w.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(a ->
                a.getArgument(0, Integer.class) == 1 ? wall : air);
        LivingEntity behind = mob(w, 2.4);
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(behind));
        var scheduler = mock(SchedulerAdapter.class);
        when(scheduler.callAtLocationSync(any(), any(), any(), any()))
                .thenAnswer(a -> a.getArgument(2, Callable.class).call());
        DamageEngine damage = mock(DamageEngine.class);
        var engine = new RaytraceEngine(PluginConfig.defaults(), damage, null, null);
        engine.setSchedulerAdapter(null, scheduler);
        var config = new RaytraceEngine.RaytraceConfig(8, width, 0.25, false, 1, true, false,
                10, 1, DamageElement.PHYSICAL, null, null, "", "", "");
        var result = engine.castRay(null, new Location(w, 0.5, 0.5, 0.5), new Vector(1, 0, 0), config);
        assertAll(() -> assertTrue(result.hitEntities().isEmpty(), "Target behind a solid wall was hit"),
                () -> assertEquals(0.5, result.distanceTraveled(), 1e-8),
                () -> assertNotNull(result.blockHitLocation()),
                () -> verify(damage, never()).applyDamage(any(), same(behind), any(), any()));
    }

    @ParameterizedTest
    @ValueSource(doubles = {4.0, 6.0})
    void chainSearchIsCenteredOnImpact(double secondX) {
        World w = mock(World.class);
        when(w.getName()).thenReturn("world");
        LivingEntity a = mob(w, 2);
        LivingEntity b = mob(w, secondX);
        // The first projectile step goes from x=0 to x=2. Both cases are within 5 of impact.
        when(w.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
                .thenAnswer(call -> {
                    Location p = call.getArgument(0);
                    double r = call.getArgument(1);
                    return List.of(a, b).stream()
                            .filter(m -> Math.abs(m.getLocation().getX() - p.getX()) <= r + 0.3)
                            .toList();
                });
        var caster = mock(Entity.class);
        when(caster.getWorld()).thenReturn(w);
        when(caster.getUniqueId()).thenReturn(UUID.randomUUID());
        when(caster.isValid()).thenReturn(true);
        when(caster.getLocation()).thenReturn(new Location(w, 0, 1.6, 0.5));
        var meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(meta.deepClone()).thenReturn(meta);
        when(meta.getCaster().getEntity().getBukkitEntity()).thenReturn(caster);
        var tick = new AtomicReference<Runnable>();
        var cancelled = new AtomicBoolean();
        var scheduler = mock(SchedulerAdapter.class);
        when(scheduler.runGlobalRepeating(any(), any(), anyLong(), anyLong())).thenAnswer(call -> {
            tick.set(call.getArgument(1));
            return (SchedulerAdapter.CancellableTask) () -> cancelled.set(true);
        });
        var damage = mock(DamageEngine.class);
        var engine = new ChainMissileEngine(mock(Plugin.class), PluginConfig.defaults(), damage, null, null);
        engine.setSchedulerAdapter(scheduler);
        var cfg = new ChainMissileEngine.ChainConfig(2, 5, 0, 10, 0.85, 40, DamageElement.LIGHTNING,
                null, null, "", "", "", true, false, false, false, true,
                ChainProjectileState.ChainMode.HOMING, 2.0, true);
        engine.startChain(meta, a, cfg);
        for (int i = 0; i < 8 && !cancelled.get(); i++) tick.get().run();
        verify(damage).applyDamage(same(caster), same(a), any(), any());
        verify(damage).applyDamage(same(caster), same(b), any(), any());
        assertTrue(cancelled.get(), "Chain did not finish");
    }

    @ParameterizedTest
    @ValueSource(strings = {"@target", "@mxLocationsInRadius{r=4;cond=\"passable\"}"})
    void entityHitConditionKeepsItsOwnScope(String targeter, @TempDir Path root) throws IOException {
        var skills = Files.createDirectories(root.resolve("Skills"));
        Files.writeString(skills.resolve("test.yml"),
                "A:\n  Skills:\n    - mxProjectile{hitConditions=\"isLiving\"} " + targeter + "\n");
        var v = new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(variables()));
        var report = v.validateDirectory(root);
        assertEquals(1, report.filesScanned());
        assertTrue(report.errors().isEmpty(), () -> report.errors().toString());
    }

    @Test
    void missingPinCancelsChildWhenRequested() {
        var parent = mock(SkillMetadata.class);
        when(parent.getOrigin()).thenReturn(new AbstractLocation((io.lumine.mythic.api.adapters.AbstractWorld) null, 11, 12, 13));
        var service = new MetaSkillParameterService(variables());
        var spec = OriginSpec.parse("pin:absent", null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", false);
        assertNull(service.prepareChildMetadata(parent, null, null, Map.of(), true, spec));
    }

    @Test
    void missingPinCancelsMxOriginWhenRequested() {
        var config = mock(MythicLineConfig.class);
        when(config.getString(any(String[].class), anyString())).thenAnswer(call -> {
            String key = call.getArgument(0, String[].class)[0];
            return switch (key) {
                case "type" -> "pin:absent";
                case "onEmptyOrigin" -> "CANCEL";
                default -> call.getArgument(1, String.class);
            };
        });
        var parent = mock(SkillMetadata.class);
        var previous = new AbstractLocation((io.lumine.mythic.api.adapters.AbstractWorld) null, 11, 12, 13);
        when(parent.getOrigin()).thenReturn(previous);
        var mechanic = new MxMathMechanic.MxOriginMechanic(variables(), config);
        try (var adapter = mockStatic(BukkitAdapter.class)) {
            adapter.when(() -> BukkitAdapter.adapt(any(Location.class))).thenReturn(previous);
            assertEquals(SkillResult.INVALID_TARGET, mechanic.cast(parent));
            verify(parent, never()).setOrigin(any(AbstractLocation.class));
        }
    }
}
