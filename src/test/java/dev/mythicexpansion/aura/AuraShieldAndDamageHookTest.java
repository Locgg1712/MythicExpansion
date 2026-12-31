package dev.mythicexpansion.aura;

import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Entity;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies shield absorption, {@code triggerOnAbsorbed}, exact shield-break snapshot dispatch,
 * 0-damage hits, {@code cancelOnDamage} preservation, and counter-attack re-entrancy guards.
 */
class AuraShieldAndDamageHookTest {

    private static AuraEngine.AuraConfig shield(String name, double absorb, String onDamagedSkill, boolean triggerOnAbsorbed) {
        return new AuraEngine.AuraConfig(
                name, 200, 20, 1, 0,
                "", "", "", "", "",
                false, false, false,
                "", "", "", false, false,
                Set.of("DAMAGE_ABSORB"),
                Map.of(), "", "", "", "", "", "", "",
                onDamagedSkill, absorb, triggerOnAbsorbed
        );
    }

    private static AuraEngine.AuraConfig fragileChannel(String name) {
        return new AuraEngine.AuraConfig(
                name, 200, 20, 1, 0,
                "", "", "", "", "",
                false, true, false,
                "", "", "", false, false,
                Set.of(), Map.of(), "", "", "", "", "", "", "",
                "", 0.0, false
        );
    }

    @Test
    void zeroDamageHitDoesNotConsumeShieldOrCancelChannel() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID victim = UUID.randomUUID();
        engine.applyAura(victim, shield("ward", 20.0, "OnHit", false), null, null);
        engine.applyAura(victim, fragileChannel("channel"), null, null);

