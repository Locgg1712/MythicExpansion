package dev.mythicexpansion.ai;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.ai.FleeConditionalGoal;
import dev.mythicexpansion.modules.ai.NearestConditionalTargetGoal;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AiConditionAndBossPhaseTest {

    @Test
    void computesFleeDestinationOppositeThreat() {
        Location mobLoc = new Location(null, 10, 64, 10);
        Location threatLoc = new Location(null, 10, 64, 14); // Threat is +Z
        Location fleeDest = FleeConditionalGoal.computeFleeDestination(mobLoc, threatLoc, 8.0);

        assertEquals(10.0, fleeDest.getX(), 1e-6);
        assertEquals(64.0, fleeDest.getY(), 1e-6);
        assertEquals(2.0, fleeDest.getZ(), 1e-6); // Flees toward -Z
    }

    @Test
    void selectsConditionalTargetRespectingBlacklistFactionAndPriority() {
        UUID selfId = UUID.randomUUID();
        UUID allyId = UUID.randomUUID();
        UUID blacklistedId = UUID.randomUUID();
        UUID lowHpMobId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();

        LivingEntity ally = fakeLiving(allyId, EntityType.ZOMBIE, new Location(null, 2, 0, 0), 20.0, false);
        LivingEntity blacklisted = fakeLiving(blacklistedId, EntityType.VILLAGER, new Location(null, 1, 0, 0), 5.0, false);
        LivingEntity lowHp = fakeLiving(lowHpMobId, EntityType.SKELETON, new Location(null, 6, 0, 0), 4.0, false);
        LivingEntity player = fakeLiving(playerId, EntityType.PLAYER, new Location(null, 8, 0, 0), 20.0, true);

        Location origin = new Location(null, 0, 0, 0);

        LivingEntity lowest = NearestConditionalTargetGoal.selectTarget(
                List.of(ally, blacklisted, lowHp, player),
                selfId,
                origin,
                16.0,
                NearestConditionalTargetGoal.PriorityMode.LOWEST_HEALTH,
                Set.of(EntityType.VILLAGER),
                "Undead",
                e -> allyId.equals(e.getUniqueId()) ? "Undead" : "Humans",
                e -> true
        );
        assertNotNull(lowest);
        assertEquals(lowHpMobId, lowest.getUniqueId());

        LivingEntity playerFirst = NearestConditionalTargetGoal.selectTarget(
                List.of(ally, blacklisted, lowHp, player),
                selfId,
                origin,
                16.0,
                NearestConditionalTargetGoal.PriorityMode.PLAYERS_FIRST,
                Set.of(EntityType.VILLAGER),
                "Undead",
                e -> allyId.equals(e.getUniqueId()) ? "Undead" : "Humans",
                e -> true
        );
        assertNotNull(playerFirst);
        assertEquals(playerId, playerFirst.getUniqueId());
    }

    @Test
    void transitionsBossPhasesByHealthAndForce() {
        AiAndBossEngine engine = new AiAndBossEngine(null, PluginConfig.defaults(), null, null);
        UUID bossId = UUID.randomUUID();

        var defs = AiAndBossEngine.parsePhasesSpec("phase1:100,phase2:60:BossPhase2Skill,phase3:25:BossEnrageSkill");
        assertEquals(3, defs.size());
        engine.configureBossPhases(bossId, defs);
        assertEquals("phase1", engine.getCurrentPhase(bossId));

        assertTrue(engine.evaluateBossPhase(bossId, 80.0).isEmpty());

        var t2 = engine.evaluateBossPhase(bossId, 55.0);
        assertTrue(t2.isPresent());
        assertEquals("phase1", t2.get().previousPhase());
        assertEquals("phase2", t2.get().newPhase());
        assertEquals("BossPhase2Skill", t2.get().transitionSkill());

        var t3 = engine.evaluateBossPhase(bossId, 20.0);
        assertTrue(t3.isPresent());
        assertEquals("phase3", t3.get().newPhase());
        assertEquals("BossEnrageSkill", t3.get().transitionSkill());
    }

    @Test
    void transitionsBossPhasesByTimeAndTracksThreatTable() {
        long[] clock = {1_000L};
        AiAndBossEngine engine = new AiAndBossEngine(null, PluginConfig.defaults(), null, null, () -> clock[0]);
        UUID bossId = UUID.randomUUID();
        UUID tankId = UUID.randomUUID();
        UUID dpsId = UUID.randomUUID();

        var defs = AiAndBossEngine.parsePhasesSpec("phase1:100,phase2:t=30:TimedSkill,phase3:25@60:EnrageSkill");
        assertEquals(3, defs.size());
        engine.configureBossPhases(bossId, defs);
        assertEquals("phase1", engine.getCurrentPhase(bossId));

        // Still 100% HP at t=20s -> remains in phase1
        clock[0] = 21_000L;
        assertTrue(engine.evaluateBossPhase(bossId, 100.0).isEmpty());

        // Still 100% HP at t=31s -> transitions to phase2 by time
        clock[0] = 32_000L;
        var t2 = engine.evaluateBossPhase(bossId, 100.0);
        assertTrue(t2.isPresent());
        assertEquals("phase2", t2.get().newPhase());
        assertEquals("TimedSkill", t2.get().transitionSkill());

        // Threat table operations
        engine.addThreat(bossId, tankId, 50.0);
        engine.addThreat(bossId, dpsId, 80.0);
        assertEquals(dpsId, engine.getTopThreat(bossId).orElseThrow());

        // Tank taunts with +25 bonus -> 80 + 25 = 105
        double taunted = engine.taunt(bossId, tankId, 25.0);
        assertEquals(105.0, taunted, 1e-9);
        assertEquals(tankId, engine.getTopThreat(bossId).orElseThrow());

        engine.clearEntity(tankId);
        assertEquals(dpsId, engine.getTopThreat(bossId).orElseThrow());

        engine.clearThreat(bossId);
        assertTrue(engine.getTopThreat(bossId).isEmpty());

        // Despawn cleanup clears both boss phase state and threat entries cleanly
        engine.clearEntity(bossId);
        assertEquals("none", engine.getCurrentPhase(bossId));
        assertTrue(engine.evaluateBossPhase(bossId, 10.0).isEmpty());
    }

    @Test
    void ignoresDeadOrDespawnedTargetsDuringSelection() {
        UUID deadId = UUID.randomUUID();
        UUID aliveId = UUID.randomUUID();
        LivingEntity dead = (LivingEntity) Proxy.newProxyInstance(
                LivingEntity.class.getClassLoader(),
                new Class<?>[]{LivingEntity.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> deadId;
                    case "getType" -> EntityType.PLAYER;
                    case "getLocation" -> new Location(null, 1, 0, 0);
                    case "getHealth" -> 0.0;
                    case "isValid" -> false;
                    case "isDead" -> true;
                    default -> null;
                }
        );
        LivingEntity alive = fakeLiving(aliveId, EntityType.ZOMBIE, new Location(null, 5, 0, 0), 20.0, false);

        LivingEntity selected = NearestConditionalTargetGoal.selectTarget(
                List.of(dead, alive), UUID.randomUUID(), new Location(null, 0, 0, 0),
                16.0, NearestConditionalTargetGoal.PriorityMode.NEAREST, Set.of(), null, null, e -> true
        );
        assertNotNull(selected);
        assertEquals(aliveId, selected.getUniqueId());

        // Unsupported Pathfinder mobs vs standard mobs
        assertTrue(AiAndBossEngine.isAiPathfinderSupported(EntityType.ZOMBIE));
        assertTrue(AiAndBossEngine.isAiPathfinderSupported(EntityType.SKELETON));
        assertFalse(AiAndBossEngine.isAiPathfinderSupported(EntityType.SLIME));
        assertFalse(AiAndBossEngine.isAiPathfinderSupported(EntityType.SQUID));
        assertFalse(AiAndBossEngine.isAiPathfinderSupported(EntityType.PHANTOM));
        assertFalse(AiAndBossEngine.isAiPathfinderSupported(EntityType.ENDER_DRAGON));
    }

    private static LivingEntity fakeLiving(UUID id, EntityType type, Location loc, double health, boolean isPlayer) {
        Class<?> iface = isPlayer ? Player.class : LivingEntity.class;
        return (LivingEntity) Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getType" -> type;
                    case "getLocation" -> loc;
                    case "getHealth" -> health;
                    case "isValid" -> true;
                    case "isDead" -> false;
                    default -> null;
                }
        );
    }
}
