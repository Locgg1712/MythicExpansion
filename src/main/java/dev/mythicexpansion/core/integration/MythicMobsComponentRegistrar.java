package dev.mythicexpansion.core.integration;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.registry.CompatibilityLevel;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.damage.MxDamageMechanic;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.MxProjectileMechanic;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.skill.MxCapableCondition;
import dev.mythicexpansion.modules.skill.MxExprCondition;
import dev.mythicexpansion.modules.skill.MxMathMechanic;
import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.targeter.MxFilteredEntityTargeter;
import dev.mythicexpansion.modules.targeter.MxFilteredLocationTargeter;
import dev.mythicexpansion.modules.worldedit.MxWorldEditMechanics;
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.bukkit.events.MythicPlaceholdersLoadEvent;
import io.lumine.mythic.bukkit.events.MythicReloadedEvent;
import io.lumine.mythic.bukkit.events.MythicTargeterLoadEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.Locale;

/**
 * Registers all MythicExpansion mechanics, conditions, targeters, and placeholders
 * using official MythicMobs extension load events without overriding built-in components.
 */
public final class MythicMobsComponentRegistrar implements Listener {

    private final MythicExpansionPlugin plugin;

    public MythicMobsComponentRegistrar(MythicExpansionPlugin plugin) {
        this.plugin = plugin;
    }

