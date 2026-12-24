# MythicExpansion Compatibility Matrix & 5.14.0 Parity Audit

## 1. Verified Target Environment (Baseline: MythicMobs 5.14.0 Stable)

| Component | Verified Version | Repository / Source | Verification Method |
| --- | --- | --- | --- |
| Minecraft / Paper API | `26.3.build.277-stable` | `https://repo.papermc.io/repository/maven-public/` | Live Maven metadata + Gradle compile & test |
| MythicMobs Free API (Baseline) | `5.14.0` (`io.lumine:Mythic-Dist:5.14.0`) | `https://mvn.lumine.io/repository/maven-public/` | Live Maven metadata + `javap` API inspection + Gradle compile & test |
| MythicMobs Dev Reference | `5.14.1-SNAPSHOT` (non-baseline) | Experimental reference only | Not included in stable compatibility commitments |
| Java Toolchain | OpenJDK `25` (`25.0.5.1`) | Paper 26.3 requires JVM 25 | Compiled & tested on OpenJDK 25 |
| Build System | Gradle `9.2.1` (Wrapper) | Official Gradle distribution | Verified `./gradlew build test` |
| WorldEdit (optional) | `7.4.6` (`com.sk89q.worldedit:worldedit-bukkit:7.4.6`) | `https://maven.enginehub.org/repo/` | Optional `compileOnly`, runtime detection + graceful degradation |
| FastAsyncWorldEdit (optional) | Compatible via WorldEdit 7 API | Runtime detection (`FastAsyncWorldEdit` plugin) | Optional async dispatch + graceful degradation |
| PlaceholderAPI (optional) | `2.11.6+` (`me.clip:placeholderapi`) | `https://repo.helpch.at/releases/` | Optional `compileOnly`, runtime detection + graceful degradation |

> **Compatibility Rules:** MythicExpansion **never** modifies MythicMobs JARs, **never** bypasses license or Premium checks, **never** calls private internals to spoof Premium, and **never** calls unsafe Bukkit APIs from async threads. All components register cleanly via official MythicMobs 5.14.0 events (`MythicMechanicLoadEvent`, `MythicConditionLoadEvent`, `MythicTargeterLoadEvent`, `MythicDropLoadEvent`, `MythicPlaceholdersLoadEvent`, `MythicMobItemGenerateEvent`, `MythicMobSpawnEvent`, `MythicMobDespawnEvent`, `MythicDamageEvent`) under `mx*` canonical identifiers.

---

## 2. Premium Feature Parity Matrix Audit (P-001 to P-021)

Status taxonomy (Section 1.2 of `MythicExpansion_Premium_Parity_Gap_Analysis.md`):
- `IMPLEMENTED` — Source code, registration, runtime handling, and automated tests verified.
- `PARTIAL` — Core behavior exists, but depends on optional plugins or covers a documented subset.
- `DOCUMENTED_ONLY` — Specification only; not yet implemented.
- `MISSING` — Not designed or implemented.
- `NOT_APPLICABLE` — Explicitly outside MythicExpansion's extension scope.

