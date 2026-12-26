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
| **4.2** | Menus | MythicMobs native menus remain untouched; MythicExpansion provides both `/mx` GUI editor and user-declared YAML custom menus (`mxOpenMenu`, `/mx menu <id>`) | `IMPLEMENTED` | Supports placeholders, view/click conditions, skill callbacks, commands, and `closeOnClick` |
| **4.3** | Mechanics (`OnDamaged` aura, damage changes, etc.) | Covered by `mxOnDamaged`, `mxDamage` (`bonusDamage`/`bonusDamageModifiers`/`tags`), `mxVarSkill`, `mxSkill`, `mxOrigin`, `mxProjectile` (`stopConditions`/`blockConditions`), `mxChainMissile`, `mxRaytrace`, `mxWeReplace`, `mxPasteSchematic` | `IMPLEMENTED` (`PARTIAL` for optional WorldEdit) | WorldEdit/FAWE mechanics degrade gracefully when optional plugin is absent |
| **4.4** | Conditions | `mxCapable`, `mxExpr`, `mxHasAura`, `mxDamageHasTag`, `mxForm`, inline composite boolean targeter/hit/stop/block/AI conditions | `IMPLEMENTED` | Full parser + runtime AST tests |
| **4.5** | Targeters (`bound`) | `@mxBound` (`@mxBounds`) | `IMPLEMENTED` | Cuboid, sphere, cylinder shapes, inclusive boundary check, world-mismatch guard, inline conditions |
| **4.6** | Mobs & Conditional AI | Paper `MobGoals` conditional AI (5 goals: `mxDoNothing`, `mxFleeIf`, `mxMoveIf`, `mxNearestIf`, `mxGoToIf`) + YAML auto-attach (`MythicExpansion.AIGoals`) + despawn cleanup | `IMPLEMENTED` | Zero NMS; compatible with Paper 26.3 |
| **4.7** | Triggers & Bounds | Geometric bounds (`cuboid`/`sphere`/`cylinder`, `x1/y1/z1`, `x2/y2/z2`) in `@mxBound`; native mob triggers remain in MythicMobs 5.14.0 core | `PARTIAL` | Bounds targeter implemented; native server triggers (`onTotemPop`, `onLeash`, etc.) belong to MythicMobs core |
| **4.8** | Dialogs | `DialogEngine` (`mxDialog`, `/mx dialog show`) via Paper/Minecraft 26.3 native Dialog API (`NOTICE`, `CONFIRMATION`, `MULTI_ACTION`) | `IMPLEMENTED` | Supports inputs (`TEXT`, `BOOLEAN`, `NUMBER_RANGE`), buttons, skill/command callbacks, and chat fallback |
| **4.9** | Placeholders | `<mx.math.*>`, `<mx.param.*>`, `<mx.var.*>`, `<mx.skill.power>`, `<mx.damage.post|tags>`, `<mx.random.uuid>`, `<mx.round.*>`, `<mx.if.*>`, `<mx.duration.*>`, `<mx.color.*>`, `<mx.iter.index|count>`, `<item.droplevel>`, `<key\|default>` | `IMPLEMENTED` | Registered via `MythicPlaceholdersLoadEvent` + immediate startup fallback |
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

## 6. v2.0.0 Full Premium-Parity Upgrade & `/libs` Classpath

