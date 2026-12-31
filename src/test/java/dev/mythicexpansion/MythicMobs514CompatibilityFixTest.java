package dev.mythicexpansion;

import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure core regression tests for MythicMobs 5.14.0 & Paper 26.3 runtime compatibility fixes.
 */
class MythicMobs514CompatibilityFixTest {

    @Test
    void stripsSurroundingQuotesPreservedByMythicLineConfig() {
        var node = ConditionExpressionParser.parse("\"isLiving AND !isCaster\"");
        assertTrue(node instanceof ConditionExpressionParser.ConditionNode.And,
                "Expected And node, got: " + node);
        var and = (ConditionExpressionParser.ConditionNode.And) node;
        assertEquals(new ConditionExpressionParser.ConditionNode.Atom("isLiving"), and.left());
        assertEquals(new ConditionExpressionParser.ConditionNode.Not(
                new ConditionExpressionParser.ConditionNode.Atom("isCaster")), and.right());

        var vr = new VariableResolver(
                ExpressionEngine.defaultEngine(),
                new VariableStore(),
                null
        );
        var ctx = VariableContext.builder().casterVar("level", 1.0).build();
        assertEquals(10.6, vr.resolveDouble("\"10 + <caster.level|1> * 0.6\"", ctx, 0.0), 1e-6);

        var params = MxSkillMechanic.parseInlineParams("\"hit=2\"");
        assertEquals("2", params.get("hit"));

        var escapedParams = MxSkillMechanic.parseInlineParams("\"hit<&eq>2\"");
        assertEquals("2", escapedParams.get("hit"));
    }

    @Test
    void childMetadataPreservesEntityTargetWithoutCallingSetLocationTarget() {
        var vr = new VariableResolver(
                ExpressionEngine.defaultEngine(),
                new VariableStore(),
                null
        );
        var svc = new MetaSkillParameterService(vr);
        var parent = Mockito.mock(SkillMetadata.class);
        var child = Mockito.mock(SkillMetadata.class);
        var targetEntity = Mockito.mock(AbstractEntity.class);
        var targetLocation = Mockito.mock(AbstractLocation.class);
        Mockito.when(parent.deepClone()).thenReturn(child);

        svc.prepareChildMetadata(parent, targetEntity, targetLocation, Map.of(), true, null);

        Mockito.verify(child).setEntityTarget(targetEntity);
        Mockito.verify(child, Mockito.never()).setLocationTarget(ArgumentMatchers.any());
    }

    @Test
    void parseInlineParamsPreservesQuotedCommasEscapesAndUnbalancedBrackets() {
        var quotedComma = MxSkillMechanic.parseInlineParams("label=\"A,B\",hit=2");
        assertEquals("A,B", quotedComma.get("label"));
        assertEquals("2", quotedComma.get("hit"));

        var mythicEscaped = MxSkillMechanic.parseInlineParams("label=<&dq>A<&cm>B<&dq>,hit=2");
        assertEquals("A,B", mythicEscaped.get("label"));
        assertEquals("2", mythicEscaped.get("hit"));

        var unquotedCommaEscape = MxSkillMechanic.parseInlineParams("a=1<&cm>b=2");
        assertEquals("1", unquotedCommaEscape.get("a"));
        assertEquals("2", unquotedCommaEscape.get("b"));

        var fnComma = MxSkillMechanic.parseInlineParams("damage=max(1,2),hit=2");
        assertEquals("max(1,2)", fnComma.get("damage"));
        assertEquals("2", fnComma.get("hit"));

        var eqInQuotes = MxSkillMechanic.parseInlineParams("label=\"A=B\",hit=2");
        assertEquals("A=B", eqInQuotes.get("label"));
        assertEquals("2", eqInQuotes.get("hit"));

        var unbalancedLt = MxSkillMechanic.parseInlineParams("msg=\"HP < 50%\",hit=2");
        assertEquals("HP < 50%", unbalancedLt.get("msg"));
        assertEquals("2", unbalancedLt.get("hit"));

        var nestedDouble = MxSkillMechanic.parseInlineParams("msg=\"Say \\\"hi, world\\\"\",hit=2");
        assertEquals("Say \"hi, world\"", nestedDouble.get("msg"));
        assertEquals("2", nestedDouble.get("hit"));

        var escapedSingle = MxSkillMechanic.parseInlineParams("msg='It\\'s, fine',hit=2");
        assertEquals("It's, fine", escapedSingle.get("msg"));
        assertEquals("2", escapedSingle.get("hit"));

        var separateQuoted = MxSkillMechanic.parseInlineParams("\"a=1\",b=\"2\"");
        assertEquals("1", separateQuoted.get("a"));
        assertEquals("2", separateQuoted.get("b"));

        var unclosed = MxSkillMechanic.parseInlineParams("label=\"unclosed,still=kept");
        assertEquals("\"unclosed,still=kept", unclosed.get("label"));
    }

    @Test
    void parseInlineParamsMergesParamsOverDefaultsWithoutLosingQuotedValues() {
        var defaults = MxSkillMechanic.parseInlineParams("label=\"default,val\",hit=1,tag='keep,me'");
        var params = MxSkillMechanic.parseInlineParams("label=\"override,val\",extra=\"HP < 30%\"");

        var merged = new java.util.LinkedHashMap<>(defaults);
        merged.putAll(params);
        assertEquals("override,val", merged.get("label"));
        assertEquals("1", merged.get("hit"));
        assertEquals("keep,me", merged.get("tag"));
        assertEquals("HP < 30%", merged.get("extra"));
    }

