package dev.mythicexpansion.projectile;

import dev.mythicexpansion.modules.projectile.BouncePhysics;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BouncePhysicsAndChainTest {

    @Test
    void reflectsVelocityWithRestitutionAndRetention() {
        Vector incoming = new Vector(1.0, -2.0, 0.0);
        Vector floorNormal = BouncePhysics.normalOf(BlockFace.UP);
        Vector reflected = BouncePhysics.reflect(incoming, floorNormal, 0.8, 0.5);

        assertEquals(0.4, reflected.getX(), 1e-9);
        assertEquals(0.8, reflected.getY(), 1e-9);
        assertEquals(0.0, reflected.getZ(), 1e-9);
    }

    @Test
    void steersHomingVelocityPreservingSpeed() {
        Vector velocity = new Vector(2.0, 0.0, 0.0);
        Vector steered = BouncePhysics.steerHoming(velocity, new Vector(0, 0, 0), new Vector(0, 0, 10), 0.5);

        assertEquals(2.0, steered.length(), 1e-6);
        assertTrue(steered.getZ() > 0.5);
    }

    @Test
    void computesChainFalloffAndSelectsNearestUnvisitedTarget() {
        assertEquals(100.0, ChainMissileEngine.computeHopDamage(100.0, 0.8, 0), 1e-9);
        assertEquals(80.0, ChainMissileEngine.computeHopDamage(100.0, 0.8, 1), 1e-9);
        assertEquals(64.0, ChainMissileEngine.computeHopDamage(100.0, 0.8, 2), 1e-9);

        UUID idVisited = UUID.randomUUID();
        UUID idNear = UUID.randomUUID();
        UUID idFar = UUID.randomUUID();

        Entity visited = fakeEntity(idVisited, new Location(null, 1, 0, 0));
        Entity near = fakeEntity(idNear, new Location(null, 4, 0, 0));
        Entity far = fakeEntity(idFar, new Location(null, 8, 0, 0));

        Location origin = new Location(null, 0, 0, 0);
        Entity chosen = ChainMissileEngine.selectNextTarget(
                List.of(visited, far, near), origin, 10.0, Set.of(idVisited), null, e -> true
        );
        assertNotNull(chosen);
        assertEquals(idNear, chosen.getUniqueId());
    }

    @Test
    void parsesBooleanAndNumericBouncesValue() {
        var resolver = new dev.mythicexpansion.modules.variable.VariableResolver(
                dev.mythicexpansion.modules.math.ExpressionEngine.defaultEngine(),
                new dev.mythicexpansion.modules.variable.VariableStore(),
                new dev.mythicexpansion.core.integration.PlaceholderApiBridge(false)
        );
        var ctx = dev.mythicexpansion.modules.variable.VariableContext.builder().casterVar("level", 3).build();

        assertEquals(5, dev.mythicexpansion.modules.projectile.MxProjectileMechanic.parseBouncesValue("true", resolver, ctx));
        assertEquals(0, dev.mythicexpansion.modules.projectile.MxProjectileMechanic.parseBouncesValue("false", resolver, ctx));
        assertEquals(7, dev.mythicexpansion.modules.projectile.MxProjectileMechanic.parseBouncesValue("7", resolver, ctx));
        assertEquals(6, dev.mythicexpansion.modules.projectile.MxProjectileMechanic.parseBouncesValue("<caster.level>*2", resolver, ctx));
    }

    @Test
    void abortsChainOnCasterDeathAndEnforcesConcurrentProjectileCap() {
        Entity aliveCaster = fakeEntity(UUID.randomUUID(), new Location(null, 0, 64, 0));
        Entity deadCaster = (Entity) Proxy.newProxyInstance(
                Entity.class.getClassLoader(),
                new Class<?>[]{Entity.class},
                (p, m, a) -> switch (m.getName()) {
                    case "isValid" -> false;
                    case "isDead" -> true;
                    default -> null;
                }
        );

        assertFalse(ChainMissileEngine.shouldAbortForCaster(aliveCaster, true));
        assertFalse(ChainMissileEngine.shouldAbortForCaster(deadCaster, false));
        assertTrue(ChainMissileEngine.shouldAbortForCaster(deadCaster, true));
        assertTrue(ChainMissileEngine.shouldAbortForCaster(null, true));

        // Load test: launching beyond maxActiveProjectiles caps cleanly and shutdown clears all
        org.bukkit.World world = (org.bukkit.World) Proxy.newProxyInstance(
                org.bukkit.World.class.getClassLoader(),
                new Class<?>[]{org.bukkit.World.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getName" -> "world";
                    case "equals" -> p == a[0];
                    case "hashCode" -> System.identityHashCode(p);
                    default -> null;
                }
        );
        var cfg = dev.mythicexpansion.core.config.PluginConfig.defaults();
        var projEngine = new dev.mythicexpansion.modules.projectile.ProjectileEngine(null, cfg, null, null, null);
        io.lumine.mythic.api.skills.SkillMetadata meta = (io.lumine.mythic.api.skills.SkillMetadata) Proxy.newProxyInstance(
                io.lumine.mythic.api.skills.SkillMetadata.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.skills.SkillMetadata.class},
                (p, m, a) -> "deepClone".equals(m.getName()) ? p : null
        );

        var pCfg = new dev.mythicexpansion.modules.projectile.ProjectileConfig(
                1.0, 0.0, 2, 0.8, 0.9, false, 40, 32.0, 0, false, 0.0, 0.0, false, 0.5,
                0.0, dev.mythicexpansion.modules.damage.DamageElement.PHYSICAL, null,
                dev.mythicexpansion.modules.targeter.ConditionExpressionParser.parse("true"),
                "", "", "", "", "", true
        );
        int launched = 0;
        for (int i = 0; i < cfg.getMaxActiveProjectiles() + 50; i++) {
            if (projEngine.launch(meta, new Location(world, 0, 64, 0), new Vector(1, 0, 0), null, pCfg)) {
                launched++;
            }
        }
        assertEquals(cfg.getMaxActiveProjectiles(), launched);
        assertEquals(cfg.getMaxActiveProjectiles(), projEngine.activeCount());
        projEngine.shutdown();
        assertEquals(0, projEngine.activeCount());
    }

    @Test
    void appliesAccuracyNoiseAndEnforcesProjectileEntityTypeFilters() {
        Vector dir = new Vector(0.0, 0.0, 2.0);
        // accuracy=1.0 with default noise produces unchanged vector
        Vector exact = BouncePhysics.applyAccuracyNoise(dir, 1.0, -1.0, -1.0, 1.0, 1.0);
        assertEquals(2.0, exact.length(), 1e-6);
        assertEquals(0.0, exact.getX(), 1e-6);
        assertEquals(2.0, exact.getZ(), 1e-6);

        // Explicit 45-degree horizontal noise rotates vector while preserving speed
        Vector spread = BouncePhysics.applyAccuracyNoise(dir, 1.0, 45.0, 0.0, 1.0, 0.0);
        assertEquals(2.0, spread.length(), 1e-6);
        assertTrue(Math.abs(spread.getX()) > 1.0);

        UUID casterId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UUID otherMobId = UUID.randomUUID();
        Entity caster = fakeEntity(casterId, new Location(null, 0, 0, 0));
        Entity playerTarget = (Entity) Proxy.newProxyInstance(
                org.bukkit.entity.Player.class.getClassLoader(),
                new Class<?>[]{org.bukkit.entity.Player.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> targetId;
                    case "isValid" -> true;
                    case "isDead" -> false;
                    default -> null;
                }
        );
        Entity armorStand = (Entity) Proxy.newProxyInstance(
                org.bukkit.entity.ArmorStand.class.getClassLoader(),
                new Class<?>[]{org.bukkit.entity.ArmorStand.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> UUID.randomUUID();
                    case "isValid" -> true;
                    case "isDead" -> false;
                    default -> null;
                }
        );
        Entity otherMob = fakeEntity(otherMobId, new Location(null, 2, 0, 0));

        var playersOnly = new dev.mythicexpansion.modules.projectile.ProjectileConfig(
                1.0, 0.0, 0, 0.9, 1.0, false, 100, 32.0, 0, false, 0.2, 12.0, false, 0.75, 5.0,
                dev.mythicexpansion.modules.damage.DamageElement.PHYSICAL, null,
                dev.mythicexpansion.modules.targeter.ConditionExpressionParser.parse("true"),
                "", "", "", "", "", true,
                true, false, false, false, false, false, 20
        );
        assertFalse(dev.mythicexpansion.modules.projectile.ProjectileEngine.canHitEntity(caster, casterId, targetId, playersOnly));
        assertTrue(dev.mythicexpansion.modules.projectile.ProjectileEngine.canHitEntity(playerTarget, casterId, targetId, playersOnly));
        assertFalse(dev.mythicexpansion.modules.projectile.ProjectileEngine.canHitEntity(otherMob, casterId, targetId, playersOnly));
        assertFalse(dev.mythicexpansion.modules.projectile.ProjectileEngine.canHitEntity(armorStand, casterId, targetId, playersOnly));
    }

    private static Entity fakeEntity(UUID id, Location loc) {
        return (Entity) Proxy.newProxyInstance(
                Entity.class.getClassLoader(),
                new Class<?>[]{Entity.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getLocation" -> loc;
                    case "isValid" -> true;
                    case "isDead" -> false;
                    default -> null;
                }
        );
    }
}