| ID | Premium Feature | MythicExpansion Component(s) | Audit Status | Compat Level | Automated Tests | Known Differences / Notes |
| --- | --- | --- | --- | --- | --- | --- |
| **P-001** | Math in Mob Attributes | `ScalingEngine`, `MobScalingListener`, `config.yml` `scaling.*` | `IMPLEMENTED` | **HIGH** | `ScalingEngineTest` | Evaluates health/damage equations on `MythicMobSpawnEvent` with `base`/`v`, `level`/`l`, `power`, `health`, `damage`, `armor`, min/max clamping |
| **P-002** | Placeholder in Mob Attributes | `VariableResolver`, `MythicMobsContextBuilder`, `ScalingEngine` | `IMPLEMENTED` | **HIGH** | `ScalingEngineTest`, `VariableResolverTest` | Resolves mob/caster context variables and math expressions safely on spawn |
| **P-003** | Math in Skills | `ExpressionEngine`, `AstNode`, `MxMathMechanic`, `<mx.math.*>` | `IMPLEMENTED` | **FULL** | `ExpressionEngineTest`, `MythicMobsIntegrationContractTest` | Whitelisted recursive-descent parser, bounded LRU AST cache, depth & operation-count limits, parse vs eval error distinction, div-by-zero fallback, 2-arg `round(x, d)` |
| **P-004** | Placeholder in Skills | `VariableResolver`, `MxPlaceholderRegistrar`, `PlaceholderApiBridge` | `IMPLEMENTED` | **FULL** | `VariableResolverTest` | Supports caster, target, trigger, skill, item, drop, global scopes, `<key\|default>`, `$[...]`, `<random.uuid>`, optional PlaceholderAPI |
| **P-005** | Math in Item Attributes | `ItemAttributeEngine`, `MythicItemGenerateListener` | `IMPLEMENTED` | **HIGH** | `ItemAttributeEngineTest` | Evaluates dynamic expressions in `Attributes.<Slot>.<Attr>` and `MythicExpansion.Attributes.<Slot>.<Attr>` on `MythicMobItemGenerateEvent` with Paper `AttributeModifier` |
| **P-006** | Placeholder in Item Attributes | `ItemAttributeEngine`, `MythicMobsContextBuilder.fromDropMetadata` | `IMPLEMENTED` | **HIGH** | `ItemAttributeEngineTest` | Resolves `<item.droplevel>` (and legacy `<item.level>`), `<drop.*>`, `<caster.*>`, `<trigger.*>` with finite bounds clamping |
| **P-007** | Math in Drop Table Amounts | `DropAmountEngine`, `MxMathDrop` (`mxDrop`, `mxMathDrop`) | `IMPLEMENTED` | **HIGH** | `DropAmountEngineTest` | Registered via `MythicDropLoadEvent` (`IItemDrop`); evaluates dynamic `amount` and `chance` expressions with safe `[min, max]` clamping |
| **P-008** | Placeholder in Drop Table Amounts | `DropAmountEngine`, `MxMathDrop`, `fromDropMetadata` | `IMPLEMENTED` | **HIGH** | `DropAmountEngineTest` | Resolves drop/caster/trigger placeholders in drop amount & chance expressions |
| **P-009** | Skill Parameters | `ParameterScope`, `MetaSkillParameterService`, `MxSkillMechanic` | `IMPLEMENTED` | **HIGH** | `ParameterScopeAndOriginTest` | Named params, callee `defaults="..."`, typed getters (`getInt`/`getDouble`/`getBoolean`) with safe fallback on wrong types |
| **P-010** | Parameter Inheritance | `ParameterScope` (`inherit=true\|false`), depth cap 32 | `IMPLEMENTED` | **HIGH** | `ParameterScopeAndOriginTest` | Precedence: caller explicit > inherited parent > callee default; immutable lexical isolation prevents parent leakage |
| **P-011** | Inline Target Conditions | `ConditionExpressionParser`, `TargeterConditionEvaluator`, `@mxEntitiesInRadius`, `@mxLocationsInRadius` | `IMPLEMENTED` | **HIGH** | `TargeterConditionEvaluatorTest` | Boolean `AND`/`OR`/`!` + parentheses; entity, location, health, distance, permission, biome, math `expr:` predicates |
| **P-012** | Projectile Hit Conditions | `ProjectileEngine`, `MxProjectileMechanic` (`hitConditions`/`conditions`/`cond`) | `IMPLEMENTED` | **HIGH** | `BouncePhysicsAndChainTest`, `TargeterConditionEvaluatorTest` | Evaluates inline conditions on every candidate hit before applying damage or callbacks |
| **P-013** | Projectile Bounce | `ProjectileEngine`, `BouncePhysics`, `MxProjectileMechanic` | `IMPLEMENTED` | **HIGH** | `BouncePhysicsAndChainTest` | Supports `bounces`/`bounce` (bool or expr), restitution, retention, `onBounceSkill`, `onHitBlockSkill`, concurrent projectile limit & cleanup |
| **P-014** | Conditional AI Goals | `AiAndBossEngine`, `DoNothingGoal`, `FleeConditionalGoal`, `NearestConditionalTargetGoal` | `IMPLEMENTED` | **HIGH** | `AiConditionAndBossPhaseTest` | Zero-NMS Paper `Bukkit.getMobGoals()` implementation; cleans up on both `EntityDeathEvent` and `MythicMobDespawnEvent` |
| **P-015** | Conditional Targeters | `@mxEntitiesInRadius` (`@mxFiltered`), `@mxLocationsInRadius`, `@mxBound` | `IMPLEMENTED` | **HIGH** | `TargeterConditionEvaluatorTest`, `TargeterOriginAndBoundTest` | Inline boolean condition AST + sorting (`nearest`, `farthest`, `lowest_health`, `highest_health`) + limit |
| **P-016** | `origin=@targeter` | `OriginSpec`, `OriginResolver`, `MythicTargeterOriginProvider`, `MxOriginMechanic`, `MxSkillMechanic` | `IMPLEMENTED` | **HIGH** | `TargeterOriginAndBoundTest`, `ParameterScopeAndOriginTest` | Supports `origin=@targeter`, `originMode` (`FIRST`/`NEAREST`/`FARTHEST`/`RANDOM`/`ALL`), `onEmptyOrigin` (`FALLBACK_CURRENT`/`FALLBACK_CASTER`/`CANCEL`), `requireSameWorld`, yaw/pitch inheritance & local/world offsets |
| **P-017** | Chain Missile | `ChainMissileEngine` (`mxChainMissile` / `mxChain`) | `IMPLEMENTED` | **HIGH** | `BouncePhysicsAndChainTest` | Non-repeating target tracking, max chains, radius, hop delay, falloff, `cancelOnCasterDeath`, start/hit/end callbacks |
| **P-018** | Raytrace | `RaytraceEngine` (`mxRaytrace`) | `IMPLEMENTED` | **HIGH** | `RaytraceEngineTest` | Directional raycast, block/entity collisions, entity-vs-block slab priority (`isEntityBeforeBlock`), headshot detection, unloaded chunk stop |
| **P-019** | Raytrace To | `RaytraceEngine` (`mxRaytraceTo`) | `IMPLEMENTED` | **HIGH** | `RaytraceEngineTest` | Targeted raycast toward entity or location target honoring custom origins |
| **P-020** | Custom Damage Types | `DamageElement`, `DamageEngine`, `MxDamageMechanic`, `MythicDamageListener` | `IMPLEMENTED` | **HIGH** | `DamageEngineTest` | Built-in elements + config-defined custom elements (`config.yml` `damage.custom-elements`) + vanilla/MythicDamageEvent integration |
| **P-021** | Custom Damage Modifiers | `DamageModifierProfile`, `DamageEngine`, `MxOnDamagedMechanic` | `IMPLEMENTED` | **HIGH** | `DamageEngineTest` | Deterministic ordered pipeline (`ADD` -> `MULTIPLY` -> resistance -> crit -> `SET` -> absorption -> `MIN`/`MAX`), static mob profiles + timed/charge auras + recursive loop guard |

