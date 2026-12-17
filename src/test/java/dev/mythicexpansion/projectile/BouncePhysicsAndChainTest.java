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