        AuraEngine.DamageOutcome out = engine.handleIncomingDamage(victim, 0.0);
        assertEquals(0.0, out.originalDamage(), 1e-6);
        assertEquals(0.0, out.remainingDamage(), 1e-6);
        assertEquals(0.0, out.absorbedDamage(), 1e-6);
        assertFalse(out.fullyAbsorbed());
        assertFalse(out.cancelled());
        assertEquals(List.of("OnHit"), out.triggeredSkills());
        assertTrue(engine.hasAura(victim, "ward"));
        assertTrue(engine.hasAura(victim, "channel"));
    }

    @Test
    void partialAbsorbBreaksShieldFiresHookAndCancelsChannel() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);
        UUID victim = UUID.randomUUID();
        engine.applyAura(victim, shield("ward", 15.0, "OnBreakHit", false), null, null);
        engine.applyAura(victim, fragileChannel("channel"), null, null);

        AuraEngine.DamageOutcome out = engine.handleIncomingDamage(victim, 20.0);
        assertEquals(20.0, out.originalDamage(), 1e-6);
        assertEquals(5.0, out.remainingDamage(), 1e-6);
        assertEquals(15.0, out.absorbedDamage(), 1e-6);
        assertFalse(out.fullyAbsorbed());
        assertFalse(out.cancelled());
        assertEquals(List.of("OnBreakHit"), out.triggeredSkills());
        assertFalse(engine.hasAura(victim, "ward"));
        assertFalse(engine.hasAura(victim, "channel"));
    }

    @Test
    void fullAbsorbRespectsTriggerOnAbsorbedAndPreservesChannel() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);

        UUID victimTrue = UUID.randomUUID();
        engine.applyAura(victimTrue, shield("ward", 25.0, "CounterAlways", true), null, null);
        engine.applyAura(victimTrue, fragileChannel("channel"), null, null);
        AuraEngine.DamageOutcome outTrue = engine.handleIncomingDamage(victimTrue, 10.0);
        assertTrue(outTrue.fullyAbsorbed());
        assertTrue(outTrue.cancelled());
        assertEquals(10.0, outTrue.absorbedDamage(), 1e-6);
        assertEquals(0.0, outTrue.remainingDamage(), 1e-6);
        assertEquals(List.of("CounterAlways"), outTrue.triggeredSkills());
        assertTrue(engine.hasAura(victimTrue, "ward"));
        assertTrue(engine.hasAura(victimTrue, "channel"));

        UUID victimFalse = UUID.randomUUID();
        engine.applyAura(victimFalse, shield("ward", 25.0, "CounterOnlyOnHpLoss", false), null, null);
        engine.applyAura(victimFalse, fragileChannel("channel"), null, null);
        AuraEngine.DamageOutcome outFalse = engine.handleIncomingDamage(victimFalse, 10.0);
        assertTrue(outFalse.fullyAbsorbed());
        assertTrue(outFalse.cancelled());
        assertEquals(List.of(), outFalse.triggeredSkills());
        assertTrue(engine.hasAura(victimFalse, "ward"));
        assertTrue(engine.hasAura(victimFalse, "channel"));
    }

    @Test
    void exactShieldBreakStillSnapshotsBreakingAuraHook() {
        AtomicLong clock = new AtomicLong(1_000L);
        AuraEngine engine = new AuraEngine(null, null, null, clock::get);

        UUID victimTrue = UUID.randomUUID();
        engine.applyAura(victimTrue, shield("ward", 10.0, "BreakCounter", true), null, null);
        AuraEngine.DamageOutcome outTrue = engine.handleIncomingDamage(victimTrue, 10.0);
        assertTrue(outTrue.fullyAbsorbed());
        assertFalse(engine.hasAura(victimTrue, "ward"));
        assertEquals(List.of("BreakCounter"), outTrue.triggeredSkills());

        UUID victimFalse = UUID.randomUUID();
        engine.applyAura(victimFalse, shield("ward", 10.0, "HpOnlyCounter", false), null, null);
        AuraEngine.DamageOutcome outFalse = engine.handleIncomingDamage(victimFalse, 10.0);
        assertTrue(outFalse.fullyAbsorbed());
        assertFalse(engine.hasAura(victimFalse, "ward"));
        assertEquals(List.of(), outFalse.triggeredSkills());
    }

    @Test
    void pingPongCounterAttacksStopCleanlyViaReEntrancyGuard() {
        AtomicLong clock = new AtomicLong(1_000L);
        UUID idA = UUID.randomUUID();
        UUID idB = UUID.randomUUID();
        Entity entityA = Mockito.mock(Entity.class);
        Entity entityB = Mockito.mock(Entity.class);
        Mockito.when(entityA.getUniqueId()).thenReturn(idA);
        Mockito.when(entityB.getUniqueId()).thenReturn(idB);
        Server server = Mockito.mock(Server.class);

        AtomicReference<AuraEngine> engineRef = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        List<String> executed = new ArrayList<>();

        MetaSkillParameterService svc = Mockito.mock(MetaSkillParameterService.class);
        Mockito.when(svc.invokeSkill(
                Mockito.anyString(),
                Mockito.any(),
                Mockito.nullable(AbstractEntity.class),
                Mockito.nullable(AbstractLocation.class),
                Mockito.anyMap(),
                Mockito.anyBoolean(),
                Mockito.nullable(OriginSpec.class)
        )).thenAnswer(inv -> {
            String skill = inv.getArgument(0);
            executed.add(skill);
            calls.incrementAndGet();
            if ("CounterA".equals(skill)) {
                engineRef.get().handleIncomingDamage(idB, 5.0);
            } else if ("CounterB".equals(skill)) {
                engineRef.get().handleIncomingDamage(idA, 5.0);
            }
            return true;
        });

        AuraEngine engine = new AuraEngine(null, null, svc, clock::get);
        engineRef.set(engine);
        SkillMetadata meta = Mockito.mock(SkillMetadata.class);
        Mockito.when(meta.deepClone()).thenReturn(meta);

        engine.applyAura(idA, shield("thorns_a", 0.0, "CounterA", true), meta, null);
        engine.applyAura(idB, shield("thorns_b", 0.0, "CounterB", true), meta, null);

        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(() -> Bukkit.getEntity(idA)).thenReturn(entityA);
            bukkit.when(() -> Bukkit.getEntity(idB)).thenReturn(entityB);

            AuraEngine.DamageOutcome outcome = engine.handleIncomingDamage(idA, 5.0);
            assertEquals(5.0, outcome.remainingDamage(), 1e-6);
            assertEquals(List.of("CounterA", "CounterB"), executed);
            assertEquals(2, calls.get());
        }
    }
}
