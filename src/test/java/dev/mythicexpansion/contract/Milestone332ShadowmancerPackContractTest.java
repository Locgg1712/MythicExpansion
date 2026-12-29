package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCastResult;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone332ShadowmancerPackContractTest {

    private static final Path SHADOWMANCER_PACK = Path.of("src/test/resources/packs/shadowmancer");

    @Test
    void unmodifiedShadowmancerPackValidatesWithZeroErrorsAndLoadsAllOrbs() {
        var resolver = new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
        var validator = new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(resolver));
        var report = validator.validateDirectory(SHADOWMANCER_PACK);

        assertFalse(report.hasErrors(), () -> "Shadowmancer YAML validation errors:\n"
                + String.join("\n", report.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));
        assertTrue(report.discoveredSkills().contains("Shadowmancer_ShadowBurst"));
        assertTrue(report.discoveredSkills().contains("Shadowmancer_ShadowTeleport_Cast"));
        assertTrue(report.discoveredSkills().contains("Shadowmancer_ShadowTeleport_Recall"));
        assertTrue(report.discoveredSkills().contains("Shadowmancer_ShadowDragon_Mount"));

        var registry = new WeaponRegistry(null, null);
        int loaded = registry.loadFromDirectory(SHADOWMANCER_PACK.resolve("MythicExpansion/weapons"), 350L, 18);
        assertEquals(3, loaded);
        assertTrue(registry.lastLoadError().isEmpty(), () -> "Unexpected load error: " + registry.lastLoadError().orElse(""));
        assertTrue(registry.getById("OrbOfShadowmancer").isPresent());
        assertTrue(registry.getById("ShinyOrbOfShadowmancer").isPresent());
        assertTrue(registry.getById("OrbOfShadowmancer_NoCool").isPresent());
        assertTrue(registry.getById("OrbOfShadowmancer_NoCool").orElseThrow().noCooldown());
    }

    @Test
    void twoPlayerHundredCycleCastAndCleanupSoakLeavesZeroLeaks() {
        AtomicLong clock = new AtomicLong(1_000L);
        PinEngine pinEngine = new PinEngine(null, clock::get);
        VariableStore store = new VariableStore();
        WeaponRegistry registry = new WeaponRegistry(null, null);
        assertEquals(3, registry.loadFromDirectory(SHADOWMANCER_PACK.resolve("MythicExpansion/weapons"), 350L, 18));
        WeaponDefinition orb = registry.getById("OrbOfShadowmancer").orElseThrow();
        WeaponDefinition noCool = registry.getById("OrbOfShadowmancer_NoCool").orElseThrow();

        WeaponCooldownManager cooldowns = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cooldowns, store, false);
        engine.setClockMillis(clock::get);
        engine.setSkillInvoker((p, skill, castId) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "ok"));

        Player p1 = mock(Player.class);
        UUID id1 = UUID.randomUUID();
        when(p1.getUniqueId()).thenReturn(id1);
        Player p2 = mock(Player.class);
        UUID id2 = UUID.randomUUID();
        when(p2.getUniqueId()).thenReturn(id2);

        for (int cycle = 0; cycle < 100; cycle++) {
            clock.addAndGet(5_500L);
            for (Player p : List.of(p1, p2)) {
                UUID pid = p.getUniqueId();
                WeaponDefinition w = (cycle % 2 == 0) ? orb : noCool;

                // Cast Shadow Teleport -> pin placed & form MARKED
                pinEngine.setLocationForOwner(pid, "shadow_print", "world", cycle, 64.0, 0.5, 5_000L);
                engine.setFormRaw(pid, "shadowmancer_form", "MARKED");
                assertEquals(WeaponCastResult.CastOutcome.ACCEPTED,
                        engine.triggerDetailed(p, w, WeaponTriggerType.RIGHT_CLICK).outcome());
            }

            // Recall after MARKED cooldown window (0.4s) while pin TTL (5.0s) is still active.
            clock.addAndGet(500L);
            for (Player p : List.of(p1, p2)) {
                UUID pid = p.getUniqueId();
                WeaponDefinition w = (cycle % 2 == 0) ? orb : noCool;

                assertTrue(pinEngine.getLocationForOwner(pid, "shadow_print").isPresent());
                assertEquals(WeaponCastResult.CastOutcome.ACCEPTED,
                        engine.triggerDetailed(p, w, WeaponTriggerType.RIGHT_CLICK).outcome());
                assertTrue(pinEngine.removeForOwner(pid, "shadow_print"));
                engine.setFormRaw(pid, "shadowmancer_form", "NORMAL");

                // Bounded diagnostics never exceed configured per-player cap.
                assertTrue(engine.getRecentCasts(pid).size() <= WeaponSkillEngine.MAX_RECENT_CASTS_PER_PLAYER);
            }
        }

        // Cleanup lifecycle (simulating quit / disable / reload)
        for (UUID pid : List.of(id1, id2)) {
            pinEngine.clearOwner(pid);
            engine.clearPlayerDiagnostics(pid);
            cooldowns.clearPlayer(pid);
            store.clearEntity(pid);
        }

        assertEquals(0, pinEngine.scopedCount());
        assertEquals(0, pinEngine.pruneExpired());
        assertTrue(engine.getLastCast(id1).isEmpty());
        assertTrue(engine.getLastCast(id2).isEmpty());
        assertFalse(cooldowns.isOnCooldown(id1, orb.id(), WeaponTriggerType.RIGHT_CLICK));
        assertFalse(cooldowns.isOnCooldown(id2, orb.id(), WeaponTriggerType.RIGHT_CLICK));
        assertEquals("NORMAL", engine.getForm(id1, "shadowmancer_form", "NORMAL"));
        assertEquals("NORMAL", engine.getForm(id2, "shadowmancer_form", "NORMAL"));
    }
}
