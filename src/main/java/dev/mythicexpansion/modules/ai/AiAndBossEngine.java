package dev.mythicexpansion.modules.ai;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.destroystokyo.paper.entity.ai.GoalType;

/**
 * Manages Paper-native AI goal attachment ({@code mxAiGoal}) and multi-phase boss state machines ({@code mxBossPhase}).
 */
public final class AiAndBossEngine {

    public record BossPhaseDefinition(
            String id,
            double maxHealthPercent,
            String transitionSkill
    ) {}

    public record PhaseTransition(
            String previousPhase,
            String newPhase,
            String transitionSkill
    ) {}

    private static final class BossState {
        final List<BossPhaseDefinition> phases; // sorted descending by maxHealthPercent
        String currentPhaseId;
        long enteredAtMillis;

        BossState(List<BossPhaseDefinition> phases) {
            this.phases = phases;
            this.currentPhaseId = phases.isEmpty() ? "none" : phases.get(0).id();
            this.enteredAtMillis = System.currentTimeMillis();
        }
    }

    private final Plugin plugin;
    private volatile PluginConfig config;
    private final TargeterConditionEvaluator evaluator;
    private final MetaSkillParameterService skillService;
    private final Map<UUID, BossState> bossStates = new ConcurrentHashMap<>();

    public AiAndBossEngine(
            Plugin plugin,
            PluginConfig config,
            TargeterConditionEvaluator evaluator,
            MetaSkillParameterService skillService
    ) {
        this.plugin = plugin;
        this.config = config;
        this.evaluator = evaluator;
        this.skillService = skillService;
    }

    public void reload(PluginConfig newConfig) {
        this.config = newConfig;
    }

    public void clearEntity(UUID entityId) {
        if (entityId != null) {
            bossStates.remove(entityId);
        }
    }

    public void clearAll() {
        bossStates.clear();
    }

    public void configureBossPhases(UUID entityId, List<BossPhaseDefinition> definitions) {
        if (entityId == null || definitions == null || definitions.isEmpty()) return;
        List<BossPhaseDefinition> sorted = new ArrayList<>(definitions);
        sorted.sort(Comparator.comparingDouble(BossPhaseDefinition::maxHealthPercent).reversed());
        bossStates.put(entityId, new BossState(List.copyOf(sorted)));
    }

    public Optional<PhaseTransition> evaluateBossPhase(UUID entityId, double healthPercent) {
        BossState state = bossStates.get(entityId);
        if (state == null || state.phases.isEmpty()) {
            return Optional.empty();
        }
        BossPhaseDefinition matched = state.phases.get(0);
        for (BossPhaseDefinition def : state.phases) {
            if (healthPercent <= def.maxHealthPercent()) {
                matched = def;
            }
        }
        if (!matched.id().equals(state.currentPhaseId)) {
            String prev = state.currentPhaseId;
            state.currentPhaseId = matched.id();
            state.enteredAtMillis = System.currentTimeMillis();
            return Optional.of(new PhaseTransition(prev, matched.id(), matched.transitionSkill()));
        }
        return Optional.empty();
    }

    public Optional<PhaseTransition> forceBossPhase(UUID entityId, String phaseId) {
        BossState state = bossStates.get(entityId);
        if (state == null || phaseId == null || phaseId.isBlank()) {
            return Optional.empty();
        }
        for (BossPhaseDefinition def : state.phases) {
            if (def.id().equalsIgnoreCase(phaseId.trim())) {
                if (def.id().equals(state.currentPhaseId)) {
                    return Optional.empty();
                }
                String prev = state.currentPhaseId;
                state.currentPhaseId = def.id();
                state.enteredAtMillis = System.currentTimeMillis();
                return Optional.of(new PhaseTransition(prev, def.id(), def.transitionSkill()));
            }
        }
        return Optional.empty();
    }

    public String getCurrentPhase(UUID entityId) {
        if (entityId == null) return "none";
        BossState state = bossStates.get(entityId);
        return state != null ? state.currentPhaseId : "none";
    }

    public static List<BossPhaseDefinition> parsePhasesSpec(String spec) {
        List<BossPhaseDefinition> list = new ArrayList<>();
        if (spec == null || spec.isBlank()) return list;
        for (String entry : spec.split(",")) {
            String[] parts = entry.trim().split(":");
            if (parts.length < 2) continue;
            String id = parts[0].trim();
            double threshold;
            try {
                threshold = Double.parseDouble(parts[1].trim());
            } catch (NumberFormatException ex) {
                continue;
            }
            String skill = parts.length >= 3 ? parts[2].trim() : "";
            list.add(new BossPhaseDefinition(id, threshold, skill));
        }
        return list;
    }