- **Pure Maven Dependencies (`libs/` removed):** The local `libs/` directory and `localLibs` configuration have been removed. All compile and test dependencies resolve strictly from official public Maven repositories (`io.papermc.paper:paper-api:26.3.build.277-stable`, `io.lumine:Mythic-Dist:5.14.0`, `com.sk89q.worldedit:worldedit-bukkit:7.4.6`, `me.clip:placeholderapi:2.11.6`). Zero third-party JARs are stored in the repository or shaded into `MythicExpansion-*.jar`.
- **v2.0.0 Independent Engines (all via official MythicMobs 5.14.0 & Paper 26.3 APIs):**
  - `mxOpenMenu` (`mxCustomMenu`, `mxMenu`) + `/mx menu <list|<id>> [player]` — user-declared YAML custom menus with placeholders, view/click conditions, skill callbacks, commands, and `closeOnClick`.
  - `mxDialog` (`mxShowDialog`) + `/mx dialog <list|show <id> [player]>` — native Paper/Minecraft 26.3 Dialog API (`NOTICE`, `CONFIRMATION`, `MULTI_ACTION`) with `TEXT`/`BOOLEAN`/`NUMBER_RANGE` inputs, callbacks, and chat fallback.
  - `mxCommandSkill` (`CommandSkillEngine`) + `/mx cmdskill <list|reload>` — dynamic slash commands registered via Paper `CommandMap` mapped directly to MythicSkills with permissions, cooldowns, named params, and tab completion.
  - `mxDamage` v2 (`bonusDamage`, `bonusDamageModifiers`, `tags`) + `mxDamageHasTag` (`mxHasDamageTag`) condition + `<mx.damage.tags>`.
  - `mxProjectile` v2 (`stopConditions`, `blockConditions`) in `ProjectileEngine` & `MxProjectileMechanic`.
  - `mxGoToIf` (`GoToLocationConditionalGoal`) — 5th zero-NMS Paper `MobGoals` goal (absolute or relative coordinates with arrival radius and `stopOnArrival`), auto-attached via `MythicExpansion.AIGoals`.
  - Per-world & multi-stat `WorldScaling` (`scaling.worlds.<world>` with `health-equation`, `damage-equation`, `armor-equation`, `speed-equation`; precedence `mob > world > global`).
  - `mxVarSkill` (`mxMetaVarSkill`) + placeholders `<mx.if.*>`, `<mx.duration.*>`, `<mx.color.*>`, `<mx.iter.index>`, `<mx.iter.count>`.
  - `mxAura` (`mxTerminable`, `mxChannel`, `mxBuff`), `mxRemoveAura`, `mxHasAura` — extended with `onAttackSkill`, `onShootSkill`, `onDeathSkill`, and `rebound` projectile reflection.
  - `mxOrbital` (`mxOrbit`), `mxMissile` (`mxHomingMissile`), `VectorMathEngine`, `mxExec` (`mxRun`, `mxDynamic`), `mxMoveIf` (`mxMoveTowardsConditional`).
  - `/mx convert <packPath>` (`PackConverterEngine`) — expanded non-destructive converter covering `showDialog`, `openCustomMenu`, `aura`/`terminable`, `metavariableskill`, `goToLocationConditional`, `@bound`, parameterized `skill`/`metaskill`, and `bonusDamage`/`tags`.

---

## 7. v3.0.0 Clean-Room Parity Completion (`T-01` → `T-15` & Folia)

