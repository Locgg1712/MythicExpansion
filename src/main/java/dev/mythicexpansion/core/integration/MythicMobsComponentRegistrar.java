package dev.mythicexpansion.core.integration;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.registry.CompatibilityLevel;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.core.registry.ImplementationStatus;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.aura.MxAuraMechanic;
import dev.mythicexpansion.modules.cinematic.MxCameraMechanic;
import dev.mythicexpansion.modules.damage.MxDamageMechanic;
import dev.mythicexpansion.modules.damage.MxOnDamagedMechanic;
import dev.mythicexpansion.modules.dialog.MxDialogMechanic;
import dev.mythicexpansion.modules.drop.MxMathDrop;
import dev.mythicexpansion.modules.menu.MxOpenMenuMechanic;
import dev.mythicexpansion.modules.pin.MxBlocksInPinRegionTargeter;
import dev.mythicexpansion.modules.pin.MxEntitiesNearPinTargeter;
import dev.mythicexpansion.modules.pin.MxPinMechanic;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.MissileEngine;
import dev.mythicexpansion.modules.projectile.MxBulletMechanic;
import dev.mythicexpansion.modules.projectile.MxProjectileMechanic;
import dev.mythicexpansion.modules.projectile.OrbitalEngine;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.skill.MxCapableCondition;
import dev.mythicexpansion.modules.skill.MxCommonMechanics;
import dev.mythicexpansion.modules.skill.MxExecMechanic;
import dev.mythicexpansion.modules.skill.MxExprCondition;
import dev.mythicexpansion.modules.skill.MxMathMechanic;
import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.skill.MxVarSkillMechanic;
import dev.mythicexpansion.modules.targeter.MxBoundTargeter;
import dev.mythicexpansion.modules.targeter.MxFilterTargeter;
import dev.mythicexpansion.modules.targeter.MxFilteredEntityTargeter;
import dev.mythicexpansion.modules.targeter.MxFilteredLocationTargeter;
import dev.mythicexpansion.modules.weapon.MxDashMechanic;
import dev.mythicexpansion.modules.weapon.MxFormMechanic;
import dev.mythicexpansion.modules.weapon.MxVfxMechanic;
import dev.mythicexpansion.modules.worldedit.MxWorldEditMechanics;
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent;
import io.lumine.mythic.bukkit.events.MythicDropLoadEvent;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.bukkit.events.MythicPlaceholdersLoadEvent;
import io.lumine.mythic.bukkit.events.MythicReloadedEvent;
import io.lumine.mythic.bukkit.events.MythicTargeterLoadEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.Locale;

/**
 * Registers all MythicExpansion mechanics, conditions, targeters, drops, and placeholders
 * using official MythicMobs 5.14.0 extension load events without overriding built-in components.
 */
public final class MythicMobsComponentRegistrar implements Listener {

    private static final List<String> PAPER_PLATFORM = List.of("paper");

    private final MythicExpansionPlugin plugin;

    public MythicMobsComponentRegistrar(MythicExpansionPlugin plugin) {
        this.plugin = plugin;
    }

