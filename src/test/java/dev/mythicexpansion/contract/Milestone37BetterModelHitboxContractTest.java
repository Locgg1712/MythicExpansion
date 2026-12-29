package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.ModelHitboxSyncEngine;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone37BetterModelHitboxContractTest {

    private static LivingEntity mockLiving(World world, UUID id, double x, double y, double z, boolean alive) {
        LivingEntity entity = mock(LivingEntity.class);
        when(entity.getUniqueId()).thenReturn(id);
        when(entity.getWorld()).thenReturn(world);
        when(entity.getLocation()).thenReturn(new Location(world, x, y, z));
        when(entity.isValid()).thenReturn(alive);
        when(entity.isDead()).thenReturn(!alive);
        return entity;
    }

    private static final class TestVfxHandle implements BetterModelBridge.VfxHandle {
        private final List<Runnable> closeListeners = new ArrayList<>();
        private boolean closed;

        @Override
        public boolean isUsingBetterModel() {
            return true;
        }

        @Override
        public void onClose(Runnable listener) {
            if (listener == null) return;
            if (closed) {
                listener.run();
            } else {
                closeListeners.add(listener);
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            for (Runnable r : List.copyOf(closeListeners)) {
                r.run();
            }
        }
    }

    @Test
    void eachKeyframeDamagesTargetAtMostOnceAcrossMultiTickWindow() {
        World world = mock(World.class);
        UUID ownerId = UUID.randomUUID();
        UUID enemyId = UUID.randomUUID();
        LivingEntity owner = mockLiving(world, ownerId, 0, 64, 0, true);
        LivingEntity enemy = mockLiving(world, enemyId, 1, 64, 0, true);

        AtomicInteger enemyHits = new AtomicInteger();
        AtomicInteger ownerHits = new AtomicInteger();
        List<String> hitOrder = new ArrayList<>();

        ModelHitboxSyncEngine engine = new ModelHitboxSyncEngine();
        List<ModelHitboxSyncEngine.BoneHitboxKeyframe> keyframes = List.of(
                new ModelHitboxSyncEngine.BoneHitboxKeyframe("hit_1", "blade", 2, 5, 3.0, 10.0, t -> {
                    if (t.getUniqueId().equals(enemyId)) enemyHits.incrementAndGet();
                    if (t.getUniqueId().equals(ownerId)) ownerHits.incrementAndGet();
                    hitOrder.add("hit_1");
                }),
                new ModelHitboxSyncEngine.BoneHitboxKeyframe("hit_2", "blade", 6, 8, 3.0, 12.0, t -> {
                    if (t.getUniqueId().equals(enemyId)) enemyHits.incrementAndGet();
                    if (t.getUniqueId().equals(ownerId)) ownerHits.incrementAndGet();
                    hitOrder.add("hit_2");
                })
        );

        String sid = engine.startSession(
                ownerId,
                "shadow_knight",
                "slash_combo",
                keyframes,
                bone -> Optional.of(new Location(world, 0, 64, 0)),
                (center, radius) -> List.of(owner, enemy),
                () -> true,
                null
        );
        assertFalse(sid.isBlank());
        assertEquals(1, engine.activeSessionCount());

        // Tick 0, 1: no active keyframe yet
        assertEquals(0, engine.tickSession(sid)); // runs tick 0 -> next tick is 1
        assertEquals(0, engine.activeHitboxCount());
        assertEquals(0, engine.tickSession(sid)); // runs tick 1 -> next tick is 2 (hit_1 ready)
        assertEquals(1, engine.activeHitboxCount());

        // Tick 2..5: hit_1 active; enemy hit EXACTLY ONCE (on tick 2)
        assertEquals(1, engine.tickSession(sid)); // tick 2
        assertEquals(1, engine.activeHitboxCount());
        assertEquals(0, engine.tickSession(sid)); // tick 3
        assertEquals(0, engine.tickSession(sid)); // tick 4
        assertEquals(0, engine.tickSession(sid)); // tick 5
        assertEquals(1, enemyHits.get());
        assertEquals(0, ownerHits.get());

        // Tick 6..8: hit_2 active; enemy hit once more (total 2)
        assertEquals(1, engine.tickSession(sid)); // tick 6
        assertEquals(0, engine.tickSession(sid)); // tick 7
        assertEquals(0, engine.tickSession(sid)); // tick 8
        assertEquals(2, enemyHits.get());
        assertEquals(0, ownerHits.get());
        assertEquals(List.of("hit_1", "hit_2"), hitOrder);
    }

    @Test
    void bonePositionUpdatesTrackMovingBoneAcrossKeyframes() {
        World world = mock(World.class);
        UUID ownerId = UUID.randomUUID();
        UUID nearId = UUID.randomUUID();
        UUID farId = UUID.randomUUID();
        LivingEntity near = mockLiving(world, nearId, 0, 64, 0, true);
        LivingEntity far = mockLiving(world, farId, 8, 64, 0, true);
        List<LivingEntity> allEntities = List.of(near, far);

        AtomicReference<Location> bonePos = new AtomicReference<>(new Location(world, 0, 64, 0));
        List<UUID> kf1Hits = new ArrayList<>();
        List<UUID> kf2Hits = new ArrayList<>();

        ModelHitboxSyncEngine engine = new ModelHitboxSyncEngine();
        List<ModelHitboxSyncEngine.BoneHitboxKeyframe> keyframes = List.of(
                new ModelHitboxSyncEngine.BoneHitboxKeyframe("kf1", "hand_r", 0, 1, 2.0, 5.0, t -> kf1Hits.add(t.getUniqueId())),
                new ModelHitboxSyncEngine.BoneHitboxKeyframe("kf2", "hand_r", 2, 3, 2.0, 5.0, t -> kf2Hits.add(t.getUniqueId()))
        );

        String sid = engine.startSession(
                ownerId,
                "boss_golem",
                "sweep",
                keyframes,
                bone -> Optional.ofNullable(bonePos.get()),
                (center, radius) -> allEntities.stream()
                        .filter(e -> e.getLocation().distanceSquared(center) <= radius * radius)
                        .toList(),
                () -> true,
                null
        );

        assertEquals(1, engine.tickSession(sid)); // tick 0 at x=0 -> hits near
        assertEquals(0, engine.tickSession(sid)); // tick 1 at x=0 -> already hit near
        bonePos.set(new Location(world, 8, 64, 0));
        assertEquals(1, engine.tickSession(sid)); // tick 2 at x=8 -> hits far
        assertEquals(0, engine.tickSession(sid)); // tick 3 at x=8 -> already hit far

        assertEquals(List.of(nearId), kf1Hits);
        assertEquals(List.of(farId), kf2Hits);
    }

    @Test
    void cancellingAnimationOrClosingVfxHandleRemovesHitboxImmediately() {
        World world = mock(World.class);
        UUID ownerId = UUID.randomUUID();
        LivingEntity enemy = mockLiving(world, UUID.randomUUID(), 0, 64, 0, true);
        AtomicInteger hits = new AtomicInteger();

        ModelHitboxSyncEngine engine = new ModelHitboxSyncEngine();
        List<ModelHitboxSyncEngine.BoneHitboxKeyframe> keyframes = List.of(
                new ModelHitboxSyncEngine.BoneHitboxKeyframe("spin", "sword", 0, 10, 4.0, 8.0, t -> hits.incrementAndGet())
        );

        // Case A: direct cancelSession
        String s1 = engine.startSession(ownerId, "knight", "spin", keyframes,
                b -> Optional.of(new Location(world, 0, 64, 0)),
                (c, r) -> List.of(enemy), () -> true, null);
        assertEquals(1, engine.activeSessionCount());
        assertTrue(engine.cancelSession(s1));
        assertFalse(engine.cancelSession(s1));
        assertEquals(0, engine.activeSessionCount());
        assertEquals(0, engine.activeHitboxCount());
        assertEquals(0, engine.tickSession(s1));
        assertEquals(0, hits.get());

        // Case B: closing bound VfxHandle
        TestVfxHandle handle = new TestVfxHandle();
        String s2 = engine.startSession(ownerId, "knight", "spin", keyframes,
                b -> Optional.of(new Location(world, 0, 64, 0)),
                (c, r) -> List.of(enemy), () -> true, handle);
        assertEquals(1, engine.activeSessionCount());
        handle.close();
        assertEquals(0, engine.activeSessionCount());
        assertEquals(0, engine.activeHitboxCount());
        assertEquals(0, engine.tickSession(s2));
        assertEquals(0, hits.get());
    }

    @Test
    void modelLossOrOwnerDeathPurgesHitboxesWithoutLateDamage() {
        World world = mock(World.class);
        UUID ownerId = UUID.randomUUID();
        LivingEntity enemy = mockLiving(world, UUID.randomUUID(), 0, 64, 0, true);
        AtomicInteger hits = new AtomicInteger();
        AtomicBoolean modelAlive = new AtomicBoolean(true);

        ModelHitboxSyncEngine engine = new ModelHitboxSyncEngine();
        List<ModelHitboxSyncEngine.BoneHitboxKeyframe> keyframes = List.of(
                new ModelHitboxSyncEngine.BoneHitboxKeyframe("slam", "hammer", 0, 10, 4.0, 15.0, t -> hits.incrementAndGet())
        );

        // Case A: modelAliveCheck flips false before tick
        String s1 = engine.startSession(ownerId, "dragon", "slam", keyframes,
                b -> Optional.of(new Location(world, 0, 64, 0)),
                (c, r) -> List.of(enemy), modelAlive::get, null);
        modelAlive.set(false);
        assertEquals(0, engine.tickAll());
        assertEquals(0, engine.activeSessionCount());
        assertEquals(0, hits.get());
        assertTrue(engine.getSession(s1).isEmpty());

        // Case B: onModelLost purges all matching model sessions
        engine.startSession(ownerId, "dragon", "slam", keyframes,
                b -> Optional.of(new Location(world, 0, 64, 0)),
                (c, r) -> List.of(enemy), () -> true, null);
        assertEquals(1, engine.onModelLost("dragon"));
        assertEquals(0, engine.activeSessionCount());
        assertEquals(0, engine.tickAll());
        assertEquals(0, hits.get());

        // Case C: cancelForOwner purges owner's sessions (quit/death/world change)
        engine.startSession(ownerId, "archer", "volley", keyframes,
                b -> Optional.of(new Location(world, 0, 64, 0)),
                (c, r) -> List.of(enemy), () -> true, null);
        assertEquals(1, engine.cancelForOwner(ownerId));
        assertEquals(0, engine.activeSessionCount());
        assertEquals(0, hits.get());
    }

    @Test
    void expiredTimelineCleansUpAutomatically() {
        World world = mock(World.class);
        ModelHitboxSyncEngine engine = new ModelHitboxSyncEngine();
        String sid = engine.startSession(
                UUID.randomUUID(),
                "blade",
                "quick_slash",
                List.of(new ModelHitboxSyncEngine.BoneHitboxKeyframe("k", "tip", 1, 2, 2.0, 4.0, t -> {})),
                b -> Optional.of(new Location(world, 0, 64, 0)),
                (c, r) -> List.of(),
                () -> true,
                null
        );
        assertEquals(0, engine.tickSession(sid)); // tick 0
        assertEquals(1, engine.activeSessionCount());
        assertEquals(0, engine.tickSession(sid)); // tick 1
        assertEquals(1, engine.activeSessionCount());
        assertEquals(0, engine.tickSession(sid)); // tick 2 (last active tick -> completes after tick)
        assertEquals(0, engine.activeSessionCount());
        assertEquals(0, engine.activeHitboxCount());
        assertTrue(engine.getSession(sid).isEmpty());
    }

    @Test
    void sameWorldAndDeadTargetGuardsPreventInvalidHits() {
        World w1 = mock(World.class);
        World w2 = mock(World.class);
        LivingEntity deadEnemy = mockLiving(w1, UUID.randomUUID(), 0, 64, 0, false);
        LivingEntity otherWorldEnemy = mockLiving(w2, UUID.randomUUID(), 0, 64, 0, true);
        LivingEntity validEnemy = mockLiving(w1, UUID.randomUUID(), 0, 64, 0, true);
        List<UUID> hitIds = new ArrayList<>();

        ModelHitboxSyncEngine engine = new ModelHitboxSyncEngine();
        String sid = engine.startSession(
                UUID.randomUUID(),
                "knight",
                "cleave",
                List.of(new ModelHitboxSyncEngine.BoneHitboxKeyframe("k", "blade", 0, 2, 3.0, 6.0, t -> hitIds.add(t.getUniqueId()))),
                b -> Optional.of(new Location(w1, 0, 64, 0)),
                (c, r) -> List.of(deadEnemy, otherWorldEnemy, validEnemy),
                () -> true,
                null
        );
        assertEquals(1, engine.tickSession(sid));
        assertEquals(List.of(validEnemy.getUniqueId()), hitIds);
    }
}