---

## 3. MythicMobs 5.14.0 Changelog Coverage (Sections 4.1–4.10)

| Section | Area | Scope / Decision | Status | Notes |
| --- | --- | --- | --- | --- |
| **4.1** | Pack Loading (`PackOverrides`, `FileOverrides`, `Hidden: true`) | Managed natively by MythicMobs 5.14.0 core | `NOT_APPLICABLE` | MythicExpansion does not replace MythicMobs pack loading |
| **4.2** | Menus | MythicMobs native menus remain untouched; MythicExpansion provides separate `/mx` GUI | `IMPLEMENTED` | `/mx` GUI is clearly separated as MythicExpansion product scope |
| **4.3** | Mechanics (`OnDamaged` aura, damage changes, etc.) | Covered by `mxOnDamaged`, `mxDamage`, `mxSkill`, `mxOrigin`, `mxProjectile`, `mxChainMissile`, `mxRaytrace`, `mxWeReplace`, `mxPasteSchematic` | `IMPLEMENTED` (`PARTIAL` for optional WorldEdit) | WorldEdit/FAWE mechanics degrade gracefully when optional plugin is absent |
| **4.4** | Conditions | `mxCapable`, `mxExpr`, inline composite boolean targeter/hit/AI conditions | `IMPLEMENTED` | Full parser + runtime AST tests |
| **4.5** | Targeters (`bound`) | `@mxBound` (`@mxBounds`) | `IMPLEMENTED` | Cuboid, sphere, cylinder shapes, inclusive boundary check, world-mismatch guard, inline conditions |
| **4.6** | Mobs & Conditional AI | Paper `MobGoals` conditional AI (`mxDoNothing`, `mxFleeIf`, `mxNearestIf`) + despawn cleanup | `IMPLEMENTED` | Zero NMS; compatible with Paper 26.3 |
| **4.7** | Triggers & Bounds | Geometric bounds (`cuboid`/`sphere`/`cylinder`, `x1/y1/z1`, `x2/y2/z2`) in `@mxBound`; native mob triggers remain in MythicMobs 5.14.0 core | `PARTIAL` | Bounds targeter implemented; native server triggers (`onTotemPop`, `onLeash`, etc.) belong to MythicMobs core |
| **4.8** | Dialogs | Managed by MythicMobs 5.14.0 DialogManager | `NOT_APPLICABLE` | Explicitly out of MythicExpansion parity scope |
| **4.9** | Placeholders | `<mx.math.*>`, `<mx.param.*>`, `<mx.var.*>`, `<mx.skill.power>`, `<mx.damage.post>`, `<mx.random.uuid>`, `<mx.round.*>`, `<item.droplevel>`, `<key\|default>` | `IMPLEMENTED` | Registered via `MythicPlaceholdersLoadEvent` + immediate startup fallback |
| **4.10** | Items & Components (MC 26.3) | Dynamic math/placeholder item attributes via `MythicMobItemGenerateEvent` | `IMPLEMENTED` | Native MC 26.3 item components (`UseEffects`, `SwingAnimation`, etc.) handled by MythicMobs 5.14.0 core without version-unsafe serialization |