| Component | Type | Aliases | Roadmap ID | Tests | Notes |
| --- | --- | --- | --- | --- | --- |
| `mxMeleeIf` | MECHANIC | `mxMeleeAttackIf`, `mxMeleeAttackConditional` | `T-01` | `V3AiAndTargeterTest` | Paper `Mob.attack`/`swingMainHand` conditional goal |
| `mxArrowIf` | MECHANIC | `mxArrowAttackIf`, `mxArrowAttackConditional` | `T-01` | `V3AiAndTargeterTest` | Paper `RangedEntity` arrow goal |
| `mxBowIf` | MECHANIC | `mxBowAttackIf`, `mxBowAttackConditional` | `T-01` | `V3AiAndTargeterTest` | Bow ranged goal with `chargeTicks` |
| `mxCrossbowIf` | MECHANIC | `mxCrossbowAttackIf`, `mxCrossbowAttackConditional` | `T-01` | `V3AiAndTargeterTest` | Crossbow ranged goal with `chargeTicks` |
| `mxMoveWithinIf` | MECHANIC | `mxMoveWithinConditional` | `T-01` | `V3AiAndTargeterTest` | Approach/retreat/hold distance band |
| `AdaptiveAiThrottle` / `AsyncAiSnapshotExecutor` | RUNTIME | — | `T-02` | `V3AiAndTargeterTest` | Zero-NMS adaptive interval + bounded async snapshot scoring |
| `@mxFilter` | TARGETER | `@mxTargetFilter` | `T-03` | `V3AiAndTargeterTest` | Condition filter wrapper with `fallback`, `sudo*`, `sort`, `limit` |
| `/mx convert compile` | COMMAND | `packinfo.yml` | `T-04` | `V3AiAndTargeterTest` | Strips `MythicMobsPremium` dependency on copy & compiles `source-packs/` |
| `mxHeal`, `mxPotion`, `mxParticle`, `mxSound`, `mxTeleport`, `mxVelocity` | MECHANIC | `mxMath*`, `mxSetVelocity` | `T-05` | `V3AiAndTargeterTest` | Inline math/origin common mechanics (`mxVelocity` alias moved off `mxDash`) |
| `DialogEngine` v3 | ENGINE | `DIALOG_LIST`, `SERVER_LINKS`, `body-items`, `SELECT` | `T-06` | `V3DialogMenuAuraItemTest` | Fires `MxDialogOpenEvent` / `MxDialogClickEvent` |
| `CustomMenuEngine` v3 | ENGINE | `?cond::text`, `lore-sections`, `refresh-interval-ticks` | `T-07` | `V3DialogMenuAuraItemTest` | Folia-safe live refresh with close/quit/shutdown cleanup |
| `AuraEngine` v3 | ENGINE | `deep=true`, 6 components, 6 hooks | `T-08` | `V3DialogMenuAuraItemTest` | `GLOW`/`FLY`/`STUN`/`FEAR`/`STAT`/`CHUNK_LOAD`, block/interact/chat/input hooks |
| Item Stats & MC 26.3 Components | GUI / CLI | `/mx items edit` | `T-09` | `SafeYamlPersistenceTest` | 16 MC 26.3 components + Stats editor GUI & CLI |
| `CommandSkillEngine` v3 | ENGINE | `player-only: false` | `T-10` | `V3DialogMenuAuraItemTest` | Console / command-block / `@p` targeting |
| Dynamic Options & Item Components | ENGINE | `MythicExpansion.DynamicOptions` / `.Components` | `T-11` | `V3DialogMenuAuraItemTest` | Mob `FollowRange`/`KnockbackResistance`/`MovementSpeed`/`Scale` + item `CustomModelData`/`MaxStackSize` |
| `mxBullet` | MECHANIC | `mxDisplayBullet` | `T-12` | `V3BulletCameraPinFoliaTest` | Paper `ItemDisplay`/`TextDisplay` raycast bullets |
| `mxCamera` | MECHANIC | `mxCinematic`, `/mx camera` | `T-13` | `V3BulletCameraPinFoliaTest` | `SPECTATOR` camera interpolation with guaranteed state restore |
| `mxPin` | MECHANIC | `mxSetPin`, `/mx pin` | `T-14` | `V3BulletCameraPinFoliaTest` | Persistent `pins.yml` locations & regions |
| `@mxEntitiesNearPin` | TARGETER | `@mxNearPin` | `T-14` | `V3BulletCameraPinFoliaTest` | Selects entities near a pinned location |
| `@mxBlocksInPinRegion` | TARGETER | `@mxPinRegionBlocks` | `T-14` | `V3BulletCameraPinFoliaTest` | Selects block locations inside a pinned region |
| `SchedulerAdapter` | RUNTIME | `folia-supported: true` | `T-15` | `V3BulletCameraPinFoliaTest` | Auto-detects Folia vs Paper across scheduled engines |

- **Verified Release Artifact (`v3.0.0`):** `releases/MythicExpansion-3.0.0.jar` (`681K`, SHA-256 `efd4cd3ec62c1dc0e6e1fc0dc416ca04eb000137e0e389e77e152331b836e2ef`, `0` `io/lumine/` entries, `101/101` JUnit 5 tests passing, `55` registered component descriptors).

---

## 6. v3.1.0 Polish, Hardening & Architecture Guard (`U-02` → `U-10`)

> **Scope note:** `U-01` (multi-version `26.x+` runtime bridges) is deferred by user request; `v3.1.0` targets Paper/Folia `26.3.build.277-stable`, MythicMobs `5.14.0`, and OpenJDK `25`.

