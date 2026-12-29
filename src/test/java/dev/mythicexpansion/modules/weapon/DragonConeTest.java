package dev.mythicexpansion.modules.weapon;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("contract")
class DragonConeTest {
    @ParameterizedTest
    @CsvSource({"0,0,0,false","0,0,-4,false","0,0,16,true","0,0,16.1,false",
            "-4,0,9,true","4,0,9,true","4,0,3,false","6,0,9,false","0,-3,8,true"})
    void extentAndSymmetry(double x, double y, double z, boolean hit) {
        assertEquals(hit, MxDragonBreathMechanic.contains(new Vector(0,0,1),
                new Vector(x,y,z),16,Math.toRadians(27)));
    }
}
