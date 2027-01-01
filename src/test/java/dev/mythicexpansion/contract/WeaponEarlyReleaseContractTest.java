package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCastResult;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillBinding;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Contract tests for single-use early-release weapon bindings, cooldown preservation on
 * rejected skill conditions, cancel cleanup via {@code terminated=true}, and native
 * {@code caster.mx.aura.stacks/has} expression resolution.
 */
@Tag("contract")
class WeaponEarlyReleaseContractTest {

    private static AuraEngine.AuraConfig wardConfig(String onEnd, String onTerminate) {
        return new AuraEngine.AuraConfig(
                "ws_ward_active", 50, 10, 1, 0,
                "", "", onEnd, "", onTerminate,
                false, false, false,
                "", "", "", false, false,
                Set.of(), Map.of(), "", "", "", "", "", "", "",
                "", 0.0, false
        );
    }

    private static AuraEngine.AuraConfig stackAura(String name, int maxStacks) {
        return new AuraEngine.AuraConfig(
                name, 60, 20, maxStacks, 0,
                "", "", "", "", "",
                false, false, false,
                "", "", "", false, false,
                Set.of(), Map.of(), "", "", "", "", "", "", "",
                "", 0.0, false
        );
    }

    private static Player fakePlayer(UUID id, String name) {
        Player p = mock(Player.class);
        when(p.getUniqueId()).thenReturn(id);
        when(p.getName()).thenReturn(name);
        return p;
    }

