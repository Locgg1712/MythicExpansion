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
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration contract tests verifying real MythicMobs 5.14.0 config parsing ({@link MythicLineConfigImpl}),
 * config.yml validation, and MythicExpansion condition execution.
 */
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
}
