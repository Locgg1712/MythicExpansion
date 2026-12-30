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
}