    public void populateDescriptors(ComponentRegistry registry) {
        registry.clear();
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxSkill", List.of("mxMetaSkill"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Dynamic MetaSkill invocation with isolated parameters and custom origin",
                "Uses mxSkill to avoid colliding with built-in MythicMobs skill mechanic"
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxMath", List.of("mxExprVar"),
                "math-engine", CompatibilityLevel.FULL,
                "Evaluates mathematical expressions and stores typed results", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxOrigin", List.of("mxSetOrigin"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Computes and sets custom skill execution origin", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxDamage", List.of("mxElementDamage"),
                "damage-engine", CompatibilityLevel.HIGH,
                "Elemental damage mechanic with math expressions, crits, resistances, and loop guard", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxOnDamaged", List.of("mxDamageModifier", "mxElementShield"),
                "damage-engine", CompatibilityLevel.HIGH,
                "Dynamic timed/charge-based damage modifier aura (resistances, immunities, absorption, cancel, onHitSkill)", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxProjectile", List.of("mxBounceProjectile"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "Bouncing, homing, piercing projectile with onBounceSkill, onHitBlockSkill, and hitConditions", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxChainMissile", List.of("mxChain"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "Multi-hop chain missile with radius, delay, falloff, start/end callbacks, and target filtering", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxRaytrace", List.of(),
                "raytrace-engine", CompatibilityLevel.HIGH,
                "Directional raytrace with block/entity collisions, width, penetration, and callbacks", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxRaytraceTo", List.of(),
                "raytrace-engine", CompatibilityLevel.HIGH,
                "Targeted raytrace toward an entity or location", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxPasteSchematic", List.of("mxFawePaste", "mxWePaste"),
                "worldedit-integration", CompatibilityLevel.PARTIAL,
                "Optional WorldEdit/FAWE schematic pasting with abuse limits",
                "Requires WorldEdit or FAWE at runtime; degrades gracefully when absent"
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxWeReplace", List.of("mxWorldEditReplace"),
                "worldedit-integration", CompatibilityLevel.PARTIAL,
                "Optional WorldEdit/FAWE cuboid block replacement with negated masks and volume limits",
                "Requires WorldEdit or FAWE at runtime; degrades gracefully when absent"
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxAiGoal", List.of("mxDoNothing", "mxFleeIf", "mxNearestIf"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Paper MobGoals custom AI (doNothing, fleeConditional, nearestConditionalTarget)",
                "Zero-NMS implementation using Paper MobGoals API"
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxBossPhase", List.of("mxPhase"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Boss phase state machine with health & time thresholds and transition skills", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxBossThreat", List.of("mxThreat"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Boss threat table manipulation (add, set, remove, taunt, clear) with top-threat targeting", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxCapable", List.of("mxPremium"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Reports MythicExpansion module availability without altering MythicMobs licensing", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxExpr", List.of("mxMathCond"),
                "math-engine", CompatibilityLevel.FULL,
                "Evaluates mathematical comparison expressions", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxEntitiesInRadius", List.of("mxFiltered", "mxEIR"),
                "targeter-engine", CompatibilityLevel.HIGH,
                "Spatial entity targeter with inline AND/OR/NOT conditions and sorting", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxLocationsInRadius", List.of("mxLIR"),
                "targeter-engine", CompatibilityLevel.HIGH,
                "Spatial location targeter with inline location conditions", ""
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.GUI_COMMAND, "/mx", List.of("/mythicexpansion"),
                "gui-editor", CompatibilityLevel.HIGH,
                "Inventory GUI editor for MythicMobs & MythicItems with async backed-up YAML persistence", ""
        ));
    }

    @EventHandler
    public void onMechanicLoad(MythicMechanicLoadEvent event) {
        String name = event.getMechanicName().trim().toLowerCase(Locale.ROOT);
        var cfg = event.getConfig();
        switch (name) {
            case "mxskill", "mxmetaskill" ->
                    event.register(new MxSkillMechanic(plugin.getParameterService(), plugin.getVariableResolver(), cfg));
            case "mxmath", "mxexprvar" ->
                    event.register(new MxMathMechanic(plugin.getVariableResolver(), plugin.getVariableStore(), cfg));
            case "mxorigin", "mxsetorigin" ->
                    event.register(new MxMathMechanic.MxOriginMechanic(plugin.getVariableResolver(), cfg));
            case "mxdamage", "mxelementdamage" ->
                    event.register(new MxDamageMechanic(plugin.getDamageEngine(), plugin.getVariableResolver(), plugin.getParameterService(), cfg));
            case "mxondamaged", "mxdamagemodifier", "mxelementshield" ->
                    event.register(new dev.mythicexpansion.modules.damage.MxOnDamagedMechanic(
                            plugin.getDamageEngine(), plugin.getVariableResolver(), cfg));
            case "mxprojectile", "mxbounceprojectile" ->
                    event.register(new MxProjectileMechanic(plugin.getProjectileEngine(), plugin.getVariableResolver(), cfg));
            case "mxchainmissile", "mxchain" ->
                    event.register(new ChainMissileEngine.MxChainMissileMechanic(plugin.getChainMissileEngine(), plugin.getVariableResolver(), cfg));
            case "mxraytrace" ->
                    event.register(new RaytraceEngine.MxRaytraceMechanic(plugin.getRaytraceEngine(), plugin.getVariableResolver(), cfg, false));
            case "mxraytraceto" ->
                    event.register(new RaytraceEngine.MxRaytraceMechanic(plugin.getRaytraceEngine(), plugin.getVariableResolver(), cfg, true));
            case "mxpasteschematic", "mxfawepaste", "mxwepaste" ->
                    event.register(new MxWorldEditMechanics.MxPasteSchematicMechanic(
                            plugin.getWorldEditBridge(), plugin.getWorldEditLimiter(),
                            plugin.getVariableResolver(), plugin.getPluginConfig(), plugin.getLogger(), cfg));
            case "mxwereplace", "mxworldeditreplace" ->
                    event.register(new MxWorldEditMechanics.MxWorldEditReplaceMechanic(
                            plugin.getWorldEditBridge(), plugin.getWorldEditLimiter(),
                            plugin.getVariableResolver(), plugin.getPluginConfig(), plugin.getLogger(), cfg));
            case "mxaigoal" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), null, cfg));
            case "mxdonothing", "mxnothing" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "doNothing", cfg));
            case "mxfleeif", "mxfleeconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "fleeConditional", cfg));
            case "mxnearestif", "mxnearestconditionaltarget" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "nearestConditionalTarget", cfg));
            case "mxbossphase", "mxphase" ->
                    event.register(new AiAndBossEngine.MxBossPhaseMechanic(plugin.getAiAndBossEngine(), cfg));
            case "mxbossthreat", "mxthreat" ->
                    event.register(new AiAndBossEngine.MxBossThreatMechanic(plugin.getAiAndBossEngine(), plugin.getVariableResolver(), cfg));
            default -> {}
        }
    }

    @EventHandler
    public void onConditionLoad(MythicConditionLoadEvent event) {
        String name = event.getConditionName().trim().toLowerCase(Locale.ROOT);
        var cfg = event.getConfig();
        switch (name) {
            case "mxcapable", "mxpremium" ->
                    event.register(new MxCapableCondition(plugin.getComponentRegistry(), cfg));
            case "mxexpr", "mxmathcond" ->
                    event.register(new MxExprCondition(plugin.getVariableResolver(), cfg));
            default -> {}
        }
    }

    @EventHandler
    public void onTargeterLoad(MythicTargeterLoadEvent event) {
        String name = event.getTargeterName().trim().toLowerCase(Locale.ROOT);
        var cfg = event.getConfig();
        switch (name) {
            case "mxentitiesinradius", "mxfiltered", "mxeir" ->
                    event.register(new MxFilteredEntityTargeter(plugin.getTargeterConditionEvaluator(), plugin.getVariableResolver(), cfg));
            case "mxlocationsinradius", "mxlir" ->
                    event.register(new MxFilteredLocationTargeter(plugin.getTargeterConditionEvaluator(), plugin.getVariableResolver(), cfg));
            default -> {}
        }
    }

    @EventHandler
    public void onPlaceholdersLoad(MythicPlaceholdersLoadEvent event) {
        new MxPlaceholderRegistrar(plugin.getVariableResolver(), plugin.getAiAndBossEngine(), plugin.getDamageEngine())
                .registerAll(event.getManager());
    }

    @EventHandler
    public void onMythicReloaded(MythicReloadedEvent event) {
        plugin.getLogger().info("Detected MythicMobs reload; MythicExpansion components remain synchronized.");
    }
}