| ID | Area | Implementation | Automated Tests |
| --- | --- | --- | --- |
| **U-02** | 100% Folia Scheduler Migration | Migrated all remaining 9 classes (`ProjectileEngine`, `MissileEngine`, `OrbitalEngine`, `ChainMissileEngine`, `DialogEngine`, `WeaponTriggerListener`, `GuiManager`, `WorldEditApiBridge`, `BetterModelBridge`) onto `SchedulerAdapter` (`runGlobalDelayed`, `runAtEntityDelayed`) | `ArchitectureGuardTest` (0 direct `getScheduler(` calls outside `SchedulerAdapter.java`) |
| **U-03** | 16 Live MC 26.3 Data Components | `ItemAttributeEngine.applyComponentRules` + `supportedComponentKeys()` + `parseComponentBool`/`parseRarity`/`parseEquipmentSlot`/`evaluateComponentDouble` via Paper `DataComponentTypes` | `V31DataComponentsAndPerfTest` |
| **U-04** | Bullet & Pin Polish | `BulletEngine` (`hitConditions`, `stopConditions`, `blockConditions`, `betterModelId`, `maxActiveBullets`, `profiledTickAll`); `PinDefinition.PinShape` (`CUBOID`/`SPHERE`/`CYLINDER`) persisted in `pins.yml` + `@mxBlocksInPinRegion` shape filtering | `V31EnginesPolishTest` |
| **U-05** | Cinematic Polish | `Easing.CATMULL_ROM`, `CameraPath.catmullRom`, `computeLookAtAngles`, `segmentIndexAtTick`, keyframe `look-at`/`sound`/`title`/`subtitle`/`skill` triggers | `V31EnginesPolishTest` |
| **U-06** | Aura v3.1 Polish | `INVISIBLE`, `INVULNERABLE`, `SILENCE`, `DAMAGE_ABSORB` (`tryAbsorbDamage`), `onDamagedSkill`, cleanup on `clearEntity`/`shutdown` | `V31EnginesPolishTest` |
| **U-07** | CustomMenu & Dialog Polish | `CustomMenuEngine` (`page`, `page-action` `next`/`prev`/`page:<n>`, collision-safe multi-page keys, `frames`, `click-sound`); `DialogEngine` (`min-length`, `max-length`, `regex`, `validateInput`, `next-dialog` chaining) | `V31EnginesPolishTest` |
| **U-08** | Smart PackConverter | Read-only `previewDirectory` (`/mx convert preview <packPath>`) + `extractInlineSections` (`CustomMenus:`/`Dialogs:`/`Cinematics:` -> `extracted/<kind>/`) | `V31EnginesPolishTest` |
| **U-09** | Profiler & TPS Guard | `EngineProfiler` (64-sample ring buffer `avg`/`p99`/`max` µs, `computeThrottleMultiplier`, `shouldShedLoad`) + `/mx debug perf` + `/mx pin move\|tp\|info` | `V31DataComponentsAndPerfTest` |
| **U-10** | CI, Examples & Release | `.github/workflows/ci.yml` (Java 25, test, JAR, 0 `io/lumine/`, `folia-supported: true`) + 6 YAML examples under `examples/` | Full CI check |

- **Verified Release Artifact (`v3.1.0`):** `releases/MythicExpansion-3.1.0.jar` (`713K`, SHA-256 `26f5e57e21b71550c76cae4fbf627372620f305e84c498cff91cf4d2caff0715`, `0` `io/lumine/` entries, **`114/114`** JUnit 5 tests passing, `folia-supported: true`).

---

## 7. `v3.2.0-mc.26.x` — Multi-Version Paper/Folia `26.x` Compatibility (`U-01`)

- **Runtime Compat Layer (`dev.mythicexpansion.core.compat`):**
  - `McVersion`: CalVer parser (`26.1.2`, `26.2`, `26.3`, `26.4.1`, `26.5+`, legacy `1.21.x`).
  - `ServerPlatformProfile`: live runtime capability detector (`/mx debug compat`, `/mx version`, startup log).
  - `DataComponentBridge`: reflection-probed bridge for all 16 MC `26.x` Data Components with `ItemMeta` fallbacks and headless safety.
  - `AttributeCompat`: canonical alias mapping + Paper `RegistryAccess` dynamic lookup.
  - `NativeDialogAdapter`: isolated package-private Paper Dialog API adapter (`DialogEngine` holds zero direct `io.papermc.paper.dialog.*` imports).
