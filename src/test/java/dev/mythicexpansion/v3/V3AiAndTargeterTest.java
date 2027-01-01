package dev.mythicexpansion.v3;

import dev.mythicexpansion.modules.ai.AdaptiveAiThrottle;
import dev.mythicexpansion.modules.ai.AsyncAiSnapshotExecutor;
import dev.mythicexpansion.modules.ai.MeleeAttackConditionalGoal;
import dev.mythicexpansion.modules.ai.MoveWithinConditionalGoal;
import dev.mythicexpansion.modules.ai.RangedAttackConditionalGoal;
import dev.mythicexpansion.modules.converter.PackConverterEngine;
import dev.mythicexpansion.modules.skill.MxCommonMechanics;
import dev.mythicexpansion.modules.targeter.MxFilterTargeter;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class V3AiAndTargeterTest {

    @Test
    void meleeReachAndAttackIntervalWork() {
        assertTrue(MeleeAttackConditionalGoal.isInMeleeReach(4.0, 2.5));
        assertTrue(MeleeAttackConditionalGoal.isInMeleeReach(6.25, 2.5));
        assertFalse(MeleeAttackConditionalGoal.isInMeleeReach(9.0, 2.5));

        assertFalse(MeleeAttackConditionalGoal.canAttackTick(5, 20));
        assertTrue(MeleeAttackConditionalGoal.canAttackTick(20, 20));
        assertTrue(MeleeAttackConditionalGoal.canAttackTick(25, 20));
    }

    @Test
    void rangedWindowAndLaunchVelocityWork() {
        assertFalse(RangedAttackConditionalGoal.isInRangedWindow(4.0, 4.0, 16.0));
        assertTrue(RangedAttackConditionalGoal.isInRangedWindow(100.0, 4.0, 16.0));
        assertFalse(RangedAttackConditionalGoal.isInRangedWindow(400.0, 4.0, 16.0));

        Vector vel = RangedAttackConditionalGoal.computeLaunchVelocity(
                new Vector(0, 0, 0), new Vector(10, 0, 0), 1.5, 0.2
        );
        assertTrue(vel.getX() > 0.0);
        assertTrue(vel.getY() > 0.0);
        assertEquals(RangedAttackConditionalGoal.RangedStyle.BOW, RangedAttackConditionalGoal.RangedStyle.parse("bow"));
        assertEquals(RangedAttackConditionalGoal.RangedStyle.CROSSBOW, RangedAttackConditionalGoal.RangedStyle.parse("crossbow"));
        assertEquals(RangedAttackConditionalGoal.RangedStyle.ARROW, RangedAttackConditionalGoal.RangedStyle.parse("unknown"));
    }

    @Test
    void moveWithinDistanceBandActionWorks() {
        assertEquals(MoveWithinConditionalGoal.BandAction.RETREAT,
                MoveWithinConditionalGoal.computeDistanceAction(4.0, 4.0, 10.0));
        assertEquals(MoveWithinConditionalGoal.BandAction.HOLD,
                MoveWithinConditionalGoal.computeDistanceAction(36.0, 4.0, 10.0));
        assertEquals(MoveWithinConditionalGoal.BandAction.APPROACH,
                MoveWithinConditionalGoal.computeDistanceAction(144.0, 4.0, 10.0));
    }

    @Test
    void adaptiveAiThrottleScalesWithDistance() {
        assertEquals(2, AdaptiveAiThrottle.computeAdaptiveInterval(100.0, 2, 16.0, 48.0, 10));
        int mid = AdaptiveAiThrottle.computeAdaptiveInterval(32.0 * 32.0, 2, 16.0, 48.0, 10);
        assertTrue(mid >= 2 && mid <= 10, "Expected midpoint interval in [2,10], got " + mid);
        assertEquals(8, AdaptiveAiThrottle.computeAdaptiveInterval(64.0 * 64.0, 2, 16.0, 48.0, 10));
        assertEquals(10, AdaptiveAiThrottle.computeAdaptiveInterval(-1.0, 2, 16.0, 48.0, 10));
    }

    @Test
    void asyncAiSnapshotExecutorSelectsNearestAndBest() throws Exception {
        AsyncAiSnapshotExecutor executor = new AsyncAiSnapshotExecutor(2);
        try {
            UUID nearId = UUID.randomUUID();
            UUID farId = UUID.randomUUID();
            var snaps = List.of(
                    new AsyncAiSnapshotExecutor.CandidateSnapshot(farId, 20, 0, 0, 5.0, 20.0, true),
                    new AsyncAiSnapshotExecutor.CandidateSnapshot(nearId, 3, 0, 0, 18.0, 20.0, true)
            );
            Optional<UUID> nearest = executor.selectNearestAsync(snaps, 0, 0, 0).get();
            assertEquals(Optional.of(nearId), nearest);

            Optional<UUID> lowestHp = executor.selectBestAsync(snaps, s -> s.health()).get();
            assertEquals(Optional.of(farId), lowestHp);
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void mxFilterAppliesPredicateFallbackAndLimit() {
        List<String> primary = List.of("alpha", "beta", "gamma", "delta");
        List<String> filtered = MxFilterTargeter.filterAndFallback(
                primary, s -> s.length() == 5, () -> List.of("fallback"), 1
        );
        assertEquals(List.of("alpha"), filtered);

        List<String> withFallback = MxFilterTargeter.filterAndFallback(
                primary, s -> s.startsWith("z"), () -> List.of("fb1", "fb2"), 1
        );
        assertEquals(List.of("fb1"), withFallback);
    }

    @Test
    void packConverterStripsPremiumDepAndRewritesV3Mechanics(@TempDir Path tempDir) throws Exception {
        String rawPackInfo = """
                Name: TestPack
                Version: 1.0.0
                Dependencies:
                  - MythicMobsPremium
                  - ModelEngine
                """;
        String convertedInfo = PackConverterEngine.convertPackInfoContent(rawPackInfo);
        assertFalse(convertedInfo.toLowerCase().contains("mythicmobspremium"));
        assertTrue(convertedInfo.contains("ModelEngine"));

        Path src = tempDir.resolve("srcpack");
        Path out = tempDir.resolve("outpack");
        Files.createDirectories(src);
        Files.writeString(src.resolve("packinfo.yml"), rawPackInfo, StandardCharsets.UTF_8);
        Files.writeString(src.resolve("skills.yml"), """
                TestSkill:
                  Skills:
                  - bullet{speed=2} @target
                  - camera{path=intro} @target
                  - pin{id=boss_spawn} @self
                """, StandardCharsets.UTF_8);

        var summary = new PackConverterEngine().convertDirectory(src, out);
        assertTrue(summary.filesWritten() >= 2);
        String outSkill = Files.readString(out.resolve("skills.yml"), StandardCharsets.UTF_8);
        assertTrue(outSkill.contains("mxBullet") || outSkill.contains("mxbullet"), outSkill);
        assertTrue(outSkill.contains("mxCamera") || outSkill.contains("mxcamera"), outSkill);
        assertTrue(outSkill.contains("mxPin") || outSkill.contains("mxpin"), outSkill);
    }

    @Test
    void commonMechanicsPureHelpersWork() {
        assertEquals(20.0, MxCommonMechanics.computeClampedHeal(15.0, 20.0, 10.0, false), 1e-6);
        assertEquals(25.0, MxCommonMechanics.computeClampedHeal(15.0, 20.0, 10.0, true), 1e-6);

        Vector added = MxCommonMechanics.computeVelocityVector(new Vector(1, 0, 0), 2, 0, 0, "ADD", 10.0);
        assertEquals(3.0, added.getX(), 1e-6);

        Vector capped = MxCommonMechanics.computeVelocityVector(new Vector(0, 0, 0), 10, 0, 0, "SET", 2.0);
        assertEquals(2.0, capped.length(), 1e-6);

        assertEquals("entity.blaze.shoot", MxCommonMechanics.parseSoundName("ENTITY_BLAZE_SHOOT"));
    }
}
