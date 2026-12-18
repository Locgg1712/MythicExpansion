package dev.mythicexpansion.context;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.MxBoundTargeter;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.adapters.AbstractWorld;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.core.skills.SkillMetadataImpl;
import io.lumine.mythic.core.skills.SkillTriggers;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@code origin=@targeter} (P-016, Section 3.3) and {@code @mxBound} geometric volumes (Section 4.5).
 */
class TargeterOriginAndBoundTest {

    private static World fakeWorld(String name) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getName" -> name;
                    case "equals" -> p == a[0];
                    case "hashCode" -> System.identityHashCode(p);
                    case "toString" -> "FakeWorld(" + name + ")";
                    default -> null;
                }
        );
    }

    @Test
    void resolvesTargeterSingleMultipleAndEmptyOriginsWithWorldGuardAndOffsets() {
        World overworld = fakeWorld("world");
        World nether = fakeWorld("world_nether");

        Location current = new Location(overworld, 0, 64, 0, 0f, 0f);
        Location near = new Location(overworld, 5, 64, 0, 0f, 0f);
        Location far = new Location(overworld, 25, 64, 0, 90f, 0f);
        Location crossWorld = new Location(nether, 2, 64, 0, 0f, 0f);

        assertEquals(OriginSpec.OriginType.TARGETER, OriginSpec.parseType("@PIR{r=20}"));
        assertTrue(OriginSpec.isTargeterExpression("@target"));

        // 1. Single location with directional + Cartesian offset
        OriginSpec singleSpec = new OriginSpec(
                OriginSpec.OriginType.TARGETER, null, 0, 2, 0, 3, 0, 0, null, null,
                "@target", OriginSpec.SelectionMode.FIRST, OriginSpec.EmptyPolicy.FALLBACK_CURRENT, true
        );
        List<Location> single = OriginResolver.resolveAll(singleSpec, current, null, null, expr -> List.of(near));
        assertEquals(1, single.size());
        assertEquals(5.0, single.get(0).getX(), 1e-6);
        assertEquals(66.0, single.get(0).getY(), 1e-6);
        assertEquals(3.0, single.get(0).getZ(), 1e-6); // yaw=0 -> forward is +Z

        // 2. Multiple locations: NEAREST, FARTHEST, ALL with cross-world filtered out
        OriginSpec nearestSpec = OriginSpec.fromTargeter("@EIR{r=30}", OriginSpec.SelectionMode.NEAREST, OriginSpec.EmptyPolicy.CANCEL, true);
        Location nearestResolved = OriginResolver.resolve(nearestSpec, current, null, null, expr -> List.of(far, crossWorld, near));
        assertNotNull(nearestResolved);
        assertEquals(5.0, nearestResolved.getX(), 1e-6);

        OriginSpec farthestSpec = OriginSpec.fromTargeter("@EIR{r=30}", OriginSpec.SelectionMode.FARTHEST, OriginSpec.EmptyPolicy.CANCEL, true);
        Location farthestResolved = OriginResolver.resolve(farthestSpec, current, null, null, expr -> List.of(near, crossWorld, far));
        assertNotNull(farthestResolved);
        assertEquals(25.0, farthestResolved.getX(), 1e-6);

        OriginSpec allSpec = OriginSpec.fromTargeter("@EIR{r=30}", OriginSpec.SelectionMode.ALL, OriginSpec.EmptyPolicy.CANCEL, true);
        List<Location> allResolved = OriginResolver.resolveAll(allSpec, current, null, null, expr -> List.of(near, crossWorld, far));
        assertEquals(2, allResolved.size()); // crossWorld filtered out by requireSameWorld=true

        // 3. Empty targeter: CANCEL vs FALLBACK_CURRENT
        List<Location> cancelled = OriginResolver.resolveAll(allSpec, current, null, null, expr -> List.of());
        assertTrue(cancelled.isEmpty());

        OriginSpec fallbackSpec = OriginSpec.fromTargeter("@EIR{r=30}", OriginSpec.SelectionMode.FIRST, OriginSpec.EmptyPolicy.FALLBACK_CURRENT, false);
        Location fallback = OriginResolver.resolve(fallbackSpec, current, null, null, expr -> List.of());
        assertNotNull(fallback);
        assertEquals(0.0, fallback.getX(), 1e-6);
    }

    @Test
    void fansOutChildSkillMetadataAcrossMultipleTargeterOrigins() {
        VariableResolver resolver = new VariableResolver(
                ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false)
        );
        MetaSkillParameterService svc = new MetaSkillParameterService(resolver);

        AbstractWorld absWorld = (AbstractWorld) Proxy.newProxyInstance(
                AbstractWorld.class.getClassLoader(),
                new Class<?>[]{AbstractWorld.class},
                (p, m, a) -> "getName".equals(m.getName()) ? "world" : null
        );
        SkillMetadata parent = new SkillMetadataImpl(
                SkillTriggers.API, null, null,
                new AbstractLocation(absWorld, 0, 64, 0),
                List.of(), List.of(), 1.0f
        );

        OriginSpec allSpec = OriginSpec.fromTargeter("@EIR{r=15}", OriginSpec.SelectionMode.ALL, OriginSpec.EmptyPolicy.CANCEL, false);
        List<SkillMetadata> clones = svc.prepareChildMetadataList(
                parent, null, null,
                Map.of("dmg", "25"),
                Map.of("element", "LIGHTNING", "dmg", "10"),
                true,
                allSpec,
                expr -> List.of(new Location(null, 10, 64, 0), new Location(null, -10, 64, 5))
        );

        assertEquals(2, clones.size());
        assertEquals(10.0, clones.get(0).getOrigin().getX(), 1e-6);
        assertEquals(-10.0, clones.get(1).getOrigin().getX(), 1e-6);
        assertEquals("25", svc.getScope(clones.get(0)).getOrDefault("dmg", ""));
        assertEquals("LIGHTNING", svc.getScope(clones.get(0)).getOrDefault("element", ""));
    }

    @Test
    void evaluatesBoundVolumesForCuboidSphereCylinderAndWorldMismatch() {
        var cuboid = MxBoundTargeter.BoundVolume.cuboid("world", 0, 60, 0, 10, 70, 10);
        assertTrue(cuboid.contains("world", 0, 60, 0));   // exact min boundary inclusive
        assertTrue(cuboid.contains("world", 10, 70, 10)); // exact max boundary inclusive
        assertFalse(cuboid.contains("world", 10.1, 65, 5));
        assertFalse(cuboid.contains("world_nether", 5, 65, 5)); // world mismatch

        var sphere = MxBoundTargeter.BoundVolume.sphere("world", 0, 64, 0, 5.0);
        assertTrue(sphere.contains("world", 5.0, 64, 0)); // on boundary
        assertTrue(sphere.contains("world", 3.0, 68.0, 0)); // distance = 5.0
        assertFalse(sphere.contains("world", 4.0, 68.0, 0)); // distance > 5.0

        var cyl = MxBoundTargeter.BoundVolume.cylinder("world", 0, 64, 0, 5.0, 3.0);
        assertTrue(cyl.contains("world", 5.0, 67.0, 0));  // on radial + top boundary
        assertFalse(cyl.contains("world", 0.0, 67.1, 0)); // above top
        assertFalse(cyl.contains("world", 5.1, 64.0, 0)); // outside radius
    }
}
