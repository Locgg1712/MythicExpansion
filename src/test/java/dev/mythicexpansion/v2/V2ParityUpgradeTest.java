package dev.mythicexpansion.v2;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.MythicMobsComponentRegistrar;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.ai.GoToLocationConditionalGoal;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.converter.PackConverterEngine;
import dev.mythicexpansion.modules.damage.DamageCalculationRequest;
import dev.mythicexpansion.modules.damage.DamageCalculationResult;
import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.damage.DamageModifierProfile;
import dev.mythicexpansion.modules.damage.MxDamageMechanic;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ProjectileConfig;
import dev.mythicexpansion.modules.projectile.ProjectileEngine;
import dev.mythicexpansion.modules.scaling.ScalingEngine;
import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class V2ParityUpgradeTest {

    private static ExpressionEngine newExprEngine() {
        return new ExpressionEngine(512, 256, 32, 0.0);
    }

    @Test
    void damageEngineComputesBonusDamageModifiersAndTracksTags() {
        DamageEngine engine = new DamageEngine(PluginConfig.defaults());
        DamageElement fire = DamageElement.of("FIRE");
        DamageElement ice = DamageElement.of("ICE");
        DamageElement arcane = DamageElement.of("ARCANE");

        DamageModifierProfile profile = new DamageModifierProfile(
                Map.of("FIRE", 0.5, "ARCANE", 2.0),
                Set.of("ICE"),
                Map.of()
        );

        DamageCalculationRequest req = new DamageCalculationRequest(
                10.0,
                DamageElement.PHYSICAL,
                1.0,
                0.0,
                1.5,
                false,
                false,
                false,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "mxDamage",
                Map.of(fire, 10.0, ice, 20.0, arcane, 5.0),
                Map.of(fire, 1.5),
                Set.of("BossHit", "FIRE_BURST")
        );

        DamageCalculationResult res = engine.calculate(req, profile, () -> 0.99);
        // Primary: 10.0; FIRE: 10 * 1.5 * 0.5 = 7.5; ICE: immune -> skipped; ARCANE: 5 * 1.0 * 2.0 = 10.0
        assertEquals(27.5, res.finalDamage(), 1e-6);
        assertEquals(7.5, res.bonusBreakdown().get(fire), 1e-6);
        assertNull(res.bonusBreakdown().get(ice));
        assertEquals(10.0, res.bonusBreakdown().get(arcane), 1e-6);
        assertTrue(res.tags().contains("bosshit"));
        assertTrue(res.tags().contains("fire_burst"));

        // Parser helper check
        var parsedMap = MxDamageMechanic.parseElementValueMap("FIRE:10, ICE:5+2", new VariableResolver(newExprEngine(), new VariableStore(), null), VariableContext.empty());
        assertEquals(10.0, parsedMap.get(fire), 1e-6);
        assertEquals(7.0, parsedMap.get(ice), 1e-6);
    }

    @Test
    void projectileStopAndBlockConditionsHelpersEvaluateCorrectly() {
        var eval = new TargeterConditionEvaluator(new VariableResolver(newExprEngine(), new VariableStore(), null));
        Location loc = new Location(null, 0, 80, 0);

        // Null conditions use safe defaults
        assertFalse(ProjectileEngine.shouldStopAtLocation(null, loc, eval));
        assertTrue(ProjectileEngine.shouldCollideWithBlock(null, loc, eval));

        // Explicit boolean literal condition
        var stopTrue = ConditionExpressionParser.parse("true");
        var stopFalse = ConditionExpressionParser.parse("false");
        assertTrue(ProjectileEngine.shouldStopAtLocation(stopTrue, loc, eval));
        assertFalse(ProjectileEngine.shouldStopAtLocation(stopFalse, loc, eval));
        assertFalse(ProjectileEngine.shouldCollideWithBlock(stopFalse, loc, eval));

        ProjectileConfig cfg = new ProjectileConfig(
                1.0, 0.0, 0, 0.9, 1.0, false, 100, 32.0, 0, false, 0.0, 0.0, false,
                0.5, 5.0, DamageElement.PHYSICAL, null, null, "", "", "", "", "", true
        );
        assertNull(cfg.stopConditions());
        assertNull(cfg.blockConditions());
    }

    @Test
    void goToLocationGoalResolvesAbsoluteAndRelativeCoordinates() {
        Location anchor = new Location(null, 10, 64, -5);
        Location rel = GoToLocationConditionalGoal.resolveDestination(anchor, 5, 2, -3, true);
        assertEquals(15.0, rel.getX(), 1e-6);
        assertEquals(66.0, rel.getY(), 1e-6);
        assertEquals(-8.0, rel.getZ(), 1e-6);

        Location abs = GoToLocationConditionalGoal.resolveDestination(anchor, 100, 70, 200, false);
        assertEquals(100.0, abs.getX(), 1e-6);
        assertEquals(70.0, abs.getY(), 1e-6);
        assertEquals(200.0, abs.getZ(), 1e-6);

        assertTrue(GoToLocationConditionalGoal.isWithinArrivalRadius(2.25, 1.5));
        assertFalse(GoToLocationConditionalGoal.isWithinArrivalRadius(2.5, 1.5));
    }

    @Test
    void scalingEngineRespectsMobOverWorldOverGlobalPrecedenceAndMultiStat() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("scaling.default-health-equation", "base + level");
        yaml.set("scaling.default-damage-equation", "base + level");
        yaml.set("scaling.worlds.dungeon.health-equation", "base * level");
        yaml.set("scaling.worlds.dungeon.armor-equation", "base + level * 2");
        yaml.set("scaling.worlds.dungeon.speed-equation", "base * 1.2");
        yaml.set("scaling.mobs.Boss.health-equation", "base * level * 3");
        PluginConfig cfg = PluginConfig.load(yaml, null);
        ScalingEngine scaling = new ScalingEngine(newExprEngine(), cfg);

        // Global fallback
        assertEquals(15.0, scaling.computeScaledHealth("overworld", "Zombie", 10.0, 5.0, 1.0, 2.0, 0.0), 1e-6);
        // World override
        assertEquals(50.0, scaling.computeScaledHealth("dungeon", "Zombie", 10.0, 5.0, 1.0, 2.0, 0.0), 1e-6);
        assertEquals(12.0, scaling.computeScaledArmor("dungeon", "Zombie", 2.0, 5.0, 1.0, 10.0, 2.0), 1e-6);
        assertEquals(0.30, scaling.computeScaledSpeed("dungeon", "Zombie", 0.25, 5.0, 1.0, 10.0, 2.0), 1e-6);
        // Mob override beats world override
        assertEquals(150.0, scaling.computeScaledHealth("dungeon", "Boss", 10.0, 5.0, 1.0, 2.0, 0.0), 1e-6);
        // Armor unchanged when no override exists
        assertEquals(4.0, scaling.computeScaledArmor("overworld", "Zombie", 4.0, 5.0, 1.0, 10.0, 2.0), 1e-6);
    }

    @Test
    void auraEngineSupportsEventHooksAndProjectileRebound() {
        AuraEngine engine = new AuraEngine(null, null, null);
        UUID id = UUID.randomUUID();
        AuraEngine.AuraConfig cfg = new AuraEngine.AuraConfig(
                "shield", 100, 10, 1, 2,
                "", "", "", "", "", true, false, false,
                "CounterSkill", "VolleySkill", "DeathNova", true
        );
        engine.applyAura(id, cfg, null, null);

        assertEquals(List.of("CounterSkill"), engine.onEntityAttack(id, null));
        assertEquals(List.of("VolleySkill"), engine.onEntityShoot(id, null));
        assertEquals(List.of("DeathNova"), engine.onEntityDeath(id));
        assertTrue(engine.hasReboundAura(id));

        Vector rebounded = AuraEngine.computeReboundVelocity(new Vector(1.0, -0.5, 2.0));
        assertEquals(-1.0, rebounded.getX(), 1e-6);
        assertEquals(0.5, rebounded.getY(), 1e-6);
        assertEquals(-2.0, rebounded.getZ(), 1e-6);
    }

    @Test
    void placeholderHelpersFormatDurationColorsAndTernary() {
        assertEquals("0.0s", MxPlaceholderRegistrar.formatDurationTicks(0));
        assertEquals("5.0s", MxPlaceholderRegistrar.formatDurationTicks(100));
        assertEquals("1m 5s", MxPlaceholderRegistrar.formatDurationTicks(1300));
        assertEquals("1h 1m 0s", MxPlaceholderRegistrar.formatDurationTicks(73200));

        assertEquals("#FF00AA", MxPlaceholderRegistrar.normalizeColor("#f0a"));
        assertEquals("#112233", MxPlaceholderRegistrar.normalizeColor("17, 34, 51"));
        assertEquals("#ABCDEF", MxPlaceholderRegistrar.normalizeColor("abcdef"));
        assertEquals("#FFFFFF", MxPlaceholderRegistrar.normalizeColor("invalid"));

        VariableResolver resolver = new VariableResolver(newExprEngine(), new VariableStore(), null);
        VariableContext ctx = VariableContext.empty();
        assertEquals("HIGH", MxPlaceholderRegistrar.evaluateTernary("10>5?HIGH:LOW", resolver, ctx));
        assertEquals("LOW", MxPlaceholderRegistrar.evaluateTernary("2>=5?HIGH:LOW", resolver, ctx));
        assertEquals("MATCH", MxPlaceholderRegistrar.evaluateTernary("fire==FIRE?MATCH:NO", resolver, ctx));
    }

    @Test
    void packConverterTranslatesAllV2Syntax() {
        assertTrue(PackConverterEngine.convertLine("  - showDialog{d=intro} @target").convertedLine().contains("mxDialog"));
        assertTrue(PackConverterEngine.convertLine("  - openCustomMenu{m=shop} @trigger").convertedLine().contains("mxOpenMenu"));
        assertTrue(PackConverterEngine.convertLine("  - aura{auraName=burn;d=40} @target").convertedLine().contains("mxAura"));
        assertTrue(PackConverterEngine.convertLine("  - metavariableskill{var=x;value=10} @self").convertedLine().contains("mxVarSkill"));
        assertTrue(PackConverterEngine.convertLine("  - goToLocationConditional{x=1;y=64;z=1}").convertedLine().contains("mxGoToIf"));
        assertTrue(PackConverterEngine.convertLine("  - damage{amount=5;tags=boss} @bound{r=5}").convertedLine().contains("@mxBound"));
        assertTrue(PackConverterEngine.convertLine("  - skill{s=Blast;origin=@target} @self").convertedLine().contains("mxSkill"));
        assertTrue(PackConverterEngine.convertLine("  - damage{a=5;bonusDamage=FIRE:10} @target").convertedLine().contains("mxDamage"));
    }

    @Test
    void componentRegistryPopulatesAllV2ComponentsWithoutCollisions() {
        ComponentRegistry registry = new ComponentRegistry(null);
        new MythicMobsComponentRegistrar(null).populateDescriptors(registry);
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxOpenMenu").isPresent());
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxDialog").isPresent());
        assertTrue(registry.find(ComponentDescriptor.ComponentType.GUI_COMMAND, "mxCommandSkill").isPresent());
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxVarSkill").isPresent());
        assertTrue(registry.find(ComponentDescriptor.ComponentType.MECHANIC, "mxGoToIf").isPresent());
        assertTrue(registry.find(ComponentDescriptor.ComponentType.CONDITION, "mxDamageHasTag").isPresent());
    }
}
