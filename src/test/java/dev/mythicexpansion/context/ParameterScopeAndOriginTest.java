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
    void honorsDefaultParameterPrecedenceAndSafeTypedParsing() {
        ParameterScope parent = ParameterScope.root(Map.of("element", "FIRE", "power", "3.5"));
        ParameterScope child = parent.createChild(
                Map.of("dmg", "80", "badInt", "not_a_number", "flag", "yes"),
                Map.of("dmg", "10", "element", "ICE", "radius", "12"),
                true
        );

        // Precedence: explicit child > inherited parent > callee default
        assertEquals("80", child.getOrDefault("dmg", ""));
        assertEquals("FIRE", child.getOrDefault("element", ""));
        assertEquals("12", child.getOrDefault("radius", ""));

        // Typed getters & wrong-type safe fallback
        assertEquals(80, child.getInt("dmg", 0));
        assertEquals(3.5, child.getDouble("power", 1.0), 1e-9);
        assertEquals(42, child.getInt("badInt", 42));
        assertEquals(1.5, child.getDouble("badInt", 1.5), 1e-9);
        assertTrue(child.getBoolean("flag", false));
        assertFalse(child.getBoolean("badInt", false));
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

    @Test
    void honorsOverriddenCustomOriginAndFromOriginFlag() {
        org.bukkit.World world = (org.bukkit.World) java.lang.reflect.Proxy.newProxyInstance(
                org.bukkit.World.class.getClassLoader(),
                new Class<?>[]{org.bukkit.World.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getName" -> "world";
                    case "equals" -> p == a[0];
                    case "hashCode" -> System.identityHashCode(p);
                    default -> null;
                }
        );
        Location casterEye = new Location(world, 0, 70, 0);
        org.bukkit.entity.LivingEntity casterBukkit = fakeLivingEntity(java.util.UUID.randomUUID(), casterEye, 20.0, 20.0);

        io.lumine.mythic.api.adapters.AbstractEntity casterAbs = (io.lumine.mythic.api.adapters.AbstractEntity) java.lang.reflect.Proxy.newProxyInstance(
                io.lumine.mythic.api.adapters.AbstractEntity.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.adapters.AbstractEntity.class},
                (p, m, a) -> "getBukkitEntity".equals(m.getName()) ? casterBukkit : null
        );
        io.lumine.mythic.api.skills.SkillCaster caster = (io.lumine.mythic.api.skills.SkillCaster) java.lang.reflect.Proxy.newProxyInstance(
                io.lumine.mythic.api.skills.SkillCaster.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.skills.SkillCaster.class},
                (p, m, a) -> "getEntity".equals(m.getName()) ? casterAbs : null
        );

        io.lumine.mythic.api.adapters.AbstractWorld absWorld = (io.lumine.mythic.api.adapters.AbstractWorld) java.lang.reflect.Proxy.newProxyInstance(
                io.lumine.mythic.api.adapters.AbstractWorld.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.adapters.AbstractWorld.class},
                (p, m, a) -> "getName".equals(m.getName()) ? "world" : null
        );
        io.lumine.mythic.api.adapters.AbstractLocation customAbsOrigin = new io.lumine.mythic.api.adapters.AbstractLocation(absWorld, 50, 80, -20);

        boolean[] customFlag = {false};
        io.lumine.mythic.api.skills.SkillMetadata metaDefault = (io.lumine.mythic.api.skills.SkillMetadata) java.lang.reflect.Proxy.newProxyInstance(
                io.lumine.mythic.api.skills.SkillMetadata.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.skills.SkillMetadata.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getCaster" -> caster;
                    case "getOrigin" -> customAbsOrigin;
                    case "getMetadata" -> customFlag[0] ? java.util.Optional.of(Boolean.TRUE) : java.util.Optional.empty();
                    default -> null;
                }
        );

        // Without custom origin flag and forceFromOrigin=false -> uses caster eye location
        Location eyeResult = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.resolveExecutionStartLocation(metaDefault, false);
        assertEquals(0.0, eyeResult.getX(), 1e-6);
        assertEquals(70.0, eyeResult.getY(), 1e-6);

        // With forceFromOrigin=true -> uses origin
        Location forcedOrigin = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.resolveExecutionStartLocation(metaDefault, true);
        assertEquals(50.0, forcedOrigin.getX(), 1e-6);
        assertEquals(80.0, forcedOrigin.getY(), 1e-6);

        // With CUSTOM_ORIGIN_SET_KEY=true -> uses overridden origin even when forceFromOrigin=false
        customFlag[0] = true;
        Location customResult = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.resolveExecutionStartLocation(metaDefault, false);
        assertEquals(50.0, customResult.getX(), 1e-6);
        assertEquals(80.0, customResult.getY(), 1e-6);
        assertEquals(-20.0, customResult.getZ(), 1e-6);
    }

    @Test
    void buildsPopulatedVariableContextFromBukkitEntities() {
        java.util.UUID casterId = java.util.UUID.randomUUID();
        java.util.UUID targetId = java.util.UUID.randomUUID();

        org.bukkit.entity.LivingEntity caster = fakeLivingEntity(casterId, new Location(null, 0, 64, 0), 50.0, 200.0);
        org.bukkit.entity.LivingEntity target = fakeLivingEntity(targetId, new Location(null, 3, 64, 4), 20.0, 40.0);

        var ctx = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.fromEntities(caster, target, new Location(null, 0, 64, 0));
        assertEquals(casterId, ctx.getCasterId());
        assertEquals(targetId, ctx.getTargetId());
        assertEquals(50.0, ((Number) ctx.getCasterVars().get("hp")).doubleValue(), 1e-6);
        assertEquals(25.0, ((Number) ctx.getCasterVars().get("hppct")).doubleValue(), 1e-6);
        assertEquals(20.0, ((Number) ctx.getTargetVars().get("hp")).doubleValue(), 1e-6);
        assertEquals(5.0, ((Number) ctx.getTargetVars().get("distance")).doubleValue(), 1e-6);
    }

    private static org.bukkit.entity.LivingEntity fakeLivingEntity(java.util.UUID id, Location loc, double health, double maxHealth) {
        org.bukkit.attribute.AttributeInstance maxAttr = (org.bukkit.attribute.AttributeInstance) java.lang.reflect.Proxy.newProxyInstance(
                org.bukkit.attribute.AttributeInstance.class.getClassLoader(),
                new Class<?>[]{org.bukkit.attribute.AttributeInstance.class},
                (p, m, a) -> "getValue".equals(m.getName()) ? maxHealth : 0.0
        );
        return (org.bukkit.entity.LivingEntity) java.lang.reflect.Proxy.newProxyInstance(
                org.bukkit.entity.LivingEntity.class.getClassLoader(),
                new Class<?>[]{org.bukkit.entity.LivingEntity.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> id;
                    case "getLocation", "getEyeLocation" -> loc;
                    case "getHealth" -> health;
                    case "getMaxHealth" -> maxHealth;
                    case "getAbsorptionAmount" -> 0.0;
                    case "getAttribute" -> maxAttr;
                    case "isValid" -> true;
                    case "isDead" -> false;
                    default -> null;
                }
        );
    }
}
