package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.combat.CombatStateEngine;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerListener;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone35CombatContractTest {

    @Test
    void comboRespectsBeforeAtAndAfterWindowBoundariesAndResetsOnWeaponChange() {
        AtomicLong tick = new AtomicLong(100L);
        CombatStateEngine combat = new CombatStateEngine(tick::get, (p, c) -> true);
        UUID p = UUID.randomUUID();

        // Window = 10 ticks, maxStep = 3
        assertEquals(1, combat.advanceCombo(p, "OrbA", 10L, 3).step());

        tick.set(109L); // window - 1
        var hit2 = combat.advanceCombo(p, "OrbA", 10L, 3);
        assertEquals(2, hit2.step());
        assertTrue(hit2.continued());

        tick.set(119L); // exact window (109 + 10)
        var hit3 = combat.advanceCombo(p, "OrbA", 10L, 3);
        assertEquals(3, hit3.step());
        assertTrue(hit3.continued());

        tick.set(129L); // exact window wraps cleanly to 1
        var wrap = combat.advanceCombo(p, "OrbA", 10L, 3);
        assertEquals(1, wrap.step());
        assertTrue(wrap.continued());

        // Advance to step 2 then expire at window + 1 (140 -> 140 - 129 = 11 > 10)
        tick.set(140L);
        var expired = combat.advanceCombo(p, "OrbA", 10L, 3);
        assertEquals(1, expired.step());
        assertFalse(expired.continued());

        // Advance to step 2, switch weapon -> resets to step 1
        tick.set(145L);
        assertEquals(2, combat.advanceCombo(p, "OrbA", 10L, 3).step());
        var switched = combat.advanceCombo(p, "SwordB", 10L, 3);
        assertEquals(1, switched.step());
        assertFalse(switched.continued());
    }

    @Test
    void chargeRespectsOneTickBoundariesAndNeverDoubleDeductsResource() {
        AtomicLong tick = new AtomicLong(200L);
        AtomicInteger chargesDeducted = new AtomicInteger();
        boolean[] allowResource = {true};
        CombatStateEngine combat = new CombatStateEngine(tick::get, (player, cost) -> {
            if (!allowResource[0]) return false;
            chargesDeducted.incrementAndGet();
            return true;
        });
        UUID p = UUID.randomUUID();

        // min=20, max=40, cost=15
        combat.startCharge(p, "OrbA", 20L, 40L, 15.0);
        tick.set(219L); // min - 1 -> TOO_EARLY, 0 deduction
        var early = combat.releaseCharge(p, "OrbA");
        assertEquals(CombatStateEngine.ChargeOutcome.TOO_EARLY, early.outcome());
        assertEquals(0.0, early.resourceConsumed(), 1e-9);
        assertEquals(0, chargesDeducted.get());

        // Exact min threshold -> CHARGED once, duplicate release -> NOT_CHARGING
        tick.set(300L);
        combat.startCharge(p, "OrbA", 20L, 40L, 15.0);
        tick.set(320L);
        var exact = combat.releaseCharge(p, "OrbA");
        assertEquals(CombatStateEngine.ChargeOutcome.CHARGED, exact.outcome());
        assertEquals(15.0, exact.resourceConsumed(), 1e-9);
        assertEquals(1, chargesDeducted.get());
        var dup = combat.releaseCharge(p, "OrbA");
        assertEquals(CombatStateEngine.ChargeOutcome.NOT_CHARGING, dup.outcome());
        assertEquals(1, chargesDeducted.get());

        // max + 1 -> FULL_CHARGE clamped progress=1.0
        tick.set(400L);
        combat.startCharge(p, "OrbA", 20L, 40L, 15.0);
        tick.set(441L);
        var full = combat.releaseCharge(p, "OrbA");
        assertEquals(CombatStateEngine.ChargeOutcome.FULL_CHARGE, full.outcome());
        assertEquals(1.0, full.progress(), 1e-9);
        assertEquals(15.0, full.resourceConsumed(), 1e-9);
        assertEquals(2, chargesDeducted.get());

        // Insufficient resource
        allowResource[0] = false;
        tick.set(500L);
        combat.startCharge(p, "OrbA", 20L, 40L, 15.0);
        tick.set(525L);
        var denied = combat.releaseCharge(p, "OrbA");
        assertEquals(CombatStateEngine.ChargeOutcome.INSUFFICIENT_RESOURCE, denied.outcome());
        assertEquals(0.0, denied.resourceConsumed(), 1e-9);
        assertEquals(2, chargesDeducted.get());
    }

    @Test
    void parryRespectsOneTickBoundariesAndDeductsResourceOnce() {
        AtomicLong tick = new AtomicLong(500L);
        AtomicInteger deducted = new AtomicInteger();
        CombatStateEngine combat = new CombatStateEngine(tick::get, (p, c) -> {
            deducted.incrementAndGet();
            return true;
        });
        UUID p = UUID.randomUUID();

        // window=6, cooldown=20, cost=10
        assertEquals(CombatStateEngine.ParryOpenOutcome.OPENED, combat.openParryWindow(p, "OrbA", 6L, 20L, 10.0));
        assertEquals(1, deducted.get());
        tick.set(501L);
        assertEquals(CombatStateEngine.ParryOpenOutcome.ON_COOLDOWN, combat.openParryWindow(p, "OrbA", 6L, 20L, 10.0));
        assertEquals(1, deducted.get());

        // Hit at window - 1 (505) -> PARRIED; second hit at 506 -> MISSED (single consume)
        tick.set(505L);
        assertEquals(CombatStateEngine.ParryHitOutcome.PARRIED, combat.tryParryIncomingHit(p));
        tick.set(506L);
        assertEquals(CombatStateEngine.ParryHitOutcome.MISSED, combat.tryParryIncomingHit(p));

        // Exact window boundary (530 + 6 = 536) -> PARRIED
        tick.set(530L);
        assertEquals(CombatStateEngine.ParryOpenOutcome.OPENED, combat.openParryWindow(p, "OrbA", 6L, 20L, 10.0));
        tick.set(536L);
        assertEquals(CombatStateEngine.ParryHitOutcome.PARRIED, combat.tryParryIncomingHit(p));

        // After window boundary (560 + 7 = 567) -> MISSED
        tick.set(560L);
        assertEquals(CombatStateEngine.ParryOpenOutcome.OPENED, combat.openParryWindow(p, "OrbA", 6L, 20L, 10.0));
        tick.set(567L);
        assertEquals(CombatStateEngine.ParryHitOutcome.MISSED, combat.tryParryIncomingHit(p));
    }

    @Test
    void weaponSwapCancelsChargeParryComboAndHoldShift() {
        AtomicLong tick = new AtomicLong(100L);
        AtomicInteger deducted = new AtomicInteger();
        CombatStateEngine combat = new CombatStateEngine(tick::get, (p, c) -> {
            deducted.incrementAndGet();
            return true;
        });
        UUID pid = UUID.randomUUID();

        combat.advanceCombo(pid, "OrbA", 10L, 3);
        combat.startCharge(pid, "OrbA", 10L, 30L, 15.0);
        assertEquals(CombatStateEngine.ParryOpenOutcome.OPENED, combat.openParryWindow(pid, "OrbA", 8L, 20L, 10.0));
        assertEquals(1, deducted.get());

        WeaponCooldownManager cd = new WeaponCooldownManager(tick::get);
        cd.startHoldShift(pid, "OrbA");
        WeaponRegistry reg = mock(WeaponRegistry.class);
        when(reg.resolveItem(any())).thenReturn(Optional.empty());
        WeaponTriggerListener listener = new WeaponTriggerListener(null, reg, cd, mock(WeaponSkillEngine.class));
        listener.setCombatStateEngine(combat);

        Player player = mock(Player.class);
        PlayerInventory inv = mock(PlayerInventory.class);
        when(player.getUniqueId()).thenReturn(pid);
        when(player.getInventory()).thenReturn(inv);
        when(inv.getItem(1)).thenReturn(mock(ItemStack.class));

        listener.onItemHeld(new PlayerItemHeldEvent(player, 0, 1));

        assertNull(cd.getHoldState(pid), "Weapon swap must cancel active HoldShift");
        assertEquals(0, combat.activeChargeCount());
        assertEquals(0, combat.activeParryCount());
        assertEquals(CombatStateEngine.ChargeOutcome.NOT_CHARGING, combat.releaseCharge(pid, "OrbA").outcome());
        assertEquals(1, deducted.get(), "Cancelled charge must never deduct resource");
        assertEquals(CombatStateEngine.ParryHitOutcome.MISSED, combat.tryParryIncomingHit(pid));
        assertEquals(1, combat.advanceCombo(pid, "OrbA", 10L, 3).step());
    }
}
