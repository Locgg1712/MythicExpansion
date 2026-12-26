package dev.mythicexpansion.contract;

import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static dev.mythicexpansion.modules.projectile.BouncePhysics.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class TrajectoryContractTest {
    @ParameterizedTest
    @CsvSource({"2,1,0,EAST", "-2,0,1,WEST", "0,3,1,UP", "1,-3,2,DOWN",
            "1,2,-3,NORTH", "1,0,2,SOUTH", "1,1,0,EAST", "-1,0,1,WEST",
            "0,-1,1,DOWN", "1,-1,2,SOUTH", "0,0,0,EAST"})
    void offsetWorldCoordinatesAndCornerTies(int x, int y, int z, BlockFace face) {
        Vector center = new Vector(10.5, 72.5, -90.5);
        Vector point = center.clone().add(new Vector(x, y, z));
        assertEquals(face.getDirection(), inferBlockNormal(point, center));
        assertEquals(face.getDirection(), normalOf(face));
    }

    @Test
    void missingGeometryDoesNotProduceNaNOrAliasMutableState() {
        var up = new Vector(0,1,0);
        assertEquals(up, normalOf(null));
        assertEquals(up, normalOf(BlockFace.SELF));
        assertEquals(new Vector(), reflect(null, up, 1, 1));
        assertEquals(up, reflect(up, null, 1, 1));
        var reflected = reflect(up, new Vector(), .5, 1);
        assertNotSame(up, reflected);
        assertEquals(up, reflected);
        assertEquals(new Vector(), steerHoming(new Vector(), new Vector(), up, .5));
        assertEquals(up, steerHoming(up, up, up, .5));
        assertEquals(new Vector(0,0,1), applyAccuracyNoise(null, .5, 10, 10, 1, 1));
        assertEquals(new Vector(), applyAccuracyNoise(new Vector(), .5, 10, 10, 1, 1));
    }

    @Test
    void homingTurnsAtConstantSpeedAndHandlesOppositeDirections() {
        var velocity = new Vector(2,0,0);
        var origin = new Vector();
        var target = new Vector(0,0,50);
        var slow = new Vector(.00001, 0, 0);
        assertEquals(slow, steerHoming(slow, origin, target, 0));
        assertEquals(velocity, steerHoming(velocity, origin, target, -1));
        assertEquals(new Vector(0,0,2), steerHoming(velocity, origin, target, 2));
        assertEquals(new Vector(Math.sqrt(2),0,Math.sqrt(2)), steerHoming(velocity, origin, target, .5));
        assertEquals(new Vector(-2,0,0), steerHoming(velocity, origin, new Vector(-8,0,0), .5));
    }

    @Test
    void accuracyNoiseUsesSignedAnglesAndIndependentAxisOverrides() {
        var v = new Vector(3,0,4);
        // 90 degrees around Y, then 30 degrees above the horizontal.
        var spread = applyAccuracyNoise(v, .8, 180, 60, .5, .5);
        assertEquals(0, spread.distance(new Vector(-2*Math.sqrt(3), 2.5, 1.5*Math.sqrt(3))), 1e-9);
        // Rotate an ascending shot by 45 degrees. Height and speed stay constant.
        var uphill = applyAccuracyNoise(new Vector(3, 12, 4), 1, 45, 0, 1, 0);
        assertEquals(0, uphill.distance(new Vector(-Math.sqrt(.5), 12, 7*Math.sqrt(.5))), 1e-9);
        var axis = new Vector(1,0,0);
        var yaw = applyAccuracyNoise(axis, .5, -1, 0, -2, 1);
        assertEquals(-22.5, Math.toDegrees(Math.atan2(yaw.getZ(), yaw.getX())), 1e-9);
        assertEquals(0, yaw.getY(), 1e-9);
        var pitch = applyAccuracyNoise(axis, .5, 0, -1, 1, 1);
        assertEquals(2.25, Math.toDegrees(Math.asin(pitch.getY())), 1e-9);
        assertEquals(0, pitch.getZ(), 1e-9);
        assertEquals(v, applyAccuracyNoise(v, 1, -1, -1, 1, -1));
        assertEquals(5, applyAccuracyNoise(new Vector(0,5,0), 0, 0, 45, 0, 1).length(), 1e-9);
    }
}
