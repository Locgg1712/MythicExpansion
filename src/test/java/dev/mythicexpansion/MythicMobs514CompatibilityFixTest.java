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
}