---

## 4. MythicExpansion Product Roadmap Extensions (Non-Premium-Core)

The following features are **MythicExpansion product extensions** and are explicitly distinguished from MythicMobs 5.14.0 official Premium parity:
- **Boss Phase State Machine & Threat Tables**: `mxBossPhase`, `mxBossThreat`, `<mx.boss.phase>`, `<mx.boss.phase_time>`, `<mx.boss.topthreat>` (`IMPLEMENTED`).
- **Inventory GUI Editor (`/mx`)**: Mob Browser/Editor, Item Browser/Editor (per-line lore, per-enchantment, multi-slot attributes), and **Spawner Browser/Editor** (`/mx spawners browse|edit`, backed strictly by verified `MythicSpawner` 5.14.0 API fields and `SpawnerValidator`) (`IMPLEMENTED`).
- **Explicit Non-Claims**: Async Pathfinding, Async AI Target Scanning, and Configurable Thread Count are **not** claimed as MythicMobs 5.14.0 Premium features and are not implemented.

---

## 5. Compatibility Registry & Test Matrix

- Central runtime registry: [`ComponentRegistry`](../src/main/java/dev/mythicexpansion/core/registry/ComponentRegistry.java) with full metadata (`id`, `type`, `aliases`, `introducedIn`, `requiresPremium`, `minMinecraft`, `maxMinecraft`, `platforms`, `status`, `tests`, `notes`), inspectable in-game via `/mx debug registry` and exportable via `ComponentRegistry.toYamlString()`.
- Automated test matrix baseline: **MythicMobs Free 5.14.0 + Paper 26.3 (`26.3.build.277-stable`) + OpenJDK 25**.
- Folia support is **not** claimed until dedicated region-scheduler verification is completed; Paper main-thread safety is enforced across all Bukkit API calls.

---

## 6. v2.0 Premium-Parity Power-Up & `/libs` Classpath

- **Local `/libs` Classpath:** `build.gradle.kts` appends `libs/*.jar` (including `libs/target.jar`, MythicMobs 5.3.3 Premium reference) strictly **after** `io.lumine:Mythic-Dist:5.14.0` via a dedicated non-packaged `localLibs` configuration on `JavaCompile`. Nothing from `libs/` is shaded or redistributed into `MythicExpansion-*.jar`.
- **New v2.0 Independent Engines (all via official MythicMobs 5.14.0 & Paper 26.3 APIs):**
  - `mxAura` (`mxTerminable`, `mxChannel`, `mxBuff`), `mxRemoveAura`, `mxHasAura` — terminable aura/channel engine with `duration`, `interval`, `maxStacks`, `charges`, `terminateConditions`, `onTerminateSkill`, and cancel hooks (`cancelOnDeath`, `cancelOnDamage`, `cancelOnMove`).
  - `mxOrbital` (`mxOrbit`) — 3D multi-point orbital engine with `stopConditions`, `hitConditions`, and optional `BetterModelBridge` VFX attachment.
  - `mxMissile` (`mxHomingMissile`) — curving homing missile with `inertia`, `bounces`, `hitConditions`, `stopConditions`, and `blockConditions`.
  - `VectorMathEngine` + `mxExec` (`mxRun`, `mxDynamic`) — directional vector/angle/boolean tokens (`<mx.vec.forward|right|up|rotate.*>`, `<mx.angle.yaw|pitch>`, `<mx.bool.*>`) and universal dynamic mechanic dispatcher with `origin=@targeter` and inline `conditions`.
  - `mxMoveIf` (`mxMoveTowardsConditional`) + `MobAiAttachListener` — 4th zero-NMS Paper `MobGoals` goal and automatic attachment from `MythicExpansion.AIGoals` inside mob YAML files.
  - `/mx convert <packPath>` (`PackConverterEngine`) — non-destructive Premium/ModelEngine YAML converter generating `<packPath>_mx_converted/` and `MIGRATION_REPORT.md`.