- **Verified Paper `26.x` Matrix (OpenJDK `25`, `api-version: '1.21'`, `folia-supported: true`):**
  - `26.1.2.build.74-stable`: **`119/119`** tests PASSED
  - `26.2.build.135-stable`: **`119/119`** tests PASSED
  - `26.3.build.277-stable` (default): **`119/119`** tests PASSED
  - `26.4.1.build.90-beta`: **`119/119`** tests PASSED
- **Verified Release Artifact (`v3.2.0-mc.26.x`):** `releases/MythicExpansion-3.2.0-mc.26.x.jar` (`729K`, SHA-256 `7e202624fdcbc6f4544d58cba4db9336ab328c16fa3df6a56a9397d2bec3d296`, `0` `io/lumine/` entries, `api-version: '1.21'`, `folia-supported: true`).

---

## 8. `v3.2.1-mc.26.x` — Class-Based `@MythicPlaceholder` API Migration

- **Problem:** MythicMobs `5.14.0` marked all `Placeholder.*(BiFunction)` factory methods `@Deprecated(forRemoval = true)` and logged runtime warnings for `MxPlaceholderRegistrar`.
- **Solution:** Migrated all **30** placeholders (`13` meta + `17` entity) to standalone `@MythicPlaceholder` classes extending `AbstractMxPlaceholder` (`GenericPlaceholder<String>` + `StringPlaceholder`) under `dev.mythicexpansion.modules.skill.placeholders`, registered via `PlaceholderManager.register(Class<?>)` with `MxPlaceholderServices` DI (cleared on `onDisable()`).
- **Zero Deprecated Calls:** Guarded by `PlaceholderMigrationTest.noDeprecatedPlaceholderFactoryOrRemovalSuppressionInMainSources()` and `registrarUsesRegisterClassOnlyAndZeroLegacyCalls()`; `0` `[removal]` warnings in `src/main/java/`.
- **Verified Paper `26.x` Matrix (OpenJDK `25`):**
  - `26.1.2.build.74-stable`: **`124/124`** tests PASSED
  - `26.2.build.135-stable`: **`124/124`** tests PASSED
  - `26.3.build.277-stable` (default): **`124/124`** tests PASSED
  - `26.4.1.build.90-beta`: **`124/124`** tests PASSED
- **Verified Release Artifact (`v3.2.1-mc.26.x`):** `releases/MythicExpansion-3.2.1-mc.26.x.jar` (`768K`, SHA-256 `323190cce2664000a930d560b1a43bc062efc07a605d909e312035890828f0fd`, `0` `io/lumine/` entries, `api-version: '1.21'`, `folia-supported: true`).

---

## 9. `v3.2.2-mc.26.x` — Async Targeter Safety & Paper `26.x` `SafeParticleSpawner` Hotfix

- **Fixes:**
  1. `IllegalStateException: Asynchronous getNearbyEntities!` (from MythicMobs async delay scheduler threads): added `SchedulerAdapter.isOnLocationThread(...)` & `callAtLocationSync(...)` (inline when already on owning thread; Paper/Folia region-safe dispatch + await otherwise). Wired into `MxFilteredEntityTargeter`, `MxBoundTargeter`, `MxEntitiesNearPinTargeter`, and `RaytraceEngine`. Marked `MxSkillMechanic` & `MxRaytraceMechanic` as `ThreadSafetyLevel.SYNC_ONLY`.
  2. `IllegalArgumentException: missing required data class java.lang.Float` (`DRAGON_BREATH` on Paper `26.3+` & typed particles): added `SafeParticleSpawner` automatically supplying valid default data for `Float`, `Integer`, `Color`, `DustOptions`, `DustTransition`, `Particle$Spell`, `Particle$Trail`, `Particle$Geyser` (`26.2+`), `Particle$GeyserBase` (`26.2+`), `Vibration`, `BlockData`, and `ItemStack`. Replaced all raw `.spawnParticle(` calls across 7 classes (enforced by `RuntimeHotfixTest.noDirectSpawnParticleCallsOutsideSafeParticleSpawner()`).
