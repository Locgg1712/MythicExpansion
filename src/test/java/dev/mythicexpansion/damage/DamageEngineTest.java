package dev.mythicexpansion.damage;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.damage.*;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DamageEngineTest {

    @Test
    void calculatesElementalResistanceCritAndAbsorption() {
        DamageEngine engine = new DamageEngine(PluginConfig.defaults());
        DamageModifierProfile profile = new DamageModifierProfile(
                Map.of("FIRE", 0.5, "ICE", 1.5),
                Set.of("VOID"),
                Map.of("ICE", 25.0)
        );

        // Fire damage: 100 * 1.0 * 0.5 = 50
        DamageCalculationRequest fireReq = new DamageCalculationRequest(
                100.0, DamageElement.FIRE, 1.0, 0.0, 1.5, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult fireRes = engine.calculate(fireReq, profile, () -> 0.9);
        assertEquals(50.0, fireRes.finalDamage(), 1e-9);
        assertFalse(fireRes.critical());
        assertFalse(fireRes.immune());

        // Ice crit damage: 100 * 1.0 * 1.5 (vuln) * 2.0 (crit) = 300 - 25 absorb = 275
        DamageCalculationRequest iceReq = new DamageCalculationRequest(
                100.0, DamageElement.ICE, 1.0, 1.0, 2.0, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult iceRes = engine.calculate(iceReq, profile, () -> 0.1);
        assertEquals(275.0, iceRes.finalDamage(), 1e-9);
        assertEquals(25.0, iceRes.absorbedAmount(), 1e-9);
        assertTrue(iceRes.critical());

        // Void immunity -> 0 damage
        DamageCalculationRequest voidReq = new DamageCalculationRequest(
                999.0, DamageElement.VOID, 1.0, 1.0, 3.0, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult voidRes = engine.calculate(voidReq, profile, () -> 0.0);
        assertTrue(voidRes.immune());
        assertEquals(0.0, voidRes.finalDamage(), 1e-9);
    }

    @Test
    void guardsAgainstRecursiveDamageLoops() {
        DamageEventGuard guard = new DamageEventGuard();
        UUID victim = UUID.randomUUID();
        AtomicInteger executions = new AtomicInteger();

        guard.runGuarded(victim, () -> {
            executions.incrementAndGet();
            assertTrue(guard.isGuarded(victim));
            // Recursive re-entry for same victim is ignored
            guard.runGuarded(victim, executions::incrementAndGet);
        });

        assertEquals(1, executions.get());
        assertFalse(guard.isGuarded(victim));
    }

    @Test
    void mergesBaseMobProfilesWithTimedAndChargeLimitedAuras() {
        long[] clock = {1_000L};
        DamageEngine engine = new DamageEngine(PluginConfig.defaults(), () -> clock[0]);
        UUID victim = UUID.randomUUID();

        // Permanent entity base profile: 0.5x FIRE, 10 flat PHYSICAL absorb
        engine.setEntityProfile(victim, new DamageModifierProfile(
                Map.of("FIRE", 0.5),
                Set.of(),
                Map.of("PHYSICAL", 10.0)
        ));

        // Timed aura (expires at 6000ms, 2 charges): 0.5x FIRE (stacks to 0.25x), +15 PHYSICAL absorb (sums to 25), VOID immunity
        engine.applyTimedAura(victim, new DamageEngine.TimedDamageAura(
                "frost_shield",
                new DamageModifierProfile(Map.of("FIRE", 0.5), Set.of("VOID"), Map.of("PHYSICAL", 15.0)),
                6_000L,
                2,
                false,
                "ReflectPulse"
        ));

        DamageModifierProfile merged = engine.resolveProfile(victim, null);
        assertEquals(0.25, merged.resistanceMultiplier(DamageElement.FIRE), 1e-9);
        assertEquals(25.0, merged.flatAbsorption(DamageElement.PHYSICAL), 1e-9);
        assertTrue(merged.isImmune(DamageElement.VOID));
        assertEquals(1, engine.totalActiveAuraCount());

        // Hit 1 consumes 1 charge and returns onDamagedSkill
        var hit1 = engine.consumeHitAuras(victim);
        assertFalse(hit1.cancelDamage());
        assertEquals(java.util.List.of("ReflectPulse"), hit1.triggeredSkills());
        assertEquals(1, engine.getActiveAuras(victim).size());

        // Hit 2 consumes final charge -> aura depleted and removed automatically
        var hit2 = engine.consumeHitAuras(victim);
        assertEquals(java.util.List.of("ReflectPulse"), hit2.triggeredSkills());
        assertTrue(engine.getActiveAuras(victim).isEmpty());

        // Re-apply timed aura and verify clock expiration
        engine.applyTimedAura(victim, new DamageEngine.TimedDamageAura(
                "temp_ward",
                new DamageModifierProfile(Map.of("ICE", 0.1), Set.of(), Map.of()),
                5_000L,
                0,
                true,
                ""
        ));
        assertEquals(1, engine.getActiveAuras(victim).size());
        clock[0] = 5_000L;
        assertTrue(engine.getActiveAuras(victim).isEmpty());
    }

    @Test
    void parsesAndAppliesMxOnDamagedMechanicFromMythicLineConfig() {
        long[] clock = {10_000L};
        DamageEngine engine = new DamageEngine(PluginConfig.defaults(), () -> clock[0]);
        var resolver = new dev.mythicexpansion.modules.variable.VariableResolver(
                dev.mythicexpansion.modules.math.ExpressionEngine.defaultEngine(),
                new dev.mythicexpansion.modules.variable.VariableStore(),
                new dev.mythicexpansion.core.integration.PlaceholderApiBridge(false)
        );

        UUID victimId = UUID.randomUUID();
        io.lumine.mythic.api.adapters.AbstractEntity mockTarget = (io.lumine.mythic.api.adapters.AbstractEntity) java.lang.reflect.Proxy.newProxyInstance(
                io.lumine.mythic.api.adapters.AbstractEntity.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.adapters.AbstractEntity.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> victimId;
                    case "isLiving" -> false;
                    default -> null;
                }
        );

        var applyCfg = new io.lumine.mythic.core.config.MythicLineConfigImpl(
                "mxOnDamaged{auraName=aegis;modifiers=\"FIRE 0.4, ICE:1.5\";immunities=\"VOID\";absorption=\"PHYSICAL 20\";duration=100;charges=3;onHitSkill=CounterShock}"
        );
        MxOnDamagedMechanic applyMech = new MxOnDamagedMechanic(engine, resolver, applyCfg);
        assertEquals(io.lumine.mythic.api.skills.SkillResult.SUCCESS, applyMech.castAtEntity(null, mockTarget));

        var resolved = engine.resolveProfile(victimId, null);
        assertEquals(0.4, resolved.resistanceMultiplier(DamageElement.FIRE), 1e-9);
        assertEquals(1.5, resolved.resistanceMultiplier(DamageElement.ICE), 1e-9);
        assertEquals(20.0, resolved.flatAbsorption(DamageElement.PHYSICAL), 1e-9);
        assertTrue(resolved.isImmune(DamageElement.VOID));
        assertEquals(1, engine.getActiveAuras(victimId).size());
        assertEquals(15_000L, engine.getActiveAuras(victimId).get(0).expiresAtMillis());

        var clearCfg = new io.lumine.mythic.core.config.MythicLineConfigImpl("mxOnDamaged{action=clear;auraName=aegis}");
        MxOnDamagedMechanic clearMech = new MxOnDamagedMechanic(engine, resolver, clearCfg);
        assertEquals(io.lumine.mythic.api.skills.SkillResult.SUCCESS, clearMech.castAtEntity(null, mockTarget));
        assertTrue(engine.getActiveAuras(victimId).isEmpty());
    }

    @Test
    void appliesOrderedAddMultiplySetMinMaxDamageModifierRules() {
        DamageEngine engine = new DamageEngine(PluginConfig.defaults());
        var parsedRules = MxOnDamagedMechanic.parseModifierRules("FIRE ADD 20, FIRE MULTIPLY 1.5, * MAX 100, ICE SET 12, * MIN 5");
        assertEquals(5, parsedRules.size());

        DamageModifierProfile profile = new DamageModifierProfile(
                Map.of("FIRE", 0.5),
                Set.of(),
                Map.of("FIRE", 10.0),
                parsedRules
        );

        // FIRE: base 100 -> +20 (120) -> *1.5 (180) -> *0.5 res (90) -> -10 absorb (80) -> clamped [5, 100] = 80
        DamageCalculationRequest fireReq = new DamageCalculationRequest(
                100.0, DamageElement.FIRE, 1.0, 0.0, 1.5, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        DamageCalculationResult fireRes = engine.calculate(fireReq, profile, () -> 1.0);
        assertEquals(80.0, fireRes.finalDamage(), 1e-9);

        // FIRE huge base 1000 -> capped by * MAX 100
        DamageCalculationRequest hugeFire = new DamageCalculationRequest(
                1000.0, DamageElement.FIRE, 1.0, 0.0, 1.5, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        assertEquals(100.0, engine.calculate(hugeFire, profile, () -> 1.0).finalDamage(), 1e-9);

        // ICE: SET 12 overrides base 500
        DamageCalculationRequest iceReq = new DamageCalculationRequest(
                500.0, DamageElement.ICE, 1.0, 0.0, 1.5, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        assertEquals(12.0, engine.calculate(iceReq, profile, () -> 1.0).finalDamage(), 1e-9);

        // PHYSICAL tiny damage 1 -> raised to * MIN 5
        DamageCalculationRequest tinyPhys = new DamageCalculationRequest(
                1.0, DamageElement.PHYSICAL, 1.0, 0.0, 1.5, false, false, false,
                UUID.randomUUID(), UUID.randomUUID(), "test"
        );
        assertEquals(5.0, engine.calculate(tinyPhys, profile, () -> 1.0).finalDamage(), 1e-9);
    }
}