    public void attachDoNothing(Mob mob, int priority, int durationTicks, ConditionExpressionParser.ConditionNode cond, EnumSet<GoalType> types) {
        DoNothingGoal goal = new DoNothingGoal(plugin, mob, types, cond, evaluator, durationTicks);
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachFleeConditional(
            Mob mob, int priority, double range, double fleeDistance, double speed,
            ConditionExpressionParser.ConditionNode threatCond, ConditionExpressionParser.ConditionNode selfCond
    ) {
        double clampedRange = Math.min(range, config.getMaxAiDetectionRange());
        FleeConditionalGoal goal = new FleeConditionalGoal(
                plugin, mob, clampedRange, fleeDistance, speed, threatCond, selfCond, evaluator, config.getAiGoalTickInterval()
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachNearestConditionalTarget(
            Mob mob, int priority, double range, ConditionExpressionParser.ConditionNode cond,
            NearestConditionalTargetGoal.PriorityMode mode, boolean targetSwitch, boolean ignoreSameFaction,
            Set<EntityType> blacklist
    ) {
        double clampedRange = Math.min(range, config.getMaxAiDetectionRange());
        NearestConditionalTargetGoal goal = new NearestConditionalTargetGoal(
                plugin, mob, clampedRange, cond, mode, targetSwitch, ignoreSameFaction, blacklist, evaluator, config.getAiGoalTickInterval()
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    /**
     * Mechanic ({@code mxAiGoal}, {@code mxDoNothing}, {@code mxFleeIf}, {@code mxNearestIf}) attaching Paper AI goals.
     */
    public static final class MxAiGoalMechanic implements ITargetedEntitySkill, INoTargetSkill {

        private final AiAndBossEngine engine;
        private final String goalType;
        private final int priority;
        private final int durationTicks;
        private final double range;
        private final double fleeDistance;
        private final double speed;
        private final ConditionExpressionParser.ConditionNode conditions;
        private final ConditionExpressionParser.ConditionNode selfConditions;
        private final NearestConditionalTargetGoal.PriorityMode priorityMode;
        private final boolean targetSwitch;
        private final boolean ignoreSameFaction;
        private final Set<EntityType> blacklist;
        private final EnumSet<GoalType> blockedTypes;

        public MxAiGoalMechanic(AiAndBossEngine engine, String forcedGoal, MythicLineConfig config) {
            this.engine = engine;
            this.goalType = (forcedGoal != null && !forcedGoal.isBlank()
                    ? forcedGoal
                    : config.getString(new String[]{"goal", "type", "g"}, "doNothing")).toLowerCase(Locale.ROOT);
            this.priority = config.getInteger(new String[]{"priority", "p"}, 0);
            this.durationTicks = config.getInteger(new String[]{"duration", "ticks", "d"}, 0);
            this.range = config.getDouble(new String[]{"range", "radius", "r"}, 16.0);
            this.fleeDistance = config.getDouble(new String[]{"distance", "fleeDistance", "fd"}, 10.0);
            this.speed = config.getDouble(new String[]{"speed", "s"}, 1.2);
            this.conditions = ConditionExpressionParser.parse(config.getString(new String[]{"conditions", "cond", "c"}, "isLiving"));
            String selfRaw = config.getString(new String[]{"selfConditions", "selfCond"}, "");
            this.selfConditions = selfRaw.isBlank() ? null : ConditionExpressionParser.parse(selfRaw);
            this.priorityMode = NearestConditionalTargetGoal.PriorityMode.parse(
                    config.getString(new String[]{"targetPriority", "mode"}, "nearest")
            );
            this.targetSwitch = config.getBoolean(new String[]{"targetSwitch", "switch"}, true);
            this.ignoreSameFaction = config.getBoolean(new String[]{"ignoreSameFaction", "respectFaction"}, true);
            this.blacklist = parseBlacklist(config.getString(new String[]{"blacklist", "ignore"}, ""));
            this.blockedTypes = parseGoalTypes(config.getString(new String[]{"blockTypes", "disable"}, ""));
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            return applyTo(caster);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return applyTo(target);
        }

        private SkillResult applyTo(AbstractEntity target) {
            if (target == null || !(target.getBukkitEntity() instanceof Mob mob)) {
                return SkillResult.INVALID_TARGET;
            }
            switch (goalType) {
                case "donothing", "nothing" ->
                        engine.attachDoNothing(mob, priority, durationTicks, conditions, blockedTypes);
                case "fleeconditional", "fleeif" ->
                        engine.attachFleeConditional(mob, priority, range, fleeDistance, speed, conditions, selfConditions);
                case "nearestconditionaltarget", "nearestif" ->
                        engine.attachNearestConditionalTarget(mob, priority, range, conditions, priorityMode, targetSwitch, ignoreSameFaction, blacklist);
                default -> {
                    return SkillResult.INVALID_CONFIG;
                }
            }
            return SkillResult.SUCCESS;
        }

        private static Set<EntityType> parseBlacklist(String raw) {
            Set<EntityType> set = new HashSet<>();
            if (raw == null || raw.isBlank()) return set;
            for (String token : raw.split(",")) {
                try {
                    set.add(EntityType.valueOf(token.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {}
            }
            return set;
        }

        private static EnumSet<GoalType> parseGoalTypes(String raw) {
            if (raw == null || raw.isBlank()) {
                return EnumSet.of(GoalType.MOVE, GoalType.LOOK, GoalType.JUMP, GoalType.TARGET);
            }
            EnumSet<GoalType> set = EnumSet.noneOf(GoalType.class);
            for (String token : raw.split(",")) {
                try {
                    set.add(GoalType.valueOf(token.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {}
            }
            return set.isEmpty() ? EnumSet.of(GoalType.MOVE, GoalType.LOOK, GoalType.JUMP, GoalType.TARGET) : set;
        }
    }

    /**
     * Mechanic ({@code mxBossPhase}) configuring, evaluating, or forcing boss phase transitions.
     */
    public static final class MxBossPhaseMechanic implements ITargetedEntitySkill, INoTargetSkill {

        private final AiAndBossEngine engine;
        private final String action;
        private final String phasesSpec;
        private final String targetPhase;

        public MxBossPhaseMechanic(AiAndBossEngine engine, MythicLineConfig config) {
            this.engine = engine;
            this.action = config.getString(new String[]{"action", "a"}, "evaluate").toLowerCase(Locale.ROOT);
            this.phasesSpec = config.getString(new String[]{"phases", "p"}, "");
            this.targetPhase = config.getString(new String[]{"phase", "set"}, "");
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            return run(data, caster);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return run(data, target);
        }

        private SkillResult run(SkillMetadata data, AbstractEntity entity) {
            if (entity == null) return SkillResult.INVALID_TARGET;
            UUID id = entity.getUniqueId();
            switch (action) {
                case "configure", "init", "setup" -> {
                    List<BossPhaseDefinition> defs = parsePhasesSpec(phasesSpec);
                    if (defs.isEmpty()) return SkillResult.INVALID_CONFIG;
                    engine.configureBossPhases(id, defs);
                    return SkillResult.SUCCESS;
                }
                case "set", "force" -> {
                    Optional<PhaseTransition> tr = engine.forceBossPhase(id, targetPhase);
                    tr.ifPresent(t -> triggerTransitionSkill(data, entity, t));
                    return SkillResult.SUCCESS;
                }
                default -> {
                    Entity bukkit = entity.getBukkitEntity();
                    if (!(bukkit instanceof LivingEntity living)) return SkillResult.INVALID_TARGET;
                    var attr = living.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                    double max = attr != null ? attr.getValue() : 20.0;
                    double pct = max > 0 ? (living.getHealth() / max) * 100.0 : 0.0;
                    Optional<PhaseTransition> tr = engine.evaluateBossPhase(id, pct);
                    tr.ifPresent(t -> triggerTransitionSkill(data, entity, t));
                    return SkillResult.SUCCESS;
                }
            }
        }

        private void triggerTransitionSkill(SkillMetadata data, AbstractEntity entity, PhaseTransition transition) {
            if (transition.transitionSkill() != null && !transition.transitionSkill().isBlank() && engine.skillService != null) {
                engine.skillService.invokeSkill(
                        transition.transitionSkill(),
                        data,
                        entity,
                        entity.getLocation(),
                        Map.of("previous_phase", transition.previousPhase(), "current_phase", transition.newPhase()),
                        true,
                        null
                );
            }
        }
    }
}
