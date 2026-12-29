package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCastResult;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillBinding;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone332WeaponCastDiagnosticsContractTest {

    private static WeaponDefinition orbWeapon(String id, boolean noCool) {
        var leftBinding = new WeaponSkillBinding(
                "Shadowmancer_ShadowBurst",
                Map.of("NORMAL", "Shadowmancer_ShadowBurst", "MARKED", "Shadowmancer_ShadowBurst"),
                noCool ? 0.0 : 0.75,
                Map.of("NORMAL", noCool ? 0.0 : 0.75, "MARKED", noCool ? 0.0 : 0.75),
                "Shadow Burst",
                true
        );
        return new WeaponDefinition(
                id,
                Set.of(id),
                Set.of(),
                "Shadowmancer Orb",
                "NETHER_STAR",
                "NORMAL",
                List.of("NORMAL", "MARKED", "DRAGON"),
                "shadowmancer_form",
                Map.of(),
                Map.of(),
                350L,
                20,
                noCool,
                true,
                Map.of(WeaponTriggerType.LEFT_CLICK, leftBinding)
        );
    }

    private static Player mockPlayer(UUID id) {
        Player p = mock(Player.class);
        when(p.getUniqueId()).thenReturn(id);
        when(p.getName()).thenReturn("Player-" + id.toString().substring(0, 4));
        return p;
    }

    @Test
    void triggerDetailedDistinguishesAllOutcomesAndGuardsCooldownAndHud() {
        AtomicLong clock = new AtomicLong(10_000L);
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(
                new WeaponRegistry(null, null), cd, new VariableStore(), ItemsAdderBridge.disabled(null), true);
        engine.setClockMillis(clock::get);

        List<String> warnings = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { warnings.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        engine.setLogger(logger);
        engine.setFailureLogIntervalMillis(5_000L);

        WeaponDefinition orb = orbWeapon("ShadowmancerOrb", false);
        Player player = mockPlayer(UUID.randomUUID());

        // 1. MISSING_BINDING
        var missing = engine.triggerDetailed(player, orb, WeaponTriggerType.RIGHT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.MISSING_BINDING, missing.outcome());
        assertEquals(WeaponCastResult.CompletionState.NOT_STARTED, missing.completionState());
        assertFalse(missing.accepted());
        verify(player, never()).sendActionBar(any(Component.class));

        // 2. API_UNAVAILABLE -> no cooldown, no success HUD
        engine.setSkillInvoker((p, skill, castId) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.API_UNAVAILABLE, "MythicMobs API unavailable"));
        var apiMissing = engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.API_UNAVAILABLE, apiMissing.outcome());
        assertFalse(cd.isOnCooldown(player.getUniqueId(), orb.id(), WeaponTriggerType.LEFT_CLICK));
        verify(player, never()).sendActionBar(any(Component.class));

        // 3. REJECTED_BY_API -> no cooldown, no success HUD (rate-limited log: still 1 warning within 5s)
        engine.setSkillInvoker((p, skill, castId) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "Skill rejected"));
        var rejected = engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.REJECTED_BY_API, rejected.outcome());
        assertFalse(cd.isOnCooldown(player.getUniqueId(), orb.id(), WeaponTriggerType.LEFT_CLICK));
        verify(player, never()).sendActionBar(any(Component.class));
        assertEquals(1, warnings.size(), "Rapid failures within log window must be rate-limited: " + warnings);

        // 4. EXCEPTION_BEFORE_ACCEPT after log interval -> emits 2nd warning, no cooldown, no success HUD
        clock.addAndGet(5_001L);
        engine.setSkillInvoker((p, skill, castId) -> {
            throw new IllegalStateException("boom before accept");
        });
        var thrown = engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.EXCEPTION_BEFORE_ACCEPT, thrown.outcome());
        assertTrue(thrown.detail().contains("boom before accept"));
        assertFalse(cd.isOnCooldown(player.getUniqueId(), orb.id(), WeaponTriggerType.LEFT_CLICK));
        verify(player, never()).sendActionBar(any(Component.class));
        assertEquals(2, warnings.size(), "Failure after interval should emit a new warning: " + warnings);

        // 5. ACCEPTED -> sets cooldown, sends success HUD, completionState == UNKNOWN
        engine.setSkillInvoker((p, skill, castId) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "accepted"));
        var accepted = engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, accepted.outcome());
        assertEquals(WeaponCastResult.CompletionState.UNKNOWN, accepted.completionState());
        assertTrue(accepted.accepted());
        assertTrue(cd.isOnCooldown(player.getUniqueId(), orb.id(), WeaponTriggerType.LEFT_CLICK));
        verify(player, times(1)).sendActionBar(any(Component.class));

        // 6. ON_COOLDOWN (same-tick double press) -> blocked, cooldown ActionBar shown
        var onCd = engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.ON_COOLDOWN, onCd.outcome());
        assertFalse(onCd.accepted());
        verify(player, times(2)).sendActionBar(any(Component.class));

        // 7. Completion & late-failure preserve already-applied cooldown
        assertTrue(engine.recordLateFailure(accepted.castId(), "mxPotion", "Asynchronous effect add!"));
        var late = engine.getCastById(accepted.castId()).orElseThrow();
        assertEquals(WeaponCastResult.CompletionState.FAILED_LATE, late.completionState());
        assertTrue(late.detail().contains("mxPotion"));
        assertTrue(cd.isOnCooldown(player.getUniqueId(), orb.id(), WeaponTriggerType.LEFT_CLICK));

        clock.addAndGet(1_000L);
        var accepted2 = engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK);
        assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, accepted2.outcome());
        assertTrue(engine.recordCompletion(accepted2.castId()));
        assertEquals(WeaponCastResult.CompletionState.COMPLETED,
                engine.getCastById(accepted2.castId()).orElseThrow().completionState());
    }

    @Test
    void doesNotSwallowJvmErrors() {
        WeaponSkillEngine engine = new WeaponSkillEngine(
                new WeaponRegistry(null, null), new WeaponCooldownManager(), new VariableStore(), false);
        engine.setSkillInvoker((p, skill, castId) -> {
            throw new AssertionError("fatal jvm error");
        });
        Player player = mockPlayer(UUID.randomUUID());
        WeaponDefinition orb = orbWeapon("ShadowmancerOrb", false);
        assertThrows(AssertionError.class, () -> engine.triggerDetailed(player, orb, WeaponTriggerType.LEFT_CLICK));
    }

    @Test
    void supportsNormalAndNoCoolOrbAndIsolatesTwoPlayersSharingSameWeaponId() {
        AtomicLong clock = new AtomicLong(5_000L);
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(
                new WeaponRegistry(null, null), cd, new VariableStore(), false);
        engine.setClockMillis(clock::get);
        engine.setSkillInvoker((p, skill, castId) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "ok"));

        WeaponDefinition normal = orbWeapon("ShadowmancerOrb", false);
        WeaponDefinition noCool = orbWeapon("ShadowmancerOrb_NoCool", true);
        Player p1 = mockPlayer(UUID.randomUUID());
        Player p2 = mockPlayer(UUID.randomUUID());

        // Same-tick double press on Normal Orb -> 1st ACCEPTED, 2nd ON_COOLDOWN.
        assertEquals(WeaponCastResult.CastOutcome.ACCEPTED,
                engine.triggerDetailed(p1, normal, WeaponTriggerType.LEFT_CLICK).outcome());
        assertEquals(WeaponCastResult.CastOutcome.ON_COOLDOWN,
                engine.triggerDetailed(p1, normal, WeaponTriggerType.LEFT_CLICK).outcome());

        // Player 2 using the exact same weapon ID is completely isolated.
        assertEquals(WeaponCastResult.CastOutcome.ACCEPTED,
                engine.triggerDetailed(p2, normal, WeaponTriggerType.LEFT_CLICK).outcome());
        assertNotEquals(engine.getLastCast(p1.getUniqueId()).orElseThrow().castId(),
                engine.getLastCast(p2.getUniqueId()).orElseThrow().castId());

        // NoCool Orb allows repeated same-tick casts with zero cooldown.
        assertEquals(WeaponCastResult.CastOutcome.ACCEPTED,
                engine.triggerDetailed(p1, noCool, WeaponTriggerType.LEFT_CLICK).outcome());
        assertEquals(WeaponCastResult.CastOutcome.ACCEPTED,
                engine.triggerDetailed(p1, noCool, WeaponTriggerType.LEFT_CLICK).outcome());
        assertFalse(cd.isOnCooldown(p1.getUniqueId(), noCool.id(), WeaponTriggerType.LEFT_CLICK));

        // Cleanup isolates by player.
        engine.clearPlayerDiagnostics(p1.getUniqueId());
        assertTrue(engine.getLastCast(p1.getUniqueId()).isEmpty());
        assertTrue(engine.getLastCast(p2.getUniqueId()).isPresent());
        engine.clearAllDiagnostics();
        assertTrue(engine.getLastCast(p2.getUniqueId()).isEmpty());
    }
}