    public void populateDescriptors(ComponentRegistry registry) {
        registry.clear();
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxSkill", List.of("mxMetaSkill"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Dynamic MetaSkill invocation with isolated parameters, defaults, inheritance, and origin=@targeter",
                "Uses mxSkill to avoid colliding with built-in MythicMobs skill mechanic",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("ParameterScopeAndOriginTest", "TargeterOriginAndBoundTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxMath", List.of("mxExprVar"),
                "math-engine", CompatibilityLevel.FULL,
                "Evaluates mathematical expressions safely with AST cache and op limits and stores typed results", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("ExpressionEngineTest", "VariableResolverTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxOrigin", List.of("mxSetOrigin"),
                "origin-engine", CompatibilityLevel.HIGH,
                "Computes and sets custom skill execution origin including origin=@targeter, offsets, and direction", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("ParameterScopeAndOriginTest", "TargeterOriginAndBoundTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxDragonBreath", List.of(),
                "weapon-engine", CompatibilityLevel.HIGH,
                "Mounted cone attack with per-target block occlusion and visible flame fan", "",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("DragonConeTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxDamage", List.of("mxElementDamage"),
                "damage-engine", CompatibilityLevel.HIGH,
                "Elemental damage mechanic with math expressions, crits, ordered modifiers, resistances, and loop guard", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("DamageEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxOnDamaged", List.of("mxDamageModifier", "mxElementShield"),
                "damage-engine", CompatibilityLevel.HIGH,
                "Dynamic timed/charge-based damage modifier aura (resistances, ordered ADD/MULTIPLY/SET/MIN/MAX rules, immunities, absorption, cancel, onHitSkill)", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("DamageEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxProjectile", List.of("mxBounceProjectile"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "Bouncing, homing, piercing projectile with onBounceSkill, onHitBlockSkill, and hitConditions", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("BouncePhysicsAndChainTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxChainMissile", List.of("mxChain", "mxCmi"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "Multi-hop chain missile with radius, delay, falloff, cancelOnCasterDeath, start/tick/hit/end callbacks, and target filtering", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("BouncePhysicsAndChainTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxRaytrace", List.of(),
                "raytrace-engine", CompatibilityLevel.HIGH,
                "Directional raytrace with block/entity collisions, entity-vs-block priority, width, penetration, and callbacks", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("RaytraceEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxRaytraceTo", List.of(),
                "raytrace-engine", CompatibilityLevel.HIGH,
                "Targeted raytrace toward an entity or location", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("RaytraceEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxPasteSchematic", List.of("mxFawePaste", "mxWePaste"),
                "worldedit-integration", CompatibilityLevel.PARTIAL,
                "Optional WorldEdit/FAWE schematic pasting with abuse limits",
                "Requires WorldEdit or FAWE at runtime; degrades gracefully when absent",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.PARTIAL,
                List.of("RaytraceEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxWeReplace", List.of("mxWorldEditReplace"),
                "worldedit-integration", CompatibilityLevel.PARTIAL,
                "Optional WorldEdit/FAWE cuboid block replacement with negated masks and volume limits",
                "Requires WorldEdit or FAWE at runtime; degrades gracefully when absent",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.PARTIAL,
                List.of("MythicMobsIntegrationContractTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxAiGoal", List.of("mxDoNothing", "mxFleeIf", "mxNearestIf"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Paper MobGoals custom AI (doNothing, fleeConditional, nearestConditionalTarget)",
                "Zero-NMS implementation using Paper MobGoals API; cleans up on death and despawn",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AiConditionAndBossPhaseTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxBossPhase", List.of("mxPhase"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Boss phase state machine with health & time thresholds and transition skills",
                "MythicExpansion product roadmap extension",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AiConditionAndBossPhaseTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxBossThreat", List.of("mxThreat"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Boss threat table manipulation (add, set, remove, taunt, clear) with top-threat targeting",
                "MythicExpansion product roadmap extension",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AiConditionAndBossPhaseTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxDash", List.of("mxLeap"),
                "weapon-engine", CompatibilityLevel.FULL,
                "Directional dash, backdash, and aerial leap mechanic with math expression velocity and fall reset",
                "Player RPG class weapon mobility extension",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("WeaponEngineAndDashTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxForm", List.of("mxSwitchForm", "mxStance"),
                "weapon-engine", CompatibilityLevel.HIGH,
                "Multi-form weapon stance switcher with automatic item_model / ItemsAdder visual swapping and HUD notification",
                "Player RPG class weapon twin-form extension",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("WeaponEngineAndDashTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxVfx", List.of("mxBetterModel", "mxModelVfx"),
                "bettermodel-integration", CompatibilityLevel.HIGH,
                "Spawns animated 3D BetterModel DummyTracker VFX with scaling, glow color, follow mode, and graceful particle fallback",
                "Requires BetterModel at runtime for 3D models; degrades gracefully to particles when absent",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("WeaponEngineAndDashTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxAura", List.of("mxTerminable", "mxChannel", "mxBuff"),
                "aura-engine", CompatibilityLevel.HIGH,
                "Terminable aura/channel/buff engine with duration, interval, maxStacks, charges, terminateConditions, onTerminateSkill, and cancel hooks",
                "Independent equivalent of MythicMobs 5.14.0 TerminableMechanic",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AuraOrbitalMissileTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxRemoveAura", List.of("mxEndAura"),
                "aura-engine", CompatibilityLevel.FULL,
                "Removes or terminates an active mxAura on an entity", "",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AuraOrbitalMissileTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxOrbital", List.of("mxOrbit"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "3D multi-point orbital projectile/VFX engine with stopConditions, hitConditions, and BetterModel VFX points",
                "Independent equivalent of MythicMobs 5.14.0 OrbitalMechanic stopConditions",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AuraOrbitalMissileTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxMissile", List.of("mxHomingMissile"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "Curving homing missile with smooth inertia steering, bounce, hitConditions, stopConditions, and blockConditions",
                "Independent equivalent of MythicMobs 5.14.0 MissileMechanic Premium parameters",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AuraOrbitalMissileTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxExec", List.of("mxRun", "mxDynamic"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Universal wrapper resolving $[...] math, vector/angle/boolean tokens, inline conditions, and origin=@targeter before executing built-in MythicMobs mechanics",
                "Bridges Premium inline math/origin/condition workflows onto MythicMobs Free",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("VectorExecAndConverterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxOpenMenu", List.of("mxCustomMenu", "mxMenu"),
                "menu-engine", CompatibilityLevel.HIGH,
                "Opens user-declared YAML custom menus with placeholders, inline view/click conditions, MythicSkill callbacks, and commands",
                "Independent equivalent of MythicMobs 5.13.1/5.14.0 OpenCustomMenuMechanic",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("CustomMenuAndDialogTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxDialog", List.of("mxShowDialog"),
                "dialog-engine", CompatibilityLevel.HIGH,
                "Displays native Paper/Minecraft 26.3 dialogs (NOTICE, CONFIRMATION, MULTI_ACTION) with inputs, buttons, callbacks, and chat fallback",
                "Independent equivalent of MythicMobs 5.13.1/5.14.0 ShowDialogMechanic",
                "5.14.0", true, "26.x", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("CustomMenuAndDialogTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.GUI_COMMAND, "mxCommandSkill", List.of("/mx cmdskill"),
                "command-engine", CompatibilityLevel.HIGH,
                "Registers custom slash commands from YAML bound directly to MythicMobs skills with permissions, cooldowns, params, and tab completion",
                "Independent equivalent of MythicMobs Premium CommandSkillExecutor",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("CommandSkillEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxVarSkill", List.of("mxMetaVarSkill"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Evaluates an expression/value, persists it into a scoped variable, and optionally triggers a callback skill",
                "Independent equivalent of MythicMobs Premium MetaVariableSkillMechanic",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V2ParityUpgradeTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxGoToIf", List.of("mxGoToLocationIf"),
                "ai-engine", CompatibilityLevel.HIGH,
                "5th zero-NMS Paper MobGoals goal navigating a mob to coordinates (absolute or relative) while conditions match",
                "Independent equivalent of MythicMobs 5.14.0 GoToLocationConditionalGoal",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V2ParityUpgradeTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxDamageHasTag", List.of("mxHasDamageTag"),
                "damage-engine", CompatibilityLevel.FULL,
                "Checks whether an entity's most recent MythicExpansion damage hit carried a specific damage tag",
                "Pairs with mxDamage tags / bonusDamage / bonusDamageModifiers",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V2ParityUpgradeTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxHasAura", List.of("mxAuraActive", "mxAuraStacks"),
                "aura-engine", CompatibilityLevel.FULL,
                "Checks whether an entity currently has an active mxAura with at least minStacks", "",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("AuraOrbitalMissileTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxCapable", List.of("mxPremium"),
                "skill-engine", CompatibilityLevel.HIGH,
                "Reports MythicExpansion module availability without altering MythicMobs licensing", "",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("MythicMobsIntegrationContractTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxExpr", List.of("mxMathCond"),
                "math-engine", CompatibilityLevel.FULL,
                "Evaluates mathematical comparison expressions", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("MythicMobsIntegrationContractTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.CONDITION, "mxForm", List.of("mxStance"),
                "weapon-engine", CompatibilityLevel.FULL,
                "Checks the active weapon form/stance stored for the caster or target", "",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("WeaponEngineAndDashTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxEntitiesInRadius", List.of("mxFiltered", "mxEIR"),
                "targeter-engine", CompatibilityLevel.HIGH,
                "Spatial entity targeter with inline AND/OR/NOT conditions and sorting", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("TargeterConditionEvaluatorTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxLocationsInRadius", List.of("mxLIR"),
                "targeter-engine", CompatibilityLevel.HIGH,
                "Spatial location targeter with inline location conditions", "",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("TargeterConditionEvaluatorTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxBound", List.of("mxBounds"),
                "targeter-engine", CompatibilityLevel.HIGH,
                "Geometric bounds entity targeter (cuboid/sphere/cylinder) with inclusive boundary checks, world guard, and inline conditions",
                "5.14.0 bound targeter parity",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("TargeterOriginAndBoundTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.DROP, "mxDrop", List.of("mxMathDrop", "mxItemDrop"),
                "drop-engine", CompatibilityLevel.HIGH,
                "Drop table item drop supporting dynamic math expressions and placeholders for amount and chance",
                "Covers P-007 & P-008 via official MythicDropLoadEvent / IItemDrop API",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("DropAmountEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.ITEM_PROCESSOR, "mxItemAttributes", List.of(),
                "item-engine", CompatibilityLevel.HIGH,
                "Dynamic math & placeholder resolution for MythicItem attributes via MythicMobItemGenerateEvent",
                "Covers P-005 & P-006 using official MythicMobItemGenerateEvent and Paper AttributeModifier API",
                "5.14.0", true, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("ItemAttributeEngineTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.GUI_COMMAND, "/mx", List.of("/mythicexpansion"),
                "gui-editor", CompatibilityLevel.HIGH,
                "Inventory GUI editor for MythicMobs, MythicItems, and MythicSpawners with validation and backed-up YAML persistence",
                "Product roadmap feature (clearly distinguished from MythicMobs 5.14.0 Premium core)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("SafeYamlPersistenceTest")
        ));
        // v3.0.0 clean-room parity descriptors (T-01..T-14)
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxMeleeIf", List.of("mxMeleeAttackIf", "mxMeleeAttackConditional"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Conditional melee attack AI goal using Paper Mob.attack/swingMainHand with reach and attack interval controls",
                "v3.0.0 clean-room parity (T-01)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxArrowIf", List.of("mxArrowAttackIf", "mxArrowAttackConditional"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Conditional arrow ranged attack AI goal using Paper RangedEntity API",
                "v3.0.0 clean-room parity (T-01)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxBowIf", List.of("mxBowAttackIf", "mxBowAttackConditional"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Conditional bow ranged attack AI goal with charge ticks",
                "v3.0.0 clean-room parity (T-01)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxCrossbowIf", List.of("mxCrossbowAttackIf", "mxCrossbowAttackConditional"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Conditional crossbow ranged attack AI goal with charge ticks",
                "v3.0.0 clean-room parity (T-01)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxMoveWithinIf", List.of("mxMoveWithinConditional"),
                "ai-engine", CompatibilityLevel.HIGH,
                "Conditional distance-band AI goal (approach/retreat/hold)",
                "v3.0.0 clean-room parity (T-01)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxHeal", List.of("mxMathHeal"),
                "common-mechanics", CompatibilityLevel.FULL,
                "Math/placeholder-aware heal mechanic with clamping and overheal option",
                "v3.0.0 clean-room parity (T-05)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxPotion", List.of("mxMathPotion"),
                "common-mechanics", CompatibilityLevel.FULL,
                "Math/placeholder-aware potion effect mechanic",
                "v3.0.0 clean-room parity (T-05)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxParticle", List.of("mxMathParticle"),
                "common-mechanics", CompatibilityLevel.FULL,
                "Math/placeholder-aware particle spawning mechanic",
                "v3.0.0 clean-room parity (T-05)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxSound", List.of("mxMathSound"),
                "common-mechanics", CompatibilityLevel.FULL,
                "Math/placeholder-aware sound playback mechanic",
                "v3.0.0 clean-room parity (T-05)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxTeleport", List.of("mxMathTeleport"),
                "common-mechanics", CompatibilityLevel.FULL,
                "Math/placeholder-aware teleport mechanic with origin support",
                "v3.0.0 clean-room parity (T-05)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxVelocity", List.of("mxSetVelocity"),
                "common-mechanics", CompatibilityLevel.FULL,
                "Math/placeholder-aware velocity mechanic (SET/ADD/MULTIPLY with speed cap)",
                "v3.0.0 clean-room parity (T-05)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxBullet", List.of("mxDisplayBullet"),
                "projectile-engine", CompatibilityLevel.HIGH,
                "Physical 3D bullet backed by Paper ItemDisplay/TextDisplay entities and raycast stepping",
                "v3.0.0 clean-room parity (T-12)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3BulletCameraPinFoliaTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxCamera", List.of("mxCinematic"),
                "cinematic-engine", CompatibilityLevel.HIGH,
                "Camera cinematic path playback via SPECTATOR interpolation with safe GameMode/Location restore",
                "v3.0.0 clean-room parity (T-13)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3BulletCameraPinFoliaTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC, "mxPin", List.of("mxSetPin"),
                "pin-engine", CompatibilityLevel.FULL,
                "Persistent pinned location and region management backed by pins.yml",
                "v3.0.0 clean-room parity (T-14)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3BulletCameraPinFoliaTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxFilter", List.of("mxTargetFilter"),
                "targeter-engine", CompatibilityLevel.HIGH,
                "General-purpose targeter wrapper with inline conditions, fallback targeter, sudo context, sort, and limit",
                "v3.0.0 clean-room parity (T-03)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3AiAndTargeterTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxEntitiesNearPin", List.of("mxNearPin"),
                "pin-engine", CompatibilityLevel.FULL,
                "Selects entities near a persistent pinned location",
                "v3.0.0 clean-room parity (T-14)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3BulletCameraPinFoliaTest")
        ));
        registry.register(new ComponentDescriptor(
                ComponentDescriptor.ComponentType.TARGETER, "mxBlocksInPinRegion", List.of("mxPinRegionBlocks"),
                "pin-engine", CompatibilityLevel.FULL,
                "Selects block locations inside a persistent pinned region with stride and limit cap",
                "v3.0.0 clean-room parity (T-14)",
                "5.14.0", false, "1.21.1", "26.x", PAPER_PLATFORM, ImplementationStatus.IMPLEMENTED,
                List.of("V3BulletCameraPinFoliaTest")
        ));
    }

    @EventHandler
    public void onMechanicLoad(MythicMechanicLoadEvent event) {
        String name = event.getMechanicName().trim().toLowerCase(Locale.ROOT);
        var cfg = event.getConfig();
        switch (name) {
            case "mxskill", "mxmetaskill" ->
                    event.register(new MxSkillMechanic(plugin.getParameterService(), plugin.getVariableResolver(), cfg, plugin.getWeaponSkillEngine()));
            case "mxexec", "mxrun", "mxdynamic" ->
                    event.register(new MxExecMechanic(plugin.getVariableResolver(), plugin.getTargeterConditionEvaluator(), plugin.getPinEngine(), cfg));
            case "mxvarskill", "mxmetavarskill" ->
                    event.register(new MxVarSkillMechanic(plugin.getVariableResolver(), plugin.getVariableStore(), plugin.getParameterService(), cfg));
            case "mxopenmenu", "mxcustommenu", "mxmenu" ->
                    event.register(new MxOpenMenuMechanic(plugin.getCustomMenuEngine(), plugin.getVariableResolver(), cfg));
            case "mxdialog", "mxshowdialog" ->
                    event.register(new MxDialogMechanic(plugin.getDialogEngine(), plugin.getVariableResolver(), cfg));
            case "mxmath", "mxexprvar" ->
                    event.register(new MxMathMechanic(plugin.getVariableResolver(), plugin.getVariableStore(), cfg));
            case "mxorigin", "mxsetorigin" ->
                    event.register(new MxMathMechanic.MxOriginMechanic(plugin.getVariableResolver(), plugin.getPinEngine(), cfg));
            case "mxdamage", "mxelementdamage" ->
                    event.register(new MxDamageMechanic(plugin.getDamageEngine(), plugin.getVariableResolver(), plugin.getParameterService(), cfg));
            case "mxondamaged", "mxdamagemodifier", "mxelementshield" ->
                    event.register(new MxOnDamagedMechanic(
                            plugin.getDamageEngine(), plugin.getVariableResolver(), cfg));
            case "mxaura", "mxterminable", "mxchannel", "mxbuff" ->
                    event.register(new MxAuraMechanic(plugin.getAuraEngine(), cfg));
            case "mxremoveaura", "mxendaura" ->
                    event.register(new MxAuraMechanic.MxRemoveAuraMechanic(plugin.getAuraEngine(), cfg));
            case "mxprojectile", "mxbounceprojectile" ->
                    event.register(new MxProjectileMechanic(plugin.getProjectileEngine(), plugin.getVariableResolver(), cfg));
            case "mxbullet", "mxdisplaybullet" ->
                    event.register(new MxBulletMechanic(plugin.getBulletEngine(), cfg));
            case "mxcamera", "mxcinematic" ->
                    event.register(new MxCameraMechanic(plugin.getCinematicEngine(), cfg));
            case "mxpin", "mxsetpin" ->
                    event.register(new MxPinMechanic(plugin.getPinEngine(), cfg));
            case "mxorbital", "mxorbit" ->
                    event.register(new OrbitalEngine.MxOrbitalMechanic(plugin.getOrbitalEngine(), cfg));
            case "mxmissile", "mxhomingmissile" ->
                    event.register(new MissileEngine.MxMissileMechanic(plugin.getMissileEngine(), cfg));
            case "mxchainmissile", "mxchain", "mxcmi" ->
                    event.register(new ChainMissileEngine.MxChainMissileMechanic(plugin.getChainMissileEngine(), plugin.getVariableResolver(), cfg));
            case "mxdragonbreath" -> event.register(new dev.mythicexpansion.modules.weapon.MxDragonBreathMechanic(plugin, cfg));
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
            case "mxmoveif", "mxmovetowardsconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "moveTowardsConditional", cfg));
            case "mxgotoif", "mxgotolocationif", "mxgotolocationconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "goToLocationConditional", cfg));
            case "mxnearestif", "mxnearestconditionaltarget" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "nearestConditionalTarget", cfg));
            case "mxmeleeif", "mxmeleeattackif", "mxmeleeattackconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "meleeIf", cfg));
            case "mxarrowif", "mxarrowattackif", "mxarrowattackconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "arrowIf", cfg));
            case "mxbowif", "mxbowattackif", "mxbowattackconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "bowIf", cfg));
            case "mxcrossbowif", "mxcrossbowattackif", "mxcrossbowattackconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "crossbowIf", cfg));
            case "mxmovewithinif", "mxmovewithinconditional" ->
                    event.register(new AiAndBossEngine.MxAiGoalMechanic(plugin.getAiAndBossEngine(), "moveWithinIf", cfg));
            case "mxheal", "mxmathheal" ->
                    event.register(new MxCommonMechanics.MxHealMechanic(plugin.getVariableResolver(), cfg));
            case "mxpotion", "mxmathpotion" ->
                    event.register(new MxCommonMechanics.MxPotionMechanic(
                            plugin, plugin.getSchedulerAdapter(), plugin.getVariableResolver(), cfg));
            case "mxparticle", "mxmathparticle" ->
                    event.register(new MxCommonMechanics.MxParticleMechanic(plugin.getVariableResolver(), cfg));
            case "mxsound", "mxmathsound" ->
                    event.register(new MxCommonMechanics.MxSoundMechanic(plugin.getVariableResolver(), cfg, plugin.getLogger()));
            case "mxteleport", "mxmathteleport" ->
                    event.register(new MxCommonMechanics.MxTeleportMechanic(plugin.getVariableResolver(), cfg));
            case "mxvelocity", "mxsetvelocity" ->
                    event.register(new MxCommonMechanics.MxVelocityMechanic(plugin.getVariableResolver(), cfg));
            case "mxbossphase", "mxphase" ->
                    event.register(new AiAndBossEngine.MxBossPhaseMechanic(plugin.getAiAndBossEngine(), cfg));
            case "mxbossthreat", "mxthreat" ->
                    event.register(new AiAndBossEngine.MxBossThreatMechanic(plugin.getAiAndBossEngine(), plugin.getVariableResolver(), cfg));
            case "mxdash", "mxleap" ->
                    event.register(new MxDashMechanic(plugin.getVariableResolver(), cfg));
            case "mxform", "mxswitchform", "mxstance" ->
                    event.register(new MxFormMechanic(plugin.getWeaponRegistry(), plugin.getWeaponSkillEngine(), cfg));
            case "mxvfx", "mxbettermodel", "mxmodelvfx" ->
                    event.register(new MxVfxMechanic(plugin.getBetterModelBridge(), plugin.getVariableResolver(), cfg));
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
            case "mxform", "mxstance" ->
                    event.register(new MxFormMechanic.MxFormCondition(plugin.getWeaponSkillEngine(), cfg));
            case "mxhasaura", "mxauraactive", "mxaurastacks" ->
                    event.register(new MxAuraMechanic.MxHasAuraCondition(plugin.getAuraEngine(), cfg));
            case "mxdamagehastag", "mxhasdamagetag" ->
                    event.register(new MxDamageMechanic.MxDamageHasTagCondition(plugin.getDamageEngine(), cfg));
            default -> {}
        }
    }

    @EventHandler
    public void onTargeterLoad(MythicTargeterLoadEvent event) {
        String name = event.getTargeterName().trim().toLowerCase(Locale.ROOT);
        var cfg = event.getConfig();
        switch (name) {
            case "mxentitiesinradius", "mxfiltered", "mxeir" ->
                    event.register(new MxFilteredEntityTargeter(plugin, plugin.getSchedulerAdapter(), plugin.getTargeterConditionEvaluator(), plugin.getVariableResolver(), cfg));
            case "mxlocationsinradius", "mxlir" ->
                    event.register(new MxFilteredLocationTargeter(plugin.getTargeterConditionEvaluator(), plugin.getVariableResolver(), cfg));
            case "mxbound", "mxbounds" ->
                    event.register(new MxBoundTargeter(plugin, plugin.getSchedulerAdapter(), plugin.getTargeterConditionEvaluator(), plugin.getVariableResolver(), cfg));
            case "mxfilter", "mxtargetfilter" ->
                    event.register(new MxFilterTargeter(plugin, plugin.getSchedulerAdapter(), plugin.getTargeterConditionEvaluator(), plugin.getVariableResolver(), cfg));
            case "mxentitiesnearpin", "mxnearpin" ->
                    event.register(new MxEntitiesNearPinTargeter(plugin, plugin.getSchedulerAdapter(), plugin.getPinEngine(), plugin.getTargeterConditionEvaluator(), cfg));
            case "mxblocksinpinregion", "mxpinregionblocks" ->
                    event.register(new MxBlocksInPinRegionTargeter(plugin.getPinEngine(), cfg));
            default -> {}
        }
    }

    @EventHandler
    public void onDropLoad(MythicDropLoadEvent event) {
        String name = event.getDropName().trim().toLowerCase(Locale.ROOT);
        switch (name) {
            case "mxdrop", "mxmathdrop", "mxitemdrop" ->
                    event.register(new MxMathDrop(
                            plugin.getDropAmountEngine(),
                            plugin.getVariableResolver(),
                            event.getConfig(),
                            event.getArgument()
                    ));
            default -> {}
        }
    }

    @EventHandler
    public void onPlaceholdersLoad(MythicPlaceholdersLoadEvent event) {
        new MxPlaceholderRegistrar(
                plugin.getVariableResolver(),
                plugin.getAiAndBossEngine(),
                plugin.getDamageEngine(),
                plugin.getWeaponRegistry(),
                plugin.getWeaponSkillEngine(),
                plugin.getWeaponCooldownManager(),
                plugin.getAuraEngine()
        ).registerAll(event.getManager());
    }

    @EventHandler
    public void onMythicReloaded(MythicReloadedEvent event) {
        plugin.getItemAttributeEngine().clearCache();
        plugin.getLogger().info("Detected MythicMobs reload; MythicExpansion components remain synchronized.");
    }
}