    @Test
    void mxEntitiesNearPinResolvesOwnerScopedPinsWithGlobalFallbackAndParsesCond() throws Exception {
        var pinEngine = new dev.mythicexpansion.modules.pin.PinEngine(java.util.logging.Logger.getLogger("PinTest"));
        java.util.UUID caster = java.util.UUID.randomUUID();
        java.util.UUID other = java.util.UUID.randomUUID();

        // Owner-scoped transient pin overrides global pin; global pin serves as fallback for other owners.
        pinEngine.setLocationForOwner(null, "arena_pin", "world", 10.0, 64.0, 10.0, 0L);
        pinEngine.setLocationForOwner(caster, "arena_pin", "world", 25.0, 70.0, 25.0, 5000L);
        pinEngine.setLocationForOwner(caster, "combat_only", "world", 5.0, 64.0, 5.0, 5000L);

        var cfgWithCond = Mockito.mock(io.lumine.mythic.api.config.MythicLineConfig.class);
        Mockito.when(cfgWithCond.getString(ArgumentMatchers.any(String[].class), ArgumentMatchers.anyString())).thenAnswer(inv -> {
            String[] keys = inv.getArgument(0);
            String key = keys[0];
            if ("pin".equals(key)) return "combat_only";
            if ("conditions".equals(key)) return "isLiving&&!isCaster";
            return inv.getArgument(1);
        });
        Mockito.when(cfgWithCond.getDouble(ArgumentMatchers.any(String[].class), ArgumentMatchers.anyDouble())).thenReturn(6.5);
        Mockito.when(cfgWithCond.getBoolean(ArgumentMatchers.any(String[].class), ArgumentMatchers.anyBoolean())).thenAnswer(inv -> inv.getArgument(1));

        var vr = new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
        var evaluator = new dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator(vr);
        var targeter = new dev.mythicexpansion.modules.pin.MxEntitiesNearPinTargeter(
                null, new dev.mythicexpansion.core.scheduler.SchedulerAdapter(), pinEngine, evaluator, cfgWithCond
        );

        var resolvePin = dev.mythicexpansion.modules.pin.MxEntitiesNearPinTargeter.class.getDeclaredMethod("resolvePin", java.util.UUID.class);
        resolvePin.setAccessible(true);
        var isIncludeCaster = dev.mythicexpansion.modules.pin.MxEntitiesNearPinTargeter.class.getDeclaredMethod("isIncludeCaster");
        isIncludeCaster.setAccessible(true);
        var getConditionTree = dev.mythicexpansion.modules.pin.MxEntitiesNearPinTargeter.class.getDeclaredMethod("getConditionTree");
        getConditionTree.setAccessible(true);

        @SuppressWarnings("unchecked")
        var casterCombat = (java.util.Optional<dev.mythicexpansion.modules.pin.PinDefinition.PinLocation>) resolvePin.invoke(targeter, caster);
        assertTrue(casterCombat.isPresent(), "Expected owner-scoped combat_only pin to resolve for caster");
        assertEquals(5.0, casterCombat.get().x(), 1e-6);

        @SuppressWarnings("unchecked")
        var otherCombat = (java.util.Optional<dev.mythicexpansion.modules.pin.PinDefinition.PinLocation>) resolvePin.invoke(targeter, other);
        assertTrue(otherCombat.isEmpty(), "Expected owner-scoped combat_only pin to stay invisible to other casters");

        assertEquals(false, isIncludeCaster.invoke(targeter), "Non-blank cond should default includeCaster to false");
        assertTrue(getConditionTree.invoke(targeter) instanceof ConditionExpressionParser.ConditionNode.And);

        var cfgFallback = Mockito.mock(io.lumine.mythic.api.config.MythicLineConfig.class);
        Mockito.when(cfgFallback.getString(ArgumentMatchers.any(String[].class), ArgumentMatchers.anyString())).thenAnswer(inv -> {
            String[] keys = inv.getArgument(0);
            if ("pin".equals(keys[0])) return "arena_pin";
            return inv.getArgument(1);
        });
        Mockito.when(cfgFallback.getDouble(ArgumentMatchers.any(String[].class), ArgumentMatchers.anyDouble())).thenReturn(8.0);
        Mockito.when(cfgFallback.getBoolean(ArgumentMatchers.any(String[].class), ArgumentMatchers.anyBoolean())).thenAnswer(inv -> inv.getArgument(1));

        var fallbackTargeter = new dev.mythicexpansion.modules.pin.MxEntitiesNearPinTargeter(
                null, new dev.mythicexpansion.core.scheduler.SchedulerAdapter(), pinEngine, evaluator, cfgFallback
        );
        @SuppressWarnings("unchecked")
        var casterArena = (java.util.Optional<dev.mythicexpansion.modules.pin.PinDefinition.PinLocation>) resolvePin.invoke(fallbackTargeter, caster);
        @SuppressWarnings("unchecked")
        var otherArena = (java.util.Optional<dev.mythicexpansion.modules.pin.PinDefinition.PinLocation>) resolvePin.invoke(fallbackTargeter, other);
        assertEquals(25.0, casterArena.orElseThrow().x(), 1e-6);
        assertEquals(10.0, otherArena.orElseThrow().x(), 1e-6);
        assertEquals(true, isIncludeCaster.invoke(fallbackTargeter), "Blank cond should preserve includeCaster=true default");
    }
}