- **Verified Paper `26.x` Matrix (OpenJDK `25`):**
  - `26.1.2.build.74-stable`: **`129/129`** tests PASSED
  - `26.2.build.135-stable`: **`129/129`** tests PASSED
  - `26.3.build.277-stable` (default): **`129/129`** tests PASSED
  - `26.4.1.build.90-beta`: **`129/129`** tests PASSED
- **Verified Release Artifact (`v3.2.2-mc.26.x`):** `releases/MythicExpansion-3.2.2-mc.26.x.jar` (`774K`, SHA-256 `85b1d4c56fa2151a263d38e73417503b6bae8a68aa605bf1db92c3f35636a2cd`, `0` `io/lumine/` entries, `api-version: '1.21'`, `folia-supported: true`).

---

## 10. `v3.3.0-mc.26.x` — Roadmap Phases 1–4 (`HUONG_PHAT_TRIEN.md`)

- **Phase 1 — Pre-load Validation, Per-target Filter & Continuous Raytrace:**
  - `PackValidatorEngine` (`/mx validate [path]`): read-only strict SnakeYAML duplicate-key check, cross-file weapon ID & `defaultForm` validation, skill reference resolution across files, inline condition static checks, math expression precompile, and `packinfo.yml` dependency warning.
  - `TargeterConditionEvaluator`: static AST validation (`validateCondition`, `validateLocationCondition`, `validateBuiltInCondition`).
  - `MxFilterTargeter`: strict filter-before-sort pipeline (`selectFilteredAndSorted`) wrapped in `SchedulerAdapter.callAtLocationSync(...)` (wired in `MythicMobsComponentRegistrar`).
  - `RaytraceEngine`: continuous `traceContinuous(...)` ray-AABB solver and exact segment first-contact block/entity ordering separating range from damage.
- **Phase 2 — Mid-flight Target-Switching Projectiles & Level/World Scaling:**
  - `ChainProjectileState` (`HOMING`/`INSTANT`, mid-flight retargeting preserving exact speed, visited exclusion, distance budget, one-shot completion latch) integrated into `ChainMissileEngine`.
  - `ScalingEngine`: level-1 formula evaluation enabled, `ScaledStats`, `RuleSource`/`RuleSources`, `preview(...)`, `previewLevels(...)`, and `/mx scaling preview <mobType> <level> [world]`.
  - `MobScalingListener`: immutable base stats snapshot (PDC + cache), `applyWithSnapshot(...)`, cross-world `EntityTeleportEvent` recomputation, and `EntityDeathEvent` cleanup.
- **Phase 3 — Compiled Expressions, Anchor Origin, Decoupled Shields/Audit & Encounter Scope:**
  - `ExpressionEngine.precompileAll(...)`; `OriginType.PIN` + `AnchorMissingPolicy` wired into `MetaSkillParameterService` with `PinEngine`.
  - `DamageAuditEntry`, `castId` on `DamageCalculationRequest`, decoupled `maxBlockDamage` & `consumeChargeOnPassThrough` on `TimedDamageAura` / `MxOnDamagedMechanic`, `evaluateAndConsumeShields(...)` & audit recording in `DamageEngine` and `MythicDamageListener`.
  - `EncounterManager` isolating participants, viewers, rewards, and idempotent cleanup hooks across death/quit/world-change/reset (wired into `MythicExpansionPlugin`).
- **Phase 4 — Profiling Metrics, Async AI Stale Guard & Particle LOD:**
  - `EngineProfiler`: added `p50Micros`, `p95Micros`, `targetsScanned`, `allocatedBytes`, `formatSummary()`, and updated `/mx debug perf`.
  - `AsyncAiSnapshotExecutor.validateResult(...)` rejecting dead mob, world change, stale tick, empty, or invalid target.
  - `SafeParticleSpawner.computeLodParticleCount(...)` & `spawnWithLod(...)` preserving 100% of critical warnings while attenuating distant decorative particles.
