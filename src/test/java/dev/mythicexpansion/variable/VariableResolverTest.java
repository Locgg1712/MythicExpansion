package dev.mythicexpansion.variable;

import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VariableResolverTest {

    @Test
    void resolvesScopedVariablesDefaultsAndNestedExpressions() {
        ExpressionEngine math = ExpressionEngine.defaultEngine();
        VariableStore store = new VariableStore();
        UUID casterId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        store.setGlobal("server_mult", 2.0);
        store.setEntity(casterId, "rage", 15);
        store.setEntity(targetId, "mark", 3);

        VariableContext ctx = VariableContext.builder()
                .casterId(casterId)
                .targetId(targetId)
                .casterVar("level", 6)
                .casterVar("health", 100.0)
                .targetVar("health", 40.0)
                .skillVar("power", 1.5)
                .parameterScope(ParameterScope.root(Map.of("bonus", "10", "formula", "<caster.level>*2")))
                .build();

        VariableResolver resolver = new VariableResolver(math, store, new PlaceholderApiBridge(false));

        assertEquals(70.0, resolver.resolveDouble("<caster.level>*10 + <param.bonus>", ctx, 0.0), 1e-9);
        assertEquals(12.0, resolver.resolveDouble("<param.formula>", ctx, 0.0), 1e-9);
        assertEquals(30.0, resolver.resolveDouble("<caster.var.rage> * <global.server_mult>", ctx, 0.0), 1e-9);
        assertEquals(5.0, resolver.resolveDouble("<caster.missing|5>", ctx, 0.0), 1e-9);
        assertEquals(15, resolver.resolveInt("14.6", ctx, 0));
        assertEquals(2.5f, resolver.resolveFloat("5 / 2", ctx, 0f), 1e-6f);
        assertEquals("Damage=70", resolver.resolveString("Damage=$[<caster.level>*10 + <param.bonus>]", ctx));
    }

    @Test
    void resolvesSpecialCharacterEscapes() {
        VariableResolver resolver = new VariableResolver(
                ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false)
        );
        String resolved = resolver.resolveString("a<&co>1<&cm>b<&eq>2<&sc>c<&sp>d<&nl><&heart><&skull>", VariableContext.empty());
        assertEquals("a:1,b=2;c d\n\u2665\u2620", resolved);
    }
}
