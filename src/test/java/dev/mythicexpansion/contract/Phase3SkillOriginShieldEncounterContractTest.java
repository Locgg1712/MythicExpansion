package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.core.encounter.EncounterManager;
import dev.mythicexpansion.modules.damage.DamageAuditEntry;
import dev.mythicexpansion.modules.damage.DamageCalculationRequest;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.damage.DamageModifierProfile;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class Phase3SkillOriginShieldEncounterContractTest {

    @Test
    void precompiledExpressionsAndParameterScopesStayIsolatedAcrossConcurrentCasts() {
        ExpressionEngine expr = ExpressionEngine.defaultEngine();
        Map<String, String> errors = expr.precompileAll(List.of("base + 10 * level", "1 + (", "  "));
        assertEquals(1, errors.size());
        assertTrue(errors.containsKey("1 + ("));
        assertEquals(1, expr.cacheSize());

        ParameterScope castA = ParameterScope.root(Map.of("dmg", "20"));
        ParameterScope castB = ParameterScope.root(Map.of("dmg", "35"));
        ParameterScope childA = castA.createChild(Map.of("dmg", "99"), Map.of(), true);
        ParameterScope childB = castB.createChild(Map.of("extra", "5"), Map.of(), true);

        // Delayed read on parent casts stays completely isolated despite child override
        assertEquals("20", castA.get("dmg").orElseThrow());
        assertEquals("35", castB.get("dmg").orElseThrow());
        assertEquals("99", childA.get("dmg").orElseThrow());
        assertEquals("35", childB.get("dmg").orElseThrow());
        assertEquals("5", childB.get("extra").orElseThrow());
        assertTrue(castB.get("extra").isEmpty());
    }

    @Test
    void anchorOriginStaysFixedWhenCasterMovesAndAppliesMissingPolicies() {
        assertEquals(OriginSpec.OriginType.PIN, OriginSpec.parseType("pin:pillar_1"));
        assertEquals("pillar_1", OriginSpec.extractPinId("anchor:pillar_1"));
        assertEquals(OriginSpec.AnchorMissingPolicy.FALLBACK_LAST_KNOWN, OriginSpec.AnchorMissingPolicy.parse("last_known"));
        assertEquals(OriginSpec.AnchorMissingPolicy.FALLBACK_CASTER, OriginSpec.AnchorMissingPolicy.parse("caster"));
        assertEquals(OriginSpec.AnchorMissingPolicy.CANCEL, OriginSpec.AnchorMissingPolicy.parse("unknown"));

        Location pillar = new Location(null, 10.0, 64.0, 10.0);
        Location movedCaster = new Location(null, 50.0, 64.0, 50.0);
        OriginSpec spec = OriginSpec.fromPin("pillar_1", OriginSpec.AnchorMissingPolicy.CANCEL);

        // Pillar exists: origin stays at (10,64,10) even though caster moved to (50,64,50)
        Optional<Location> fixed = OriginResolver.resolveWithAnchor(
                spec, "pillar_1", OriginSpec.AnchorMissingPolicy.CANCEL,
                null, movedCaster, id -> Optional.of(pillar)
        );
        assertTrue(fixed.isPresent());
        assertEquals(10.0, fixed.get().getX(), 1e-6);
        assertEquals(64.0, fixed.get().getY(), 1e-6);
        assertEquals(10.0, fixed.get().getZ(), 1e-6);

        // Pillar disappeared: test all 3 policies
        assertTrue(OriginResolver.resolveWithAnchor(
                spec, "pillar_1", OriginSpec.AnchorMissingPolicy.CANCEL,
                pillar, movedCaster, id -> Optional.empty()
        ).isEmpty());

        Optional<Location> lastKnown = OriginResolver.resolveWithAnchor(
                spec, "pillar_1", OriginSpec.AnchorMissingPolicy.FALLBACK_LAST_KNOWN,
                pillar, movedCaster, id -> Optional.empty()
        );
        assertEquals(10.0, lastKnown.orElseThrow().getX(), 1e-6);

        Optional<Location> casterFb = OriginResolver.resolveWithAnchor(
                spec, "pillar_1", OriginSpec.AnchorMissingPolicy.FALLBACK_CASTER,
                null, movedCaster, id -> Optional.empty()
        );
        assertEquals(50.0, casterFb.orElseThrow().getX(), 1e-6);
    }

    @Test
    void decoupledShieldBlocksUpToThresholdAndAuditLogsBothHits() {
        DamageEngine engine = new DamageEngine(PluginConfig.defaults(), () -> 1_000L);
        UUID attackerId = UUID.randomUUID();
        UUID victimId = UUID.randomUUID();
        double[] hp = {40.0};
        LivingEntity victim = fakeVictim(victimId, hp);

        // 2-charge shield blocking ONLY hits <= 6.0; passing hits still consume a charge
        engine.applyTimedAura(victimId, new DamageEngine.TimedDamageAura(
                "rune_shield", DamageModifierProfile.neutral(), 0L, 2, true, "ShieldReact", 6.0, true
        ));

        // Hit 1: damage 5 <= 6 => cancelled, 1 charge left, actualHealthLost = 0
        DamageCalculationRequest req1 = new DamageCalculationRequest(
                5.0, DamageElement.PHYSICAL, 1.0, 0.0, 1.5,
                true, false, false, attackerId, victimId, "test",
                Map.of(), Map.of(), java.util.Set.of(), "cast-hit-1"
        );
        var res1 = engine.applyDamage(null, victim, req1, null);
        assertTrue(res1.immune());
        assertEquals(40.0, hp[0], 1e-9);
        assertEquals(1, engine.getActiveAuras(victimId).get(0).remainingCharges());
        DamageAuditEntry audit1 = engine.getAuditByCastId("cast-hit-1").orElseThrow();
        assertTrue(audit1.cancelled());
        assertEquals(5.0, audit1.computedDamage(), 1e-9);
        assertEquals(0.0, audit1.actualHealthLost(), 1e-9);
        assertEquals(1, audit1.shieldChargesConsumed());

        // Hit 2: damage 9 > 6 => passes through, consumes 2nd charge, shield expires!
        DamageCalculationRequest req2 = new DamageCalculationRequest(
                9.0, DamageElement.PHYSICAL, 1.0, 0.0, 1.5,
                true, false, false, attackerId, victimId, "test",
                Map.of(), Map.of(), java.util.Set.of(), "cast-hit-2"
        );
        var res2 = engine.applyDamage(null, victim, req2, null);
        assertFalse(res2.immune());
        assertEquals(31.0, hp[0], 1e-9);
        assertTrue(engine.getActiveAuras(victimId).isEmpty());
        DamageAuditEntry audit2 = engine.getAuditByCastId("cast-hit-2").orElseThrow();
        assertFalse(audit2.cancelled());
        assertEquals(9.0, audit2.computedDamage(), 1e-9);
        assertEquals(9.0, audit2.actualHealthLost(), 1e-9);
        assertEquals(1, audit2.shieldChargesConsumed());
        assertEquals(2, engine.getRecentAudits(victimId).size());

        engine.clearEntity(victimId);
        assertTrue(engine.getRecentAudits(victimId).isEmpty());
    }

    @Test
    void encounterManagerIsolatesAdjacentGroupsAndCleansThreeRoundsCompletely() {
        EncounterManager manager = new EncounterManager();
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();

        var encA = manager.createEncounter("enc-A", "dungeon");
        var encB = manager.createEncounter("enc-B", "dungeon");
        encA.addParticipant(playerA);
        encB.addParticipant(playerB);

        // Strict isolation between adjacent groups
        assertTrue(manager.canSeeEffect("enc-A", playerA));
        assertFalse(manager.canSeeEffect("enc-A", playerB));
        assertFalse(manager.canSeeEffect("enc-A", outsider));
        assertTrue(manager.isEligibleForReward("enc-A", playerA));
        assertFalse(manager.isEligibleForReward("enc-A", playerB));

        // Entity leave triggers only entity-bound cleanup hooks
        AtomicInteger entityCleaned = new AtomicInteger();
        encA.registerEntityCleanup(playerA, entityCleaned::incrementAndGet);
        assertEquals(1, manager.onEntityLeave(playerA, EncounterManager.LeaveReason.QUIT));
        assertEquals(1, entityCleaned.get());
        assertFalse(manager.canSeeEffect("enc-A", playerA));

        // 3 consecutive rounds clean up every single registered task/projectile/aura
        AtomicInteger liveResources = new AtomicInteger();
        for (int round = 1; round <= 3; round++) {
            var ctx = manager.createEncounter("boss-arena", "dungeon");
            ctx.addParticipant(playerA);
            liveResources.addAndGet(3); // task + projectile + aura
            ctx.registerCleanup(() -> liveResources.addAndGet(-1));
            ctx.registerCleanup(() -> liveResources.addAndGet(-1));
            ctx.registerCleanup(() -> liveResources.addAndGet(-1));
            assertEquals(3, manager.endEncounter("boss-arena"));
            assertEquals(0, liveResources.get());
            // Second end is idempotent
            assertEquals(0, manager.endEncounter("boss-arena"));
        }
        assertEquals(0, manager.endEncounter("nonexistent"));
        manager.endAll();
        assertEquals(0, manager.activeEncounterCount());
    }

    private static LivingEntity fakeVictim(UUID id, double[] hp) {
        return (LivingEntity) Proxy.newProxyInstance(
                LivingEntity.class.getClassLoader(),
                new Class<?>[]{LivingEntity.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "isValid" -> true;
                    case "isDead" -> hp[0] <= 0.0;
                    case "getHealth" -> hp[0];
                    case "setHealth" -> {
                        hp[0] = (Double) args[0];
                        yield null;
                    }
                    case "damage" -> {
                        hp[0] = Math.max(0.0, hp[0] - (Double) args[0]);
                        yield null;
                    }
                    default -> defaultValue(method.getReturnType());
                }
        );
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0.0;
        if (type == float.class) return 0.0f;
        return 0;
    }
}