- **Verified Paper `26.x` Matrix (OpenJDK `25`):**
  - `26.1.2.build.74-stable`: **`232/232`** tests PASSED
  - `26.2.build.135-stable`: **`232/232`** tests PASSED
  - `26.3.build.277-stable` (default): **`232/232`** tests PASSED, JaCoCo LINE **`41.773%`** (up from `39.351%`), BRANCH **`30.284%`** (up from `28.117%`), PIT **`94.798%`** (`164/173` unchanged)
  - `26.4.1.build.90-beta`: **`232/232`** tests PASSED
- **Verified Release Artifact (`v3.3.0-mc.26.x`):** `releases/MythicExpansion-3.3.0-mc.26.x.jar` (`841K`, SHA-256 `9eb16648fb051a03b9031eab23233331fad54f829d83a79d32ff2b17a12b9cde`, `0` `io/lumine/` entries, `api-version: '1.21'`, `folia-supported: true`).

---

## 11. `v3.3.1-mc.26.x` — Review Regression Fixes (`DANH_GIA_PAPER_3.3.0.md`)

- **Fixes (8/8 failures from `MythicExpansionPaperReviewTest` resolved -> 11/11 PASS):**
  1. `DamageEngine`: synchronized bounded `LinkedHashMap` (`MAX_TOTAL_AUDIT_ENTRIES = 4096`) + `auditLock` evicting matching entries across both `auditByCastId` and `auditsByVictim`, with O(1) bounded cleanup in `clearEntity(...)`; `MythicDamageListener` records `0.0` for `actualHealthLost` before Bukkit armor/plugin modifiers run.
  2. `RaytraceEngine`: exact 3D voxel DDA (`Amanatides-Woo`) decoupled from visual particle `stepSize`, reusing `traceContinuous(...)` for entity hits, exact `finalTraveled` distance, null-safe `hit-block-type`.
  3. `ChainMissileEngine`: tracks locked homing target directly via `world.getEntity(UUID)` regardless of `chainRadius`, using `chainRadius` only for next-hop / retarget candidates, with null-safe optional collaborators.
  4. `PackValidatorEngine` & `TargeterConditionEvaluator`: aligned trigger validation with `WeaponRegistry` (`triggers.<TRIGGER>.skill` & `triggers.<TRIGGER>.forms.<FORM>(.skill)`), added `isCaster`/`dead`/`stunned` predicates, scanned all mechanic skill callbacks (`onHitSkill`, `onEndSkill`, etc.), routed `blockConditions`/`@mxLocationsInRadius` to location validator (`packs/amethyst-spear` now validates with **0 errors, 0 warnings**).
  5. `OriginSpec.parse(...)`: shared parser preserving `pin:<id>` / `anchor:<id>`, `@targeter`, and offsets across `MxSkillMechanic`, `MxMathMechanic`, and `MxExecMechanic`.
  6. `MobScalingListener` & `EngineProfiler`: proportional HP preservation on cross-world teleport (`computeProportionalHealth`, e.g., `20/100 -> 40/200`), cache cleanup on despawn/chunk unload, and `"n/a"` display for unmeasured `targets`/`alloc` counters in `EngineProfiler.formatSummary()` and `/mx debug perf`.
- **Verified Paper `26.x` Matrix (OpenJDK `25`):**
  - `26.1.2.build.74-stable`: **`249/249`** tests PASSED
  - `26.2.build.135-stable`: **`249/249`** tests PASSED
  - `26.3.build.277-stable` (default): **`249/249`** tests PASSED, JaCoCo LINE **`43.684%`** (up from `41.773%`), BRANCH **`31.673%`** (up from `30.284%`), PIT **`94.798%`** (`164/173` unchanged)
  - `26.4.1.build.90-beta`: **`249/249`** tests PASSED
- **Verified Release Artifact (`v3.3.1-mc.26.x`):** `releases/MythicExpansion-3.3.1-mc.26.x.jar` (`845K`, SHA-256 `03b706f7be3ac8175fd668c98b4c41931c89132d68f13eb2ca4490d89f2e8516`, `0` `io/lumine/` entries, `api-version: '1.21'`, `folia-supported: true`).




