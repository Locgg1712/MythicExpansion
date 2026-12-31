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
}
