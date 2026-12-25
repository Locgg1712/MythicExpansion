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
            double minElapsedSeconds,
            String transitionSkill
    ) {
        public BossPhaseDefinition(String id, double maxHealthPercent, String transitionSkill) {
            this(id, maxHealthPercent, 0.0, transitionSkill);
        }
    }

    public record PhaseTransition(
            String previousPhase,
            String newPhase,
            String transitionSkill
    ) {}

    private static final class BossState {
        final List<BossPhaseDefinition> phases; // sorted descending by maxHealthPercent, ascending by minElapsedSeconds
        String currentPhaseId;
        final long configuredAtMillis;
        long enteredAtMillis;

        BossState(List<BossPhaseDefinition> phases, long nowMillis) {
            this.phases = phases;
            this.currentPhaseId = phases.isEmpty() ? "none" : phases.get(0).id();
            this.configuredAtMillis = nowMillis;
            this.enteredAtMillis = nowMillis;
        }
    }

    private final Plugin plugin;
    private volatile PluginConfig config;
    private final TargeterConditionEvaluator evaluator;
    private final MetaSkillParameterService skillService;
    private final java.util.function.LongSupplier clockMillis;
    private final Map<UUID, BossState> bossStates = new ConcurrentHashMap<>();
    private final Map<UUID, Map<UUID, Double>> threatTables = new ConcurrentHashMap<>();

    public AiAndBossEngine(
            Plugin plugin,
            PluginConfig config,
            TargeterConditionEvaluator evaluator,
            MetaSkillParameterService skillService
    ) {
        this(plugin, config, evaluator, skillService, System::currentTimeMillis);
    }

    public AiAndBossEngine(
            Plugin plugin,
            PluginConfig config,
            TargeterConditionEvaluator evaluator,
            MetaSkillParameterService skillService,
            java.util.function.LongSupplier clockMillis
    ) {
        this.plugin = plugin;
        this.config = config;
        this.evaluator = evaluator;
        this.skillService = skillService;
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
    }

    public void reload(PluginConfig newConfig) {
        this.config = newConfig;
    }

    public void clearEntity(UUID entityId) {
        if (entityId != null) {
            bossStates.remove(entityId);
            threatTables.remove(entityId);
            for (Map<UUID, Double> table : threatTables.values()) {
                table.remove(entityId);
            }
        }
    }

    public void clearAll() {
        bossStates.clear();
        threatTables.clear();
    }

    public void configureBossPhases(UUID entityId, List<BossPhaseDefinition> definitions) {
        if (entityId == null || definitions == null || definitions.isEmpty()) return;
        List<BossPhaseDefinition> sorted = new ArrayList<>(definitions);
        sorted.sort(Comparator.comparingDouble(BossPhaseDefinition::maxHealthPercent).reversed()
                .thenComparingDouble(BossPhaseDefinition::minElapsedSeconds));
        bossStates.put(entityId, new BossState(List.copyOf(sorted), clockMillis.getAsLong()));
    }

    public Optional<PhaseTransition> evaluateBossPhase(UUID entityId, double healthPercent) {
        BossState state = bossStates.get(entityId);
        if (state == null || state.phases.isEmpty()) {
            return Optional.empty();
        }
        long now = clockMillis.getAsLong();
        double elapsedSeconds = Math.max(0.0, (now - state.configuredAtMillis) / 1000.0);

        BossPhaseDefinition matched = state.phases.get(0);
        for (BossPhaseDefinition def : state.phases) {
            boolean hpTrigger = def.maxHealthPercent() >= 0.0 && healthPercent <= def.maxHealthPercent();
            boolean timeTrigger = def.minElapsedSeconds() > 0.0 && elapsedSeconds >= def.minElapsedSeconds();
            if (hpTrigger || timeTrigger) {
                matched = def;
            }
        }
        if (!matched.id().equals(state.currentPhaseId)) {
            String prev = state.currentPhaseId;
            state.currentPhaseId = matched.id();
            state.enteredAtMillis = now;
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
                state.enteredAtMillis = clockMillis.getAsLong();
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

    public double getPhaseElapsedSeconds(UUID entityId) {
        if (entityId == null) return 0.0;
        BossState state = bossStates.get(entityId);
        return state == null ? 0.0 : Math.max(0.0, (clockMillis.getAsLong() - state.enteredAtMillis) / 1000.0);
    }

    // --- Boss Threat Table ---

    public double addThreat(UUID bossId, UUID sourceId, double delta) {
        if (bossId == null || sourceId == null || !Double.isFinite(delta)) return 0.0;
        Map<UUID, Double> table = threatTables.computeIfAbsent(bossId, k -> new ConcurrentHashMap<>());
        double next = Math.max(0.0, table.getOrDefault(sourceId, 0.0) + delta);
        if (next <= 0.0) {
            table.remove(sourceId);
        } else {
            table.put(sourceId, next);
        }
        return next;
    }

    public void setThreat(UUID bossId, UUID sourceId, double value) {
        if (bossId == null || sourceId == null || !Double.isFinite(value)) return;
        Map<UUID, Double> table = threatTables.computeIfAbsent(bossId, k -> new ConcurrentHashMap<>());
        if (value <= 0.0) {
            table.remove(sourceId);
        } else {
            table.put(sourceId, value);
        }
    }

    public double getThreat(UUID bossId, UUID sourceId) {
        if (bossId == null || sourceId == null) return 0.0;
        Map<UUID, Double> table = threatTables.get(bossId);
        return table != null ? table.getOrDefault(sourceId, 0.0) : 0.0;
    }

    public Optional<UUID> getTopThreat(UUID bossId) {
        if (bossId == null) return Optional.empty();
        Map<UUID, Double> table = threatTables.get(bossId);
        if (table == null || table.isEmpty()) return Optional.empty();
        return table.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey);
    }

    public double taunt(UUID bossId, UUID taunterId, double bonus) {
        if (bossId == null || taunterId == null) return 0.0;
        Map<UUID, Double> table = threatTables.computeIfAbsent(bossId, k -> new ConcurrentHashMap<>());
        double highest = table.values().stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        double targetVal = highest + Math.max(1.0, bonus);
        table.put(taunterId, targetVal);
        return targetVal;
    }

    public void clearThreat(UUID bossId) {
        if (bossId != null) {
            threatTables.remove(bossId);
        }
    }

    /**
     * Parses phase specifications supporting health thresholds ({@code phase2:60:Skill}),
     * time thresholds ({@code phase2:t=30:Skill}), or combined ({@code phase2:60@30:Skill}).
     */
    public static List<BossPhaseDefinition> parsePhasesSpec(String spec) {
        List<BossPhaseDefinition> list = new ArrayList<>();
        if (spec == null || spec.isBlank()) return list;
        for (String entry : spec.split(",")) {
            String[] parts = entry.trim().split(":");
            if (parts.length < 2) continue;
            String id = parts[0].trim();
            String triggerToken = parts[1].trim().toLowerCase(Locale.ROOT);
            String skill = parts.length >= 3 ? parts[2].trim() : "";
            double hpThreshold = -1.0;
            double timeThreshold = 0.0;
            try {
                if (triggerToken.startsWith("t=") || triggerToken.startsWith("time=")) {
                    timeThreshold = Math.max(0.0, Double.parseDouble(triggerToken.substring(triggerToken.indexOf('=') + 1).trim()));
                } else if (triggerToken.contains("@")) {
                    String[] both = triggerToken.split("@", 2);
                    hpThreshold = Double.parseDouble(both[0].trim());
                    timeThreshold = Math.max(0.0, Double.parseDouble(both[1].replace("t=", "").trim()));
                } else {
                    hpThreshold = Double.parseDouble(triggerToken);
                }
            } catch (NumberFormatException ex) {
                continue;
            }
            list.add(new BossPhaseDefinition(id, hpThreshold, timeThreshold, skill));
        }
        return list;
    }

    /**
     * Minecraft / Paper entity types that do not expose a standard Mob Pathfinder / Goal AI loop.
     */
    private static final Set<EntityType> UNSUPPORTED_AI_TYPES = Set.of(
            EntityType.SQUID,
            EntityType.GLOW_SQUID,
            EntityType.SLIME,
            EntityType.MAGMA_CUBE,
            EntityType.BAT,
            EntityType.PHANTOM,
            EntityType.ENDER_DRAGON,
            EntityType.GHAST,
            EntityType.VEX
    );

    /**
     * Checks whether the given {@link EntityType} supports standard Paper MobGoals / Pathfinder AI.
     */
    public static boolean isAiPathfinderSupported(EntityType entityType) {
        return entityType != null && !UNSUPPORTED_AI_TYPES.contains(entityType);
    }

    private void warnIfUnsupportedAi(Mob mob, String goalName) {
        if (mob != null && !isAiPathfinderSupported(mob.getType()) && plugin != null) {
            plugin.getLogger().warning("[AI] EntityType " + mob.getType()
                    + " does not support standard Paper Pathfinder AI; goal '" + goalName + "' may have no effect.");
        }
    }

    public void attachDoNothing(Mob mob, int priority, int durationTicks, ConditionExpressionParser.ConditionNode cond, EnumSet<GoalType> types) {
        warnIfUnsupportedAi(mob, "doNothing");
        DoNothingGoal goal = new DoNothingGoal(plugin, mob, types, cond, evaluator, durationTicks);
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachFleeConditional(
            Mob mob, int priority, double range, double fleeDistance, double speed,
            ConditionExpressionParser.ConditionNode threatCond, ConditionExpressionParser.ConditionNode selfCond
    ) {
        warnIfUnsupportedAi(mob, "fleeConditional");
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
        warnIfUnsupportedAi(mob, "nearestConditionalTarget");
        double clampedRange = Math.min(range, config.getMaxAiDetectionRange());
        NearestConditionalTargetGoal goal = new NearestConditionalTargetGoal(
                plugin, mob, clampedRange, cond, mode, targetSwitch, ignoreSameFaction, blacklist, evaluator, config.getAiGoalTickInterval()
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachMoveTowardsConditional(
            Mob mob, int priority, double range, double stopDistance, double speed,
            ConditionExpressionParser.ConditionNode targetCond, ConditionExpressionParser.ConditionNode selfCond
    ) {
        warnIfUnsupportedAi(mob, "moveTowardsConditional");
        double clampedRange = Math.min(range, config.getMaxAiDetectionRange());
        MoveTowardsConditionalGoal goal = new MoveTowardsConditionalGoal(
                plugin, mob, clampedRange, stopDistance, speed, targetCond, selfCond, evaluator, config.getAiGoalTickInterval()
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachGoToLocationConditional(
            Mob mob, int priority, double x, double y, double z, boolean relative,
            double arrivalRadius, double speed, boolean stopOnArrival,
            ConditionExpressionParser.ConditionNode selfCond
    ) {
        warnIfUnsupportedAi(mob, "goToLocationConditional");
        GoToLocationConditionalGoal goal = new GoToLocationConditionalGoal(
                plugin, mob, x, y, z, relative, arrivalRadius, speed, stopOnArrival, selfCond, evaluator,
                resolveGoalTickInterval(mob)
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachMeleeAttackConditional(
            Mob mob, int priority, double range, double speed, double reach, int attackIntervalTicks,
            ConditionExpressionParser.ConditionNode targetCond, ConditionExpressionParser.ConditionNode selfCond
    ) {
        warnIfUnsupportedAi(mob, "meleeAttackConditional");
        double clampedRange = Math.min(range, config.getMaxAiDetectionRange());
        MeleeAttackConditionalGoal goal = new MeleeAttackConditionalGoal(
                plugin, mob, clampedRange, speed, reach, attackIntervalTicks, targetCond, selfCond, evaluator,
                resolveGoalTickInterval(mob)
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachRangedAttackConditional(
            Mob mob, int priority, RangedAttackConditionalGoal.RangedStyle style,
            double minRange, double maxRange, double speed, int attackIntervalTicks, int chargeTicks,
            ConditionExpressionParser.ConditionNode targetCond, ConditionExpressionParser.ConditionNode selfCond
    ) {
        warnIfUnsupportedAi(mob, style.goalKeyName());
        double clampedMax = Math.min(maxRange, config.getMaxAiDetectionRange());
        RangedAttackConditionalGoal goal = new RangedAttackConditionalGoal(
                plugin, mob, style, minRange, clampedMax, speed, attackIntervalTicks, chargeTicks,
                targetCond, selfCond, evaluator, resolveGoalTickInterval(mob)
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    public void attachMoveWithinConditional(
            Mob mob, int priority, double range, double minDistance, double maxDistance, double speed,
            ConditionExpressionParser.ConditionNode targetCond, ConditionExpressionParser.ConditionNode selfCond
    ) {
        warnIfUnsupportedAi(mob, "moveWithinConditional");
        double clampedRange = Math.min(range, config.getMaxAiDetectionRange());
        MoveWithinConditionalGoal goal = new MoveWithinConditionalGoal(
                plugin, mob, clampedRange, minDistance, maxDistance, speed, targetCond, selfCond, evaluator,
                resolveGoalTickInterval(mob)
        );
        Bukkit.getMobGoals().removeGoal(mob, goal.getKey());
        Bukkit.getMobGoals().addGoal(mob, priority, goal);
    }

    private int resolveGoalTickInterval(Mob mob) {
        return AdaptiveAiThrottle.defaults().resolveInterval(mob, config.getAiGoalTickInterval());
    }

    /**
     * Mechanic ({@code mxAiGoal}, {@code mxDoNothing}, {@code mxFleeIf}, {@code mxMoveIf},
     * {@code mxNearestIf}, {@code mxGoToIf}, {@code mxMeleeIf}, {@code mxArrowIf},
     * {@code mxBowIf}, {@code mxCrossbowIf}, {@code mxMoveWithinIf}) attaching Paper AI goals.
     */
    public static final class MxAiGoalMechanic implements ITargetedEntitySkill, INoTargetSkill {

        private final AiAndBossEngine engine;
        private final String goalType;
        private final int priority;
        private final int durationTicks;
        private final double range;
        private final double minRange;
        private final double fleeDistance;
        private final double stopDistance;
        private final double speed;
        private final double reach;
        private final int attackInterval;
        private final int chargeTicks;
        private final double destX;
        private final double destY;
        private final double destZ;
        private final boolean relative;
        private final double arrivalRadius;
        private final boolean stopOnArrival;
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
            this.range = config.getDouble(new String[]{"range", "maxRange", "maxDistance", "radius", "r"}, 16.0);
            this.minRange = config.getDouble(new String[]{"minRange", "minDistance", "min"}, 4.0);
            this.fleeDistance = config.getDouble(new String[]{"distance", "fleeDistance", "fd"}, 10.0);
            this.stopDistance = config.getDouble(new String[]{"stopDistance", "sd"}, 2.5);
            this.speed = config.getDouble(new String[]{"speed", "s"}, 1.2);
            this.reach = config.getDouble(new String[]{"reach", "attackReach"}, 2.5);
            this.attackInterval = config.getInteger(new String[]{"attackInterval", "interval", "cooldown"}, 20);
            this.chargeTicks = config.getInteger(new String[]{"chargeTicks", "charge"}, 0);
            this.destX = config.getDouble(new String[]{"x"}, 0.0);
            this.destY = config.getDouble(new String[]{"y"}, 0.0);
            this.destZ = config.getDouble(new String[]{"z"}, 0.0);
            this.relative = config.getBoolean(new String[]{"relative", "rel"}, false);
            this.arrivalRadius = config.getDouble(new String[]{"arrivalRadius", "arrival", "radius", "r"}, 1.5);
            this.stopOnArrival = config.getBoolean(new String[]{"stopOnArrival", "once"}, true);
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
                case "movetowardsconditional", "moveif" ->
                        engine.attachMoveTowardsConditional(mob, priority, range, stopDistance, speed, conditions, selfConditions);
                case "nearestconditionaltarget", "nearestif" ->
                        engine.attachNearestConditionalTarget(mob, priority, range, conditions, priorityMode, targetSwitch, ignoreSameFaction, blacklist);
                case "gotolocationconditional", "gotoif", "mxgotoif" ->
                        engine.attachGoToLocationConditional(mob, priority, destX, destY, destZ, relative, arrivalRadius, speed, stopOnArrival,
                                selfConditions != null ? selfConditions : conditions);
                case "meleeattackconditional", "meleeif", "mxmeleeif" ->
                        engine.attachMeleeAttackConditional(mob, priority, range, speed, reach, attackInterval, conditions, selfConditions);
                case "arrowattackconditional", "arrowif", "mxarrowif" ->
                        engine.attachRangedAttackConditional(mob, priority, RangedAttackConditionalGoal.RangedStyle.ARROW,
                                minRange, range, speed, attackInterval, chargeTicks, conditions, selfConditions);
                case "bowattackconditional", "bowif", "mxbowif" ->
                        engine.attachRangedAttackConditional(mob, priority, RangedAttackConditionalGoal.RangedStyle.BOW,
                                minRange, range, speed, attackInterval, chargeTicks > 0 ? chargeTicks : 10, conditions, selfConditions);
                case "crossbowattackconditional", "crossbowif", "mxcrossbowif" ->
                        engine.attachRangedAttackConditional(mob, priority, RangedAttackConditionalGoal.RangedStyle.CROSSBOW,
                                minRange, range, speed, attackInterval, chargeTicks > 0 ? chargeTicks : 15, conditions, selfConditions);
                case "movewithinconditional", "movewithinif", "mxmovewithinif" ->
                        engine.attachMoveWithinConditional(mob, priority, range, minRange, range, speed, conditions, selfConditions);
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

    /**
     * Mechanic ({@code mxBossThreat} / {@code mxThreat}) for adding, setting, clearing, or taunting threat
     * on a boss entity's threat table and optionally refocusing the mob on the top-threat entity.
     */
    public static final class MxBossThreatMechanic implements ITargetedEntitySkill, INoTargetSkill {

        private final AiAndBossEngine engine;
        private final dev.mythicexpansion.modules.variable.VariableResolver variableResolver;
        private final String action;
        private final String amountExpr;
        private final boolean focusTop;

        public MxBossThreatMechanic(
                AiAndBossEngine engine,
                dev.mythicexpansion.modules.variable.VariableResolver variableResolver,
                MythicLineConfig config
        ) {
            this.engine = engine;
            this.variableResolver = variableResolver;
            this.action = config.getString(new String[]{"action", "mode", "a"}, "add").trim().toLowerCase(Locale.ROOT);
            this.amountExpr = config.getString(new String[]{"amount", "value", "v"}, "10");
            this.focusTop = config.getBoolean(new String[]{"focusTop", "focus", "retarget"}, true);
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return execute(data, null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return execute(data, target);
        }

        private SkillResult execute(SkillMetadata data, AbstractEntity target) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            if (caster == null) {
                return SkillResult.INVALID_TARGET;
            }
            UUID bossId = caster.getUniqueId();
            if (action.equals("clear") || action.equals("reset")) {
                engine.clearThreat(bossId);
                return SkillResult.SUCCESS;
            }
            if (target == null) {
                return SkillResult.INVALID_TARGET;
            }
            var ctx = dev.mythicexpansion.core.integration.MythicMobsContextBuilder.fromSkillMetadata(data, target);
            double amount = variableResolver != null
                    ? variableResolver.resolveDouble(amountExpr, ctx, 10.0)
                    : 10.0;
            UUID sourceId = target.getUniqueId();
            switch (action) {
                case "set" -> engine.setThreat(bossId, sourceId, amount);
                case "remove", "sub", "subtract" -> engine.addThreat(bossId, sourceId, -Math.abs(amount));
                case "taunt" -> engine.taunt(bossId, sourceId, Math.max(1.0, amount));
                default -> engine.addThreat(bossId, sourceId, amount);
            }
            if (focusTop && caster.getBukkitEntity() instanceof Mob mob) {
                engine.getTopThreat(bossId).ifPresent(topId -> {
                    Entity topEntity = Bukkit.getEntity(topId);
                    if (topEntity instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                        mob.setTarget(living);
                    }
                });
            }
            return SkillResult.SUCCESS;
        }
    }
}
