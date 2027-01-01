package dev.mythicexpansion.core.integration;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class BetterModelBridgeTest {

    @Test
    void resolveBaseLocationAppliesForwardAndSideWhenFollowingEntity() {
        Entity target = Mockito.mock(Entity.class);
        // Yaw = 0 faces +Z in Bukkit; right-hand side is -X
        when(target.getLocation()).thenReturn(new Location(null, 10.0, 64.0, 20.0, 0.0f, 35.0f));

        BetterModelBridge.VfxRequest req = new BetterModelBridge.VfxRequest(
                "tw_vfx_circle_wings", "hover_loop", new Location(null, 0, 0, 0),
                target, 40, 1.0f, false, 0,
                0.5, 0.0f, false, "WITCH",
                -0.5, 1.0, null, false, false
        );

        Location resolved = BetterModelBridge.resolveBaseLocation(req);
        assertNotNull(resolved);
        assertEquals(9.0, resolved.getX(), 1e-4);
        assertEquals(64.5, resolved.getY(), 1e-4);
        assertEquals(19.5, resolved.getZ(), 1e-4);
        assertEquals(0.0f, resolved.getPitch(), 1e-4);
    }

    @Test
    void resolveBaseLocationFacesViewerWhenFaceViewerEnabled() {
        Entity target = Mockito.mock(Entity.class);
        when(target.getLocation()).thenReturn(new Location(null, 0.0, 64.0, 0.0, 90.0f, 0.0f));

        Player viewer = Mockito.mock(Player.class);
        when(viewer.isValid()).thenReturn(true);
        // Viewer is directly north (-Z) of target -> yaw should be 180 or -180
        when(viewer.getLocation()).thenReturn(new Location(null, 0.0, 64.0, -10.0, 0.0f, 0.0f));

        BetterModelBridge.VfxRequest req = new BetterModelBridge.VfxRequest(
                "tw_vfx_thread_halo", "stack_3", new Location(null, 0, 0, 0),
                target, 120, 0.95f, true, 0xE03052,
                0.0, 0.0f, false, "WITCH",
                0.0, 0.0, viewer, true, true
        );

        Location resolved = BetterModelBridge.resolveBaseLocation(req);
        assertNotNull(resolved);
        assertEquals(180.0f, Math.abs(resolved.getYaw()), 1e-3);
        assertTrue(req.viewerOnly());
        assertSame(viewer, req.viewer());
    }

    @Test
    void legacyTwelveArgConstructorDefaultsNewFieldsSafely() {
        Location loc = new Location(null, 1.0, 2.0, 3.0, 45.0f, 10.0f);
        BetterModelBridge.VfxRequest req = new BetterModelBridge.VfxRequest(
                "test_model", "idle", loc, null, 20, 1.0f, false, 0, 0.0, 0.0f, false, "WITCH"
        );
        assertEquals(0.0, req.forwardOffset(), 1e-6);
        assertEquals(0.0, req.sideOffset(), 1e-6);
        assertNull(req.viewer());
        assertFalse(req.viewerOnly());
        assertFalse(req.faceViewer());
    }

    @Test
    void runAtEntityRepeatingInvokesOnRetiredAndCancelsWhenEntityInvalid() {
        dev.mythicexpansion.core.scheduler.SchedulerAdapter adapter = new dev.mythicexpansion.core.scheduler.SchedulerAdapter(false);
        org.bukkit.Server mockServer = Mockito.mock(org.bukkit.Server.class);
        org.bukkit.scheduler.BukkitScheduler mockScheduler = Mockito.mock(org.bukkit.scheduler.BukkitScheduler.class);
        org.bukkit.scheduler.BukkitTask mockTask = Mockito.mock(org.bukkit.scheduler.BukkitTask.class);
        org.bukkit.plugin.Plugin mockPlugin = Mockito.mock(org.bukkit.plugin.Plugin.class);
        Entity mockEntity = Mockito.mock(Entity.class);
        when(mockServer.getScheduler()).thenReturn(mockScheduler);
        when(mockPlugin.isEnabled()).thenReturn(true);
        java.util.concurrent.atomic.AtomicReference<Runnable> captured = new java.util.concurrent.atomic.AtomicReference<>();
        when(mockScheduler.runTaskTimer(Mockito.eq(mockPlugin), Mockito.any(Runnable.class), Mockito.eq(1L), Mockito.eq(1L)))
                .thenAnswer(inv -> {
                    captured.set(inv.getArgument(1));
                    return mockTask;
                });

        java.util.concurrent.atomic.AtomicInteger ticks = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger retired = new java.util.concurrent.atomic.AtomicInteger();
        when(mockEntity.isValid()).thenReturn(true);
        when(mockEntity.isDead()).thenReturn(false);

        try (var mockedBukkit = Mockito.mockStatic(org.bukkit.Bukkit.class)) {
            mockedBukkit.when(org.bukkit.Bukkit::getServer).thenReturn(mockServer);
            mockedBukkit.when(org.bukkit.Bukkit::getScheduler).thenReturn(mockScheduler);

            adapter.runAtEntityRepeating(mockPlugin, mockEntity, ticks::incrementAndGet, retired::incrementAndGet, 1L, 1L);
            assertNotNull(captured.get());

            // Valid tick executes task
            captured.get().run();
            assertEquals(1, ticks.get());
            assertEquals(0, retired.get());

            // Entity becomes invalid -> task cancels and onRetired runs once
            when(mockEntity.isValid()).thenReturn(false);
            captured.get().run();
            captured.get().run();
            assertEquals(1, ticks.get());
            assertEquals(1, retired.get());
            Mockito.verify(mockTask, Mockito.atLeastOnce()).cancel();
        }
    }
}
