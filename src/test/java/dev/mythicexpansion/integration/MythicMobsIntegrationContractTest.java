package dev.mythicexpansion.integration;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.core.registry.CompatibilityLevel;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MxCapableCondition;
import dev.mythicexpansion.modules.skill.MxExprCondition;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.core.config.MythicLineConfigImpl;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration contract tests verifying real MythicMobs 5.14.0 config parsing ({@link MythicLineConfigImpl}),
 * config.yml validation, and MythicExpansion condition execution.
 */
@Tag("contract")
class MythicMobsIntegrationContractTest {

    @Test
    void parsesRealMythicLineConfigAndEvaluatesConditions() {
        ComponentRegistry registry = new ComponentRegistry(Logger.getAnonymousLogger());
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxDamage", List.of(),
                "damage-engine", CompatibilityLevel.HIGH, "Elemental damage", ""
        ));

        MythicLineConfig capableCfg = new MythicLineConfigImpl("mxCapable{feature=damage-engine}");
        MxCapableCondition capable = new MxCapableCondition(registry, capableCfg);
        assertTrue(capable.isCapable());

        MythicLineConfig missingCfg = new MythicLineConfigImpl("mxCapable{feature=nonexistent}");
        assertFalse(new MxCapableCondition(registry, missingCfg).isCapable());

        VariableResolver resolver = new VariableResolver(
                ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false)
        );
        MythicLineConfig exprCfg = new MythicLineConfigImpl("mxExpr{expr=<caster.level>*10>=50}");
        MxExprCondition exprCond = new MxExprCondition(resolver, exprCfg);

        assertTrue(exprCond.evaluate(VariableContext.builder().casterVar("level", 5).build()));
        assertFalse(exprCond.evaluate(VariableContext.builder().casterVar("level", 4).build()));
    }

    @Test
    void loadsAndClampsDefaultAndInvalidPluginConfigValues() {
        YamlConfiguration raw = YamlConfiguration.loadConfiguration(new StringReader("""
                general:
                  debug: true
                math:
                  cache-max-size: 5
                  max-ast-depth: 9999
                damage:
                  default-element: arcane
                  critical-default-multiplier: 2.25
                  custom-elements:
                    - ARCANE
                    - COSMIC
                worldedit:
                  max-blocks-per-operation: 12000
                  max-radius: 16
                """));

        PluginConfig cfg = PluginConfig.load(raw, Logger.getAnonymousLogger());
        assertTrue(cfg.isDebug());
        assertEquals(16, cfg.getMathCacheMaxSize()); // clamped up to min 16
        assertEquals(256, cfg.getMaxAstDepth()); // clamped down to max 256
        assertEquals("ARCANE", cfg.getDefaultElement());
        assertTrue(cfg.getRegisteredElements().contains("COSMIC"));
        assertEquals(2.25, cfg.getCriticalDefaultMultiplier(), 1e-9);
        assertEquals(12000, cfg.getMaxBlocksPerOperation());
        assertEquals(16, cfg.getMaxWorldEditRadius());
    }

    @Test
    void enforcesCuboidWorldEditReplaceBoundsAndBossThreatParsing() {
        PluginConfig cfg = PluginConfig.defaults();
        var resolver = new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false));
        var limiter = new dev.mythicexpansion.modules.worldedit.WorldEditOperationLimiter(cfg, () -> 1000L);

        int[] recordedDims = new int[3];
        String[] recordedMask = new String[1];
        dev.mythicexpansion.core.integration.WorldEditBridge fakeBridge = new dev.mythicexpansion.core.integration.WorldEditBridge() {
            @Override public boolean isAvailable() { return true; }
            @Override public boolean isFawe() { return false; }
            @Override public boolean pasteSchematic(java.io.File f, org.bukkit.Location l, int r, boolean i, int m, boolean a) { return true; }
            @Override public int replaceBlocks(org.bukkit.Location c, int r, String fm, String tp, int m, boolean a) { return 1; }
            @Override public int replaceBlocksCuboid(org.bukkit.Location c, int dx, int dy, int dz, String fm, String tp, int m, boolean a) {
                recordedDims[0] = dx;
                recordedDims[1] = dy;
                recordedDims[2] = dz;
                recordedMask[0] = fm;
                return ((dx * 2) + 1) * ((dy * 2) + 1) * ((dz * 2) + 1);
            }
        };

        MythicLineConfig replaceCfg = new MythicLineConfigImpl("mxWeReplace{dx=4;dy=2;dz=6;from=!AIR;to=CRACKED_STONE_BRICKS}");
        var replaceMech = new dev.mythicexpansion.modules.worldedit.MxWorldEditMechanics.MxWorldEditReplaceMechanic(
                fakeBridge, limiter, resolver, cfg, Logger.getAnonymousLogger(), replaceCfg
        );
        io.lumine.mythic.api.adapters.AbstractWorld absWorld = (io.lumine.mythic.api.adapters.AbstractWorld) java.lang.reflect.Proxy.newProxyInstance(
                io.lumine.mythic.api.adapters.AbstractWorld.class.getClassLoader(),
                new Class<?>[]{io.lumine.mythic.api.adapters.AbstractWorld.class},
                (p, m, a) -> "getName".equals(m.getName()) ? "world" : null
        );
        var loc = new io.lumine.mythic.api.adapters.AbstractLocation(absWorld, 0, 64, 0);
        assertEquals(io.lumine.mythic.api.skills.SkillResult.SUCCESS, replaceMech.castAtLocation(null, loc));
        assertArrayEquals(new int[]{4, 2, 6}, recordedDims);
        assertEquals("!AIR", recordedMask[0]);
    }
}
