package dev.mythicexpansion.modules.ai;

import com.destroystokyo.paper.entity.ai.GoalType;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Automatically attaches Paper-native {@link AiAndBossEngine} goals defined under
 * {@code MythicExpansion.AIGoals} in any MythicMobs mob YAML file on spawn.
 *
 * <p>Example mob YAML:</p>
 * <pre>
 * MythicExpansion:
 *   AIGoals:
 *     - fleeIf{range=12;distance=10;speed=1.3;conditions="isPlayer";priority=0}
 *     - moveIf{range=20;stopDistance=2.5;speed=1.1;conditions="isPlayer";priority=1}
 *     - nearestIf{range=16;conditions="isPlayer";priority=1}
 *     - doNothing{duration=0;conditions="health<30";priority=0}
 * </pre>
 */
public final class MobAiAttachListener implements Listener {

    private final AiAndBossEngine aiEngine;
    private final Logger logger;

    public MobAiAttachListener(AiAndBossEngine aiEngine, Logger logger) {
        this.aiEngine = aiEngine;
        this.logger = logger;
    }

    @EventHandler
    public void onMobSpawn(MythicMobSpawnEvent event) {
        if (aiEngine == null || event.getMobType() == null || event.getMobType().getConfig() == null) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        List<String> goals = event.getMobType().getConfig().getStringList("MythicExpansion.AIGoals");
        if (goals == null || goals.isEmpty()) {
            return;
        }
        for (String line : goals) {
            if (line == null || line.isBlank()) continue;
            try {
                attachParsedGoal(mob, line.trim());
            } catch (Throwable ex) {
                if (logger != null) {
                    logger.warning("[MobAiAttach] Failed to attach AI goal '" + line + "' to mob "
                            + event.getMobType().getInternalName() + ": " + ex.getMessage());
                }
            }
        }
    }

    public boolean attachParsedGoal(Mob mob, String rawSpec) {
        int braceOpen = rawSpec.indexOf('{');
        String type = (braceOpen >= 0 ? rawSpec.substring(0, braceOpen) : rawSpec).trim().toLowerCase(Locale.ROOT);
        Map<String, String> params = new HashMap<>();
        if (braceOpen >= 0 && rawSpec.endsWith("}")) {
            String inner = rawSpec.substring(braceOpen + 1, rawSpec.length() - 1);
            for (String token : inner.split(";")) {
                int eq = token.indexOf('=');
                if (eq > 0) {
                    String k = token.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                    String v = stripQuotes(token.substring(eq + 1).trim());
                    params.put(k, v);
                }
            }
        }

        int priority = parseInt(params.getOrDefault("priority", params.getOrDefault("p", "0")), 0);
        int duration = parseInt(params.getOrDefault("duration", params.getOrDefault("d", "0")), 0);
        double range = parseDouble(params.getOrDefault("range", params.getOrDefault("r", "16.0")), 16.0);
        double distance = parseDouble(params.getOrDefault("distance", params.getOrDefault("fd", "10.0")), 10.0);
        double stopDist = parseDouble(params.getOrDefault("stopdistance", params.getOrDefault("sd", "2.5")), 2.5);
        double speed = parseDouble(params.getOrDefault("speed", params.getOrDefault("s", "1.2")), 1.2);
        String condRaw = params.getOrDefault("conditions", params.getOrDefault("cond", params.getOrDefault("c", "isLiving")));
        String selfRaw = params.getOrDefault("selfconditions", params.getOrDefault("selfcond", ""));
        var cond = ConditionExpressionParser.parse(condRaw);
        var selfCond = selfRaw.isBlank() ? null : ConditionExpressionParser.parse(selfRaw);

        switch (type) {
            case "donothing", "nothing", "mxdonothing" ->
                    aiEngine.attachDoNothing(mob, priority, duration, cond, EnumSet.of(GoalType.MOVE, GoalType.LOOK, GoalType.JUMP, GoalType.TARGET));
            case "fleeconditional", "fleeif", "mxfleeif" ->
                    aiEngine.attachFleeConditional(mob, priority, range, distance, speed, cond, selfCond);
            case "movetowardsconditional", "moveif", "mxmoveif" ->
                    aiEngine.attachMoveTowardsConditional(mob, priority, range, stopDist, speed, cond, selfCond);
            case "nearestconditionaltarget", "nearestif", "mxnearestif" ->
                    aiEngine.attachNearestConditionalTarget(mob, priority, range, cond,
                            NearestConditionalTargetGoal.PriorityMode.parse(params.getOrDefault("mode", "nearest")),
                            true, true, Set.of());
            case "gotolocationconditional", "gotoif", "mxgotoif" -> {
                double x = parseDouble(params.getOrDefault("x", "0"), 0.0);
                double y = parseDouble(params.getOrDefault("y", "0"), 0.0);
                double z = parseDouble(params.getOrDefault("z", "0"), 0.0);
                boolean rel = Boolean.parseBoolean(params.getOrDefault("relative", params.getOrDefault("rel", "false")));
                double arrival = parseDouble(params.getOrDefault("arrivalradius", params.getOrDefault("radius", "1.5")), 1.5);
                boolean stopOnArrival = Boolean.parseBoolean(params.getOrDefault("stoponarrival", params.getOrDefault("once", "true")));
                aiEngine.attachGoToLocationConditional(mob, priority, x, y, z, rel, arrival, speed, stopOnArrival,
                        selfCond != null ? selfCond : cond);
            }
            case "meleeattackconditional", "meleeif", "mxmeleeif" -> {
                double reach = parseDouble(params.getOrDefault("reach", "2.5"), 2.5);
                int interval = parseInt(params.getOrDefault("interval", params.getOrDefault("cooldown", "20")), 20);
                aiEngine.attachMeleeAttackConditional(mob, priority, range, speed, reach, interval, cond, selfCond);
            }
            case "arrowattackconditional", "arrowif", "mxarrowif",
                 "bowattackconditional", "bowif", "mxbowif",
                 "crossbowattackconditional", "crossbowif", "mxcrossbowif" -> {
                double minRange = parseDouble(params.getOrDefault("minrange", params.getOrDefault("min", "4.0")), 4.0);
                int interval = parseInt(params.getOrDefault("interval", params.getOrDefault("cooldown", "25")), 25);
                int charge = parseInt(params.getOrDefault("chargeticks", params.getOrDefault("charge", "0")), 0);
                var style = RangedAttackConditionalGoal.RangedStyle.parse(type);
                aiEngine.attachRangedAttackConditional(mob, priority, style, minRange, range, speed, interval, charge, cond, selfCond);
            }
            case "movewithinconditional", "movewithinif", "mxmovewithinif" -> {
                double minDist = parseDouble(params.getOrDefault("mindistance", params.getOrDefault("min", "4.0")), 4.0);
                double maxDist = parseDouble(params.getOrDefault("maxdistance", params.getOrDefault("max", String.valueOf(range))), range);
                aiEngine.attachMoveWithinConditional(mob, priority, range, minDist, maxDist, speed, cond, selfCond);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static String stripQuotes(String s) {
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static double parseDouble(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (NumberFormatException e) { return def; }
    }
}
