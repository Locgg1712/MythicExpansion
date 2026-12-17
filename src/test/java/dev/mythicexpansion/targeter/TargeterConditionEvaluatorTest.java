package dev.mythicexpansion.targeter;

import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class TargeterConditionEvaluatorTest {

    @Test
    void evaluatesBooleanLogicAndEntityPredicates() {
        VariableResolver resolver = new VariableResolver(
                ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false)
        );
        TargeterConditionEvaluator evaluator = new TargeterConditionEvaluator(resolver);
        evaluator.registerEntityPredicate("tagged", (ctx, arg) -> "boss".equals(arg));

        Location playerLoc = new Location(null, 3, 64, 4);
        Player player = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isValid" -> true;
                    case "isDead" -> false;
                    case "getHealth" -> 15.0;
                    case "getLocation" -> playerLoc;
                    case "getWorld" -> null;
                    case "hasPermission" -> "arena.vip".equals(args[0]);
                    case "getType" -> EntityType.PLAYER;
                    default -> null;
                }
        );

        Location origin = new Location(null, 0, 64, 0);
        var ctx = new TargeterConditionEvaluator.EntityEvalContext(
                player, origin, VariableContext.builder().build(), e -> false
        );

        var tree1 = ConditionExpressionParser.parse("isLiving AND isPlayer AND distance<=6 AND hasPermission:arena.vip AND tagged:boss");
        assertTrue(evaluator.testEntity(tree1, ctx));

        var tree2 = ConditionExpressionParser.parse("isLiving AND (health<10 OR !isPlayer)");
        assertFalse(evaluator.testEntity(tree2, ctx));

        var tree3 = ConditionExpressionParser.parse("[isLiving,health>=15,!isMob]");
        assertTrue(evaluator.testEntity(tree3, ctx));
    }

    @Test
    void evaluatesLocationConditions() {
        VariableResolver resolver = new VariableResolver(
                ExpressionEngine.defaultEngine(), new VariableStore(), new PlaceholderApiBridge(false)
        );
        TargeterConditionEvaluator evaluator = new TargeterConditionEvaluator(resolver);
        Location origin = new Location(null, 0, 64, 0);
        Location target = new Location(null, 3, 70, 4);
        var ctx = new TargeterConditionEvaluator.LocationEvalContext(target, origin, VariableContext.builder().build());

        assertTrue(evaluator.testLocation(ConditionExpressionParser.parse("y>=65 AND distance<=10"), ctx));
        assertFalse(evaluator.testLocation(ConditionExpressionParser.parse("y<65 OR distance>10"), ctx));
    }
}
