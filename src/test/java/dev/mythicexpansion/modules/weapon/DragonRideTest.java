package dev.mythicexpansion.modules.weapon;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDismountEvent;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class DragonRideTest {
    @Test
    void onlyProtectOwnMountDuringInitialShift() {
        var player = mock(Player.class);
        var world = mock(World.class);
        var body = mock(Cow.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(world.spawn(nullable(Location.class), eq(Cow.class), any(java.util.function.Consumer.class)))
                .thenReturn(body);
        var ride = new DragonRide(null, player, "form", "cast", 240);
        var engine = mock(WeaponSkillEngine.class);
        when(engine.ride(player.getUniqueId())).thenReturn(ride);
        var listener = new WeaponTriggerListener(null, null, null, engine);
        var event = mock(EntityDismountEvent.class);
        when(event.getEntity()).thenReturn(player);
        when(event.getDismounted()).thenReturn(body);
        listener.onDismount(event);
        verify(event, never()).setCancelled(true);

        when(event.isCancellable()).thenReturn(true);
        when(event.getDismounted()).thenReturn(mock(Cow.class));
        listener.onDismount(event);
        verify(event, never()).setCancelled(true);

        when(event.getDismounted()).thenReturn(body);
        listener.onDismount(event);
        verify(event).setCancelled(true);

        ride.summoning = false;
        listener.onDismount(event);
        verify(event, times(1)).setCancelled(true);
    }

    @Test
    void repeatedShiftClickOnFloorCannotDismountDuringSummon() {
        var player = mock(Player.class);
        var inventory = mock(org.bukkit.inventory.PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isSneaking()).thenReturn(true);
        when(player.isInsideVehicle()).thenReturn(true);
        var registry = mock(WeaponRegistry.class);
        var weapon = mock(WeaponDefinition.class);
        when(registry.resolveItem(null)).thenReturn(java.util.Optional.of(weapon));
        var trigger = WeaponTriggerType.SHIFT_LEFT_CLICK;
        when(weapon.getBinding(trigger)).thenReturn(mock(WeaponSkillBinding.class));
        var engine = mock(WeaponSkillEngine.class);
        var ride = mock(DragonRide.class);
        ride.summoning = true;
        when(engine.ride(player.getUniqueId())).thenReturn(ride);
        var clock = new java.util.concurrent.atomic.AtomicLong(1_000L);
        var listener = new WeaponTriggerListener(null, registry, mock(WeaponCooldownManager.class), engine);
        listener.setClockMillis(clock::get);
        var event = mock(org.bukkit.event.player.PlayerInteractEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.HAND);
        when(event.getAction()).thenReturn(org.bukkit.event.block.Action.LEFT_CLICK_BLOCK);
        listener.onInteract(event);
        verify(engine, never()).trigger(player, weapon, trigger);
        ride.summoning = false;
        clock.addAndGet(100L);
        listener.onInteract(event);
        verify(engine).trigger(player, weapon, trigger);
    }
}
