package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@Tag("contract")
class InlineParamsTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "label=\"A,B\",hit=2",
            "label='A,B',hit=2",
            "label=<&dq>A<&cm>B<&dq>,hit=2",
            "label=<&sq>A<&cm>B<&sq><&cm>hit<&eq>2",
            "\"label='A,B',hit=2\""
    })
    void preservesQuotedCommas(String raw) {
        assertEquals(Map.of("label", "A,B", "hit", "2"), MxSkillMechanic.parseInlineParams(raw));
    }

    @Test
    void quotedContentCannotCreateAnExtraParameter() {
        assertEquals(Map.of("label", "A,extra=42", "hit", "2"),
                MxSkillMechanic.parseInlineParams("label=\"A,extra=42\",hit=2"));
    }

    @Test
    void quotedBracketDoesNotConsumeNextParameter() {
        assertEquals(Map.of("label", "(", "hit", "2"),
                MxSkillMechanic.parseInlineParams("label='(',hit=2"));
    }

    @Test
    void preservesNestedCallsAndPlaceholder() {
        assertEquals(Map.of("damage", "max(1,min(2,<caster.level|1>))", "hit", "2"),
                MxSkillMechanic.parseInlineParams("damage=max(1,min(2,<caster.level|1>)),hit=2"));
    }

    @Test
    void escapedSeparatorsOutsideQuotesStillSplit() {
        assertEquals(Map.of("a", "1", "b", "2"),
                MxSkillMechanic.parseInlineParams("\"a<&eq>1<&cm>b<&eq>2\""));
    }

    @Test
    void emptyAndEqualsInValue() {
        assertEquals(Map.of("label", "A=B", "empty", ""),
                MxSkillMechanic.parseInlineParams("label='A=B',empty=\"\""));
        assertEquals(Map.of(), MxSkillMechanic.parseInlineParams(null));
        assertEquals(Map.of(), MxSkillMechanic.parseInlineParams("  "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"if(1<2,3,4)", "if(1>2,3,4)", "if(1<=2,3,4)", "if(2>=1,3,4)",
            "if(<caster.level|1><5,3,4)", "if(a<b,3,4)", "1<2", "O'Brien", "Dragon's Requiem",
            "<skill.var.note|a,b>", "max(1,min(2,3))"})
    void separatesValuesFromTheFollowingParam(String value) {
        assertEquals(Map.of("value", value, "hit", "2"),
                MxSkillMechanic.parseInlineParams("value=" + value + ",hit=2"));
    }

    @Test
    void comparisonsInDifferentParamsDoNotFormAPlaceholder() {
        assertEquals(Map.of("a", "x<y", "b", "y>z", "hit", "2"),
                MxSkillMechanic.parseInlineParams("a=x<y,b=y>z,hit=2"));
    }

    @Test
    void passesBothParamsAndDefaultsToChildSkill() {
        var config = mock(MythicLineConfig.class);
        when(config.getBoolean(any(String[].class), eq(true))).thenReturn(true);
        when(config.getString(any(String[].class), anyString())).thenAnswer(invocation -> {
            String[] keys = invocation.getArgument(0);
            return switch (keys[0]) {
                case "skill" -> "Child";
                case "params" -> "label='A,B',hit=2";
                case "defaults" -> "label=<&dq>C<&cm>D<&dq>,range=6";
                default -> invocation.getArgument(1, String.class);
            };
        });
        var resolver = mock(VariableResolver.class);
        when(resolver.resolveString(eq("Child"), any())).thenReturn("Child");
        var service = mock(MetaSkillParameterService.class);
        var data = mock(SkillMetadata.class);
        when(service.invokeSkill(eq("Child"), same(data), isNull(), isNull(),
                anyMap(), anyMap(), anyBoolean(), isNull())).thenReturn(true);
        assertEquals(SkillResult.SUCCESS, new MxSkillMechanic(service, resolver, config).cast(data));
        verify(service).invokeSkill("Child", data, null, null,
                Map.of("label", "A,B", "hit", "2"), Map.of("label", "C,D", "range", "6"), true, null);
    }

    @Test
    void siblingCallsDoNotMutateParentScopeOrExceedDepthLimit() {
        var resolver = new VariableResolver(
                new dev.mythicexpansion.modules.math.ExpressionEngine(64, 128, 32, 0.0),
                new dev.mythicexpansion.modules.variable.VariableStore(),
                null
        );
        var service = new MetaSkillParameterService(resolver);
        var caster = mock(io.lumine.mythic.api.skills.SkillCaster.class);
        var entity = mock(io.lumine.mythic.api.adapters.AbstractEntity.class);
        var parent = new io.lumine.mythic.core.skills.SkillMetadataImpl(
                io.lumine.mythic.core.skills.SkillTriggers.API, caster, entity);

        for (int i = 0; i < 40; i++) {
            var children = service.prepareChildMetadataList(
                    parent, entity, null, Map.of("idx", String.valueOf(i)), Map.of(), true, null, null);
            assertEquals(1, children.size());
            assertEquals(2, service.getScope(children.get(0)).depth(), "child depth on iteration " + i);
            assertEquals(1, service.getScope(parent).depth(), "parent depth leaked on iteration " + i);
        }
    }
}
