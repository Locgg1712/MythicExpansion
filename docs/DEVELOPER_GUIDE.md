# MythicExpansion Developer Guide

## Architecture Overview
MythicExpansion is organized into modular packages under `dev.mythicexpansion`:
- `core.config` — Immutable, validated `PluginConfig` snapshot.
- `core.registry` — `ComponentRegistry` enforcing unique registration and preventing collisions with reserved official MythicMobs identifiers.
- `core.context` — Immutable lexical `ParameterScope` and geometric `OriginResolver`.
- `core.integration` — Bridges for MythicMobs (`MythicMobsContextBuilder`), optional `PlaceholderApiBridge`, and optional `WorldEditBridge`.
- `modules.math` — Recursive-descent `ExpressionEngine` with bounded LRU AST cache and division-by-zero protection.
- `modules.variable` — Scoped `VariableStore` and multi-pass `VariableResolver`.
- `modules.skill` — `MetaSkillParameterService`, `MxSkillMechanic`, `MxMathMechanic`, `MxOriginMechanic`, `MxCapableCondition`, `MxExprCondition`, `MxPlaceholderRegistrar`.
- `modules.targeter` — Boolean `ConditionExpressionParser`, `TargeterConditionEvaluator`, `MxFilteredEntityTargeter`, `MxFilteredLocationTargeter`.
- `modules.damage` — `DamageEngine`, `DamageElement`, `DamageModifierProfile`, `DamageEventGuard`, `MxDamageMechanic`, `MythicDamageListener`.
- `modules.scaling` — `ScalingEngine` and `MobScalingListener`.
- `modules.projectile` — `BouncePhysics`, `ProjectileEngine`, `MxProjectileMechanic`, `ChainMissileEngine`, `MxChainMissileMechanic`.
- `modules.raytrace` — `RaytraceEngine`, `MxRaytraceMechanic`, `MxRaytraceToMechanic`.
- `modules.worldedit` — `WorldEditOperationLimiter`, `MxPasteSchematicMechanic`, `MxWorldEditReplaceMechanic`.
- `modules.ai` — Paper `MobGoals` custom goals (`DoNothingGoal`, `FleeConditionalGoal`, `NearestConditionalTargetGoal`), `AiGoalManager`, and `BossPhaseController`.
- `modules.gui` — `/mx` command, inventory views, confirmation flows, and `SafeYamlPersistence`.

## Extending Targeter Conditions
Other plugins can register custom entity or location predicates on `TargeterConditionEvaluator`:
```java
MythicExpansionPlugin plugin = (MythicExpansionPlugin) Bukkit.getPluginManager().getPlugin("MythicExpansion");
plugin.getTargeterConditionEvaluator().registerEntityPredicate("hasGuild", (ctx, arg) -> {
    return myGuildService.isInGuild(ctx.entity().getUniqueId(), arg);
});
```

## Building from Source
```bash
./gradlew build
```
- Requires JDK 25 (Paper 26.3 API bytecode target).
- Produces `build/libs/MythicExpansion-1.0.0.jar` and runs the full JUnit 5 test suite.