    private static WeaponRegistry loadTestRegistry(boolean noCooldown) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                weapons:
                  TestShield:
                    fallbackMaterial: NETHERITE_SWORD
                    forms: [WARDEN, RIFT]
                    defaultForm: WARDEN
                    formVariable: ws_form
                    noCooldown: %s
                    actionBar: false
                    triggers:
                      RIGHT_CLICK:
                        skill: WS_EldritchWard
                        cooldown: %s
                        releaseSkill: WS_Ward_ToggleOff
                        releaseAura: ws_ward_active
                      SHIFT_LEFT_CLICK:
                        skill: WS_Singularity
                        cooldown: 10.0
                """.formatted(noCooldown, noCooldown ? "0.0" : "8.0"));
        WeaponRegistry registry = new WeaponRegistry(null, null);
        assertEquals(1, registry.loadFromConfiguration(yaml, 350L, 20));
        return registry;
    }

    private static MetaSkillParameterService recordingSkills(List<String> fired) {
        MetaSkillParameterService svc = mock(MetaSkillParameterService.class);
        Mockito.doAnswer(inv -> {
            fired.add(inv.getArgument(0, String.class));
            return true;
        }).when(svc).invokeSkill(
                Mockito.anyString(),
                Mockito.nullable(SkillMetadata.class),
                Mockito.nullable(AbstractEntity.class),
                Mockito.nullable(AbstractLocation.class),
                Mockito.anyMap(),
                Mockito.anyBoolean(),
                Mockito.nullable(dev.mythicexpansion.core.context.OriginSpec.class)
        );
        return svc;
    }

    @Test
    void parsesReleaseSkillAndReleaseAuraFromYaml() throws Exception {
        WeaponRegistry registry = loadTestRegistry(false);
        WeaponSkillBinding rmb = registry.getById("TestShield").orElseThrow().getBinding(WeaponTriggerType.RIGHT_CLICK);
        assertNotNull(rmb);
        assertTrue(rmb.hasEarlyRelease());
        assertEquals("WS_Ward_ToggleOff", rmb.releaseSkill());
        assertEquals("ws_ward_active", rmb.releaseAura());

        WeaponSkillBinding slmb = registry.getById("TestShield").orElseThrow().getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK);
        assertNotNull(slmb);
        assertFalse(slmb.hasEarlyRelease());
    }

    @Test
    void earlyReleaseFiresOnceWhilePreservingEightSecondCooldown() throws Exception {
        AtomicLong clock = new AtomicLong(1_000L);
        List<String> auraHooks = new ArrayList<>();
        AuraEngine auraEngine = new AuraEngine(null, null, recordingSkills(auraHooks), clock::get);
        WeaponRegistry registry = loadTestRegistry(false);
        WeaponDefinition weapon = registry.getById("TestShield").orElseThrow();
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cd, new VariableStore(), false);
        engine.setClockMillis(clock::get);
        engine.setAuraActiveChecker(auraEngine::hasAura);
        engine.setAuraTerminator((pid, aura) -> auraEngine.removeAura(pid, aura, true));

        UUID pid = UUID.randomUUID();
        Player player = fakePlayer(pid, "Alice");
        Server server = mock(Server.class);
        SkillMetadata meta = mock(SkillMetadata.class);
        when(meta.deepClone()).thenReturn(meta);

        List<String> invoked = new ArrayList<>();
        engine.setSkillInvoker((p, skill, castId) -> {
            invoked.add(skill);
            if ("WS_EldritchWard".equals(skill)) {
                auraEngine.applyAura(p.getUniqueId(), wardConfig("WS_Ward_Discharge", "WS_Ward_CancelCleanup"), meta, null);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "activated");
            }
            if ("WS_Ward_ToggleOff".equals(skill)) {
                auraEngine.removeAura(p.getUniqueId(), "ws_ward_active", false);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "released");
            }
            return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "unexpected");
        });

        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(() -> Bukkit.getEntity(pid)).thenReturn(player);

            // Tick 0: activate Ward
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            assertTrue(auraEngine.hasAura(pid, "ws_ward_active"));
            assertEquals(8.0, cd.getRemainingSeconds(pid, weapon.id(), WeaponTriggerType.RIGHT_CLICK, ""), 1e-6);

            // Tick 25 (1.25s): early release once, cooldown remains 6.75s
            clock.addAndGet(1_250L);
            var rel = engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK);
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, rel.outcome());
            assertEquals("WS_Ward_ToggleOff", rel.skillName());
            assertTrue(rel.detail().startsWith("early-release from "));
            assertFalse(auraEngine.hasAura(pid, "ws_ward_active"));
            assertEquals(List.of("WS_Ward_Discharge"), auraHooks);
            assertEquals(6.75, cd.getRemainingSeconds(pid, weapon.id(), WeaponTriggerType.RIGHT_CLICK, ""), 1e-6);

            // Rapid double click at tick 25 -> ON_COOLDOWN, no second discharge
            var second = engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK);
            assertEquals(WeaponCastResult.CastOutcome.ON_COOLDOWN, second.outcome());
            assertEquals(List.of("WS_Ward_Discharge"), auraHooks);

            // Tick 50 (2.5s): aura expiry does NOT fire a second discharge
            clock.addAndGet(1_250L);
            assertFalse(auraEngine.hasAura(pid, "ws_ward_active"));
            assertEquals(List.of("WS_Ward_Discharge"), auraHooks);

            // Tick 159 (7.95s): still blocked before 8s
            clock.addAndGet(5_450L);
            assertEquals(WeaponCastResult.CastOutcome.ON_COOLDOWN, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());

            // Tick 160 (8.0s): can activate again
            clock.addAndGet(50L);
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            assertTrue(auraEngine.hasAura(pid, "ws_ward_active"));
            assertEquals(List.of("WS_EldritchWard", "WS_Ward_ToggleOff", "WS_EldritchWard"), invoked);
        }
    }

    @Test
    void naturalExpiryAtTick50BlocksLateEarlyReleaseAndFiresOnce() throws Exception {
        AtomicLong clock = new AtomicLong(1_000L);
        List<String> auraHooks = new ArrayList<>();
        AuraEngine auraEngine = new AuraEngine(null, null, recordingSkills(auraHooks), clock::get);
        WeaponRegistry registry = loadTestRegistry(false);
        WeaponDefinition weapon = registry.getById("TestShield").orElseThrow();
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cd, new VariableStore(), false);
        engine.setClockMillis(clock::get);
        engine.setAuraActiveChecker(auraEngine::hasAura);
        engine.setAuraTerminator((pid, aura) -> auraEngine.removeAura(pid, aura, true));
        UUID pid = UUID.randomUUID();
        Player p = fakePlayer(pid, "Bob");
        Server server = mock(Server.class);
        SkillMetadata meta = mock(SkillMetadata.class);
        when(meta.deepClone()).thenReturn(meta);
        engine.setSkillInvoker((pl, skill, castId) -> {
            if ("WS_EldritchWard".equals(skill)) {
                auraEngine.applyAura(pl.getUniqueId(), wardConfig("WS_Ward_Discharge", "WS_Ward_CancelCleanup"), meta, null);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "activated");
            }
            auraEngine.removeAura(pl.getUniqueId(), "ws_ward_active", false);
            return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "released");
        });

        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(() -> Bukkit.getEntity(pid)).thenReturn(p);
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(p, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            clock.addAndGet(2_500L);
            assertFalse(auraEngine.hasAura(pid, "ws_ward_active"));
            assertEquals(List.of("WS_Ward_Discharge"), auraHooks);
            assertEquals(WeaponCastResult.CastOutcome.ON_COOLDOWN, engine.triggerDetailed(p, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            assertEquals(List.of("WS_Ward_Discharge"), auraHooks);
        }
    }

    @Test
    void twoPlayersIsolatedAndCancelPathsTerminateWithoutDischarge() throws Exception {
        AtomicLong clock = new AtomicLong(1_000L);
        List<String> hooksA = new ArrayList<>();
        List<String> hooksB = new ArrayList<>();
        UUID idA = UUID.randomUUID();
        UUID idB = UUID.randomUUID();
        MetaSkillParameterService svc = mock(MetaSkillParameterService.class);
        Mockito.doAnswer(inv -> {
            String sk = inv.getArgument(0, String.class);
            if ("WS_Ward_Discharge".equals(sk) || "WS_Ward_CancelCleanup".equals(sk)) {
                hooksA.add(sk);
            }
            return true;
        }).when(svc).invokeSkill(
                Mockito.anyString(),
                Mockito.nullable(SkillMetadata.class),
                Mockito.nullable(AbstractEntity.class),
                Mockito.nullable(AbstractLocation.class),
                Mockito.anyMap(),
                Mockito.anyBoolean(),
                Mockito.nullable(dev.mythicexpansion.core.context.OriginSpec.class)
        );
        AuraEngine auraEngine = new AuraEngine(null, null, svc, clock::get);
        WeaponRegistry registry = loadTestRegistry(false);
        WeaponDefinition weapon = registry.getById("TestShield").orElseThrow();
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cd, new VariableStore(), false);
        engine.setClockMillis(clock::get);
        engine.setAuraActiveChecker(auraEngine::hasAura);
        engine.setAuraTerminator((pid, aura) -> auraEngine.removeAura(pid, aura, true));
        Server server = mock(Server.class);
        SkillMetadata meta = mock(SkillMetadata.class);
        when(meta.deepClone()).thenReturn(meta);
        engine.setSkillInvoker((p, skill, castId) -> {
            if ("WS_EldritchWard".equals(skill)) {
                auraEngine.applyAura(p.getUniqueId(), wardConfig("WS_Ward_Discharge", "WS_Ward_CancelCleanup"), meta, null);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "ok");
            }
            auraEngine.removeAura(p.getUniqueId(), "ws_ward_active", false);
            return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "released");
        });

        Player a = fakePlayer(idA, "Alice");
        Player b = fakePlayer(idB, "Bob");
        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(() -> Bukkit.getEntity(idA)).thenReturn(a);
            bukkit.when(() -> Bukkit.getEntity(idB)).thenReturn(b);

            assertTrue(engine.trigger(a, weapon, WeaponTriggerType.RIGHT_CLICK));
            assertTrue(engine.trigger(b, weapon, WeaponTriggerType.RIGHT_CLICK));

            // Player A releases early; Player B must remain active
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(a, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            assertFalse(auraEngine.hasAura(idA, "ws_ward_active"));
            assertTrue(auraEngine.hasAura(idB, "ws_ward_active"));
            assertEquals(List.of("WS_Ward_Discharge"), hooksA);

            // Cancel Player B via unequip/swap/reload -> invokes onTerminateSkill, NOT onEndSkill
            hooksA.clear();
            engine.cancelActiveReleasesExceptWeapon(idB, "OtherWeapon");
            assertFalse(auraEngine.hasAura(idB, "ws_ward_active"));
            assertEquals(List.of("WS_Ward_CancelCleanup"), hooksA);
            assertEquals(0, hooksB.size());
        }
    }

    @Test
    void noCoolSupportsSingleUseEarlyReleaseAndRejectedCastSkipsCooldown() throws Exception {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine auraEngine = new AuraEngine(null, null, null, clock::get);
        WeaponRegistry registry = loadTestRegistry(true);
        WeaponDefinition weapon = registry.getById("TestShield").orElseThrow();
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cd, new VariableStore(), false);
        engine.setClockMillis(clock::get);
        engine.setAuraActiveChecker(auraEngine::hasAura);
        engine.setAuraTerminator((pid, aura) -> auraEngine.removeAura(pid, aura, true));
        AtomicInteger activations = new AtomicInteger();
        engine.setSkillInvoker((p, skill, castId) -> {
            if ("WS_EldritchWard".equals(skill)) {
                activations.incrementAndGet();
                auraEngine.applyAura(p.getUniqueId(), wardConfig("Discharge", "Cancel"), null, null);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "ok");
            }
            if ("WS_Ward_ToggleOff".equals(skill)) {
                auraEngine.removeAura(p.getUniqueId(), "ws_ward_active", false);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "released");
            }
            return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "cond failed");
        });

        Player p = fakePlayer(UUID.randomUUID(), "NoCoolUser");
        assertEquals("WS_EldritchWard", engine.triggerDetailed(p, weapon, WeaponTriggerType.RIGHT_CLICK).skillName());
        assertEquals(1, activations.get());
        assertEquals("WS_Ward_ToggleOff", engine.triggerDetailed(p, weapon, WeaponTriggerType.RIGHT_CLICK).skillName());
        assertEquals(1, activations.get());
        assertEquals("WS_EldritchWard", engine.triggerDetailed(p, weapon, WeaponTriggerType.RIGHT_CLICK).skillName());
        assertEquals(2, activations.get());

        // Rejected cast must NOT set cooldown even on normal weapon
        WeaponRegistry normalReg = loadTestRegistry(false);
        WeaponDefinition normal = normalReg.getById("TestShield").orElseThrow();
        WeaponCooldownManager normalCd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine normalEngine = new WeaponSkillEngine(normalReg, normalCd, new VariableStore(), false);
        normalEngine.setSkillInvoker((pl, sk, cid) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "Skill conditions not met"));
        assertEquals(WeaponCastResult.CastOutcome.REJECTED_BY_API,
                normalEngine.triggerDetailed(p, normal, WeaponTriggerType.SHIFT_LEFT_CLICK).outcome());
        assertEquals(0.0, normalCd.getRemainingSeconds(p.getUniqueId(), normal.id(), WeaponTriggerType.SHIFT_LEFT_CLICK, ""), 1e-6);
    }

    @Test
    void variableResolverComputesCasterStacksAndAllSixteenShieldBitmasks() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine auraEngine = new AuraEngine(null, null, null, clock::get);
        VariableStore store = new VariableStore();
        VariableResolver resolver = new VariableResolver(new ExpressionEngine(128, 256, 32, 0.0), store, null);
        resolver.setAuraEngine(auraEngine);

        UUID caster = UUID.randomUUID();
        UUID victim = UUID.randomUUID();
        // Victim holds 5 stacks throughout; caster formula must ignore victim stacks!
        for (int i = 0; i < 5; i++) {
            auraEngine.applyAura(victim, stackAura("ws_ward_charge", 5), null, null);
        }
        VariableContext ctx = VariableContext.builder().casterId(caster).targetId(victim).build();
        int[] expected = {14, 18, 22, 26, 30, 34, 34};
        for (int hits = 0; hits <= 6; hits++) {
            if (hits > 0) {
                auraEngine.applyAura(caster, stackAura("ws_ward_charge", 5), null, null);
            }
            double dmg = resolver.resolveDouble("14+4*min(5,<caster.mx.aura.stacks.ws_ward_charge>)", ctx, -1.0);
            assertEquals(expected[hits], dmg, 1e-6, "hits=" + hits);
        }

        // All 16 shield-slot bitmasks (s1..s4 busy/free)
        String[] slots = {"ws_s1_out", "ws_s2_out", "ws_s3_out", "ws_s4_out"};
        String freeExpr = "(1-<caster.mx.aura.has.ws_s1_out>)+(1-<caster.mx.aura.has.ws_s2_out>)+(1-<caster.mx.aura.has.ws_s3_out>)+(1-<caster.mx.aura.has.ws_s4_out>)";
        for (int mask = 0; mask < 16; mask++) {
            int busy = 0;
            for (int bit = 0; bit < 4; bit++) {
                auraEngine.removeAura(caster, slots[bit], true);
                if ((mask & (1 << bit)) != 0) {
                    auraEngine.applyAura(caster, stackAura(slots[bit], 1), null, null);
                    busy++;
                }
            }
            int free = resolver.resolveInt(freeExpr, ctx, -1);
            assertEquals(4 - busy, free, "mask=" + Integer.toBinaryString(mask));
        }
    }

    @Test
    void simultaneousExpiryReentrantReadFiresEachOnEndStrictlyOnce() throws Exception {
        AtomicLong clock = new AtomicLong(1_000L);
        List<String> fired = new ArrayList<>();
        UUID pid = UUID.randomUUID();
        Player player = fakePlayer(pid, "Alice");
        when(player.isValid()).thenReturn(true);
        when(player.isDead()).thenReturn(false);
        Server server = mock(Server.class);
        SkillMetadata meta = mock(SkillMetadata.class);
        when(meta.deepClone()).thenReturn(meta);

        AuraEngine[] holder = new AuraEngine[1];
        MetaSkillParameterService svc = mock(MetaSkillParameterService.class);
        Mockito.doAnswer(inv -> {
            String skill = inv.getArgument(0, String.class);
            fired.add(skill);
            // Simulate WS_ShieldHud_Update reading BOTH sibling auras lazily during onEndSkill
            holder[0].hasAura(pid, "ws_s1_out");
            holder[0].hasAura(pid, "ws_s2_out");
            return true;
        }).when(svc).invokeSkill(
                Mockito.anyString(),
                Mockito.nullable(SkillMetadata.class),
                Mockito.nullable(AbstractEntity.class),
                Mockito.nullable(AbstractLocation.class),
                Mockito.anyMap(),
                Mockito.anyBoolean(),
                Mockito.nullable(dev.mythicexpansion.core.context.OriginSpec.class)
        );
        AuraEngine auraEngine = new AuraEngine(null, null, svc, clock::get);
        holder[0] = auraEngine;

        AuraEngine.AuraConfig s1 = new AuraEngine.AuraConfig(
                "ws_s1_out", 70, 20, 1, 0, "", "", "Return1", "", "",
                false, false, false, "", "", "", false, false,
                Set.of(), Map.of(), "", "", "", "", "", "", "", "", 0.0, false);
        AuraEngine.AuraConfig s2 = new AuraEngine.AuraConfig(
                "ws_s2_out", 70, 20, 1, 0, "", "", "Return2", "", "",
                false, false, false, "", "", "", false, false,
                Set.of(), Map.of(), "", "", "", "", "", "", "", "", 0.0, false);

        auraEngine.applyAura(pid, s1, meta, null);
        auraEngine.applyAura(pid, s2, meta, null);
        clock.addAndGet(3_500L);

        var tickAll = AuraEngine.class.getDeclaredMethod("tickAll");
        tickAll.setAccessible(true);
        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(() -> Bukkit.getEntity(pid)).thenReturn(player);
            tickAll.invoke(auraEngine);
        }

        assertEquals(2, fired.size(), "Expected strictly 1 onEndSkill per aura, got: " + fired);
        assertTrue(fired.contains("Return1") && fired.contains("Return2"), "fired=" + fired);
        assertEquals(0, auraEngine.getActiveCount());
    }
}
