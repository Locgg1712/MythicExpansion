package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MxCommonMechanics;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone332PotionThreadContractTest {

    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    private static MythicLineConfig mockLineConfig(Map<String, String> values) {
        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), anyString())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return values.get(k);
                }
            }
            return call.getArgument(1);
        });
        when(cfg.getBoolean(any(String[].class), anyBoolean())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return Boolean.parseBoolean(values.get(k));
                }
            }
            return call.getArgument(1);
        });
        return cfg;
    }

    private static PotionEffectType fakePotionType(String key) {
        return new HeadlessRegistrySupport.FakePotionEffectType(NamespacedKey.minecraft(key));
    }

    private static LivingEntity mockTarget(World world, UUID uuid) {
        LivingEntity e = mock(LivingEntity.class);
        when(e.getUniqueId()).thenReturn(uuid);
        when(e.isValid()).thenReturn(true);
        when(e.isDead()).thenReturn(false);
        when(e.getWorld()).thenReturn(world);
        when(e.addPotionEffect(any(PotionEffect.class))).thenReturn(true);
        return e;
    }

    private static AbstractEntity wrap(Entity bukkit) {
        UUID id = bukkit.getUniqueId();
        AbstractEntity abs = mock(AbstractEntity.class);
        when(abs.getBukkitEntity()).thenReturn(bukkit);
        when(abs.getUniqueId()).thenReturn(id);
        return abs;
    }

    @Test
    void mxPotionDeclaresSyncOnlyAndIsOnEntityThreadDefaultsTrueHeadless() {
        var mech = new MxCommonMechanics.MxPotionMechanic(
                variables(), mockLineConfig(Map.of("type", "SLOWNESS")));
        assertEquals(ThreadSafetyLevel.SYNC_ONLY, mech.getThreadSafetyLevel());
        assertTrue(new SchedulerAdapter(false).isOnEntityThread(null));
        assertTrue(new SchedulerAdapter(true).isOnEntityThread(null));
    }

    @Test
    void mxPotionNormalizesLegacyAndNamespacedEffectKeys() {
        assertEquals("slowness", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("SLOW"));
        assertEquals("slowness", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("minecraft:slowness"));
        assertEquals("strength", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("INCREASE_DAMAGE"));
        assertEquals("resistance", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("DAMAGE_RESISTANCE"));
        assertEquals("haste", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("FAST_DIGGING"));
        assertEquals("jump_boost", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("JUMP"));
        assertEquals("nausea", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("CONFUSION"));
        assertEquals("instant_health", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("HEAL"));
        assertEquals("instant_damage", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("HARM"));
        assertEquals("levitation", MxCommonMechanics.MxPotionMechanic.normalizePotionKey("LEVITATION"));
    }

    @Test
    void mxPotionAppliesInlineWhenOnEntityThreadAcrossMultipleTargets() {
        try (var ignoredRegistry = HeadlessRegistrySupport.installFakeRegistryAccess()) {
            World world = mock(World.class);
            when(world.getUID()).thenReturn(UUID.randomUUID());
            LivingEntity t1 = mockTarget(world, UUID.randomUUID());
            LivingEntity t2 = mockTarget(world, UUID.randomUUID());
            PotionEffectType slowness = fakePotionType("slowness");

            Plugin plugin = mock(Plugin.class);
            when(plugin.isEnabled()).thenReturn(true);
            SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
            when(scheduler.isOnEntityThread(any())).thenReturn(true);

            var mech = new MxCommonMechanics.MxPotionMechanic(
                    plugin,
                    scheduler,
                    variables(),
                    mockLineConfig(Map.of("type", "SLOWNESS", "duration", "70", "level", "2")),
                    name -> "slowness".equals(name) ? slowness : null
            );
            SkillMetadata meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);

            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(t1)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(t2)));
            verify(scheduler, never()).runAtEntity(any(), any(), any());

            for (LivingEntity t : List.of(t1, t2)) {
                ArgumentCaptor<PotionEffect> cap = ArgumentCaptor.forClass(PotionEffect.class);
                verify(t, times(1)).addPotionEffect(cap.capture());
                assertSame(slowness, cap.getValue().getType());
                assertEquals(70, cap.getValue().getDuration());
                assertEquals(2, cap.getValue().getAmplifier());
            }
        }
    }

    @Test
    void mxPotionDispatchesOffThreadInOrderAndEnforcesLifecycleGuards() {
        try (var ignoredRegistry = HeadlessRegistrySupport.installFakeRegistryAccess()) {
            World worldA = mock(World.class);
            UUID worldAUid = UUID.randomUUID();
            when(worldA.getUID()).thenReturn(worldAUid);
            World worldB = mock(World.class);
            when(worldB.getUID()).thenReturn(UUID.randomUUID());

            LivingEntity validTarget = mockTarget(worldA, UUID.randomUUID());
            LivingEntity secondValid = mockTarget(worldA, UUID.randomUUID());
            LivingEntity diedTarget = mockTarget(worldA, UUID.randomUUID());
            LivingEntity invalidTarget = mockTarget(worldA, UUID.randomUUID());
            LivingEntity changedWorld = mockTarget(worldA, UUID.randomUUID());
            LivingEntity uuidMismatch = mockTarget(worldA, UUID.randomUUID());
            LivingEntity disabledPluginTarget = mockTarget(worldA, UUID.randomUUID());

            PotionEffectType slowness = fakePotionType("slowness");
            Plugin plugin = mock(Plugin.class);
            when(plugin.isEnabled()).thenReturn(true);

            List<String> executionOrder = new ArrayList<>();
            List<Runnable> queued = new ArrayList<>();
            SchedulerAdapter scheduler = mock(SchedulerAdapter.class);
            when(scheduler.isOnEntityThread(any())).thenReturn(false);
            doAnswer(inv -> {
                queued.add(inv.getArgument(2));
                return null;
            }).when(scheduler).runAtEntity(eq(plugin), any(Entity.class), any(Runnable.class));

            doAnswer(inv -> { executionOrder.add("first"); return true; }).when(validTarget).addPotionEffect(any());
            doAnswer(inv -> { executionOrder.add("second"); return true; }).when(secondValid).addPotionEffect(any());

            var mech = new MxCommonMechanics.MxPotionMechanic(
                    plugin,
                    scheduler,
                    variables(),
                    mockLineConfig(Map.of("type", "SLOWNESS", "duration", "70", "level", "2")),
                    name -> "slowness".equals(name) ? slowness : null
            );
            SkillMetadata meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);

            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(validTarget)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(secondValid)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(diedTarget)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(invalidTarget)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(changedWorld)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(uuidMismatch)));
            assertEquals(SkillResult.SUCCESS, mech.castAtEntity(meta, wrap(disabledPluginTarget)));

            // Nothing applied off-thread before scheduled tasks run.
            verify(validTarget, never()).addPotionEffect(any());
            verify(secondValid, never()).addPotionEffect(any());
            assertEquals(7, queued.size());

            // Mutate state before queued tasks run on main/entity thread.
            when(diedTarget.isDead()).thenReturn(true);
            when(invalidTarget.isValid()).thenReturn(false);
            when(changedWorld.getWorld()).thenReturn(worldB);
            when(uuidMismatch.getUniqueId()).thenReturn(UUID.randomUUID());

            // Run first 6 tasks (and invoke first task twice to assert idempotency!).
            queued.get(0).run();
            queued.get(0).run();
            for (int i = 1; i < 6; i++) {
                queued.get(i).run();
            }
            // Disable plugin before 7th task runs.
            when(plugin.isEnabled()).thenReturn(false);
            queued.get(6).run();

            assertEquals(List.of("first", "second"), executionOrder);
            verify(validTarget, times(1)).addPotionEffect(any());
            verify(secondValid, times(1)).addPotionEffect(any());
            verify(diedTarget, never()).addPotionEffect(any());
            verify(invalidTarget, never()).addPotionEffect(any());
            verify(changedWorld, never()).addPotionEffect(any());
            verify(uuidMismatch, never()).addPotionEffect(any());
            verify(disabledPluginTarget, never()).addPotionEffect(any());
        }
    }
}
