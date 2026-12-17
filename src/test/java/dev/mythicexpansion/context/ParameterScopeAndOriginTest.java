package dev.mythicexpansion.context;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ParameterScopeAndOriginTest {

    @Test
    void childInheritsAndOverridesWithoutLeakingToParent() {
        ParameterScope parent = ParameterScope.root(Map.of("damage", "50", "element", "FIRE"));
        ParameterScope child = parent.createChild(Map.of("damage", "120", "chain", "4"), true);

        assertEquals("50", parent.getOrDefault("damage", ""));
        assertFalse(parent.has("chain"));

        assertEquals("120", child.getOrDefault("damage", ""));
        assertEquals("FIRE", child.getOrDefault("element", ""));
        assertEquals("4", child.getOrDefault("chain", ""));

        ParameterScope isolated = parent.createChild(Map.of("only", "yes"), false);
        assertFalse(isolated.has("element"));
        assertEquals("yes", isolated.getOrDefault("only", ""));
    }

    @Test
    void parsesNestedInlineParameters() {
        Map<String, String> parsed = MxSkillMechanic.parseInlineParams("dmg=max(10,<caster.level>*5),element=ICE,range=12");
        assertEquals("max(10,<caster.level>*5)", parsed.get("dmg"));
        assertEquals("ICE", parsed.get("element"));
        assertEquals("12", parsed.get("range"));
    }

    @Test
    void appliesCartesianAndDirectionalOriginOffsets() {
        // Yaw 0 faces +Z in Minecraft, pitch 0 is horizontal
        Location base = new Location(null, 10, 64, 20, 0f, 0f);
        OriginSpec spec = new OriginSpec(OriginSpec.OriginType.CASTER, null, 1, 2, 3, 5, 0, 1, null, null);
        Location moved = OriginResolver.applyOffsets(base.clone(), spec);

        assertEquals(11.0, moved.getX(), 1e-6);
        assertEquals(67.0, moved.getY(), 1e-6);
        assertEquals(28.0, moved.getZ(), 1e-6);
    }
}
