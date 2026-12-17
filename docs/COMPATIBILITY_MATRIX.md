# MythicExpansion Compatibility Matrix

## Verified Target Environment

| Component | Verified Version | Repository / Source | Verification Method |
| --- | --- | --- | --- |
| Minecraft / Paper API | `26.3.build.277-stable` | `https://repo.papermc.io/repository/maven-public/` | Live Maven metadata + Gradle compile & test |
| MythicMobs Free API | `5.14.0` (`io.lumine:Mythic-Dist:5.14.0`) | `https://mvn.lumine.io/repository/maven-public/` | Live Maven metadata + `javap` API inspection + Gradle compile & test |
| Java Toolchain | OpenJDK `25` (`25.0.5.1`) | Paper 26.3 requires JVM 25 (`org.gradle.jvm.version=25`) | Compiled & tested on OpenJDK 25 |
| Build System | Gradle `9.2.1` (Wrapper) | Official Gradle distribution | Verified `./gradlew build test` |
| WorldEdit (optional) | `7.4.6` (`com.sk89q.worldedit:worldedit-bukkit:7.4.6`) | `https://maven.enginehub.org/repo/` | Optional `compileOnly`, runtime detection + graceful degradation |
| FastAsyncWorldEdit (optional) | Compatible via WorldEdit 7 API | Runtime detection (`FastAsyncWorldEdit` plugin) | Optional async dispatch + graceful degradation |
| PlaceholderAPI (optional) | `2.11.6+` (`me.clip:placeholderapi`) | `https://repo.extendedclip.com/content/repositories/placeholderapi/` | Optional `compileOnly`, runtime detection + graceful degradation |

> **Important API Note:** MythicMobs `5.14.0` reserves built-in component identifiers (such as `damage`, `skill`, `projectile`, `chainMissile`, `raytrace`, `raytraceTo`, `pasteSchematic`, `weReplace`, and `premium`) internally. In accordance with Section 5.2 and Section 7 of the specification, MythicExpansion **never** modifies MythicMobs JARs, **never** bypasses license checks, and **never** overrides official built-in components. All MythicExpansion features are registered cleanly via official MythicMobs extension events (`MythicMechanicLoadEvent`, `MythicConditionLoadEvent`, `MythicTargeterLoadEvent`, `MythicPlaceholdersLoadEvent`) under `mx*` canonical identifiers, with non-colliding fallback aliases only when MythicMobs delegates an unknown identifier.

## Feature Parity & Compatibility Status

Status definitions (Section 5.5):
- **FULL**: Verified behavioral and configuration compatibility for the tested scope.
- **HIGH**: Equivalent functionality with minor documented differences (for example, `mx*` identifier prefix required because MythicMobs reserves the native built-in identifier).
- **PARTIAL**: Core functionality exists, but some behaviors are missing or depend on optional plugins.
- **UNSUPPORTED**: Not implemented.

| Category | Historical Feature Target | MythicExpansion Identifier(s) | Status | Automated Tests | Known Differences / Notes |
| --- | --- | --- | --- | --- | --- |
| **A. Math & Variables** | Math expressions in numeric parameters | `mxMath`, `<mx.math.*>`, all `mx*` numeric params | **FULL** | Unit + contract tests | Supports `+ - * / % ^`, unary ops, parentheses, 20+ math functions, constants, bounded LRU cache, div-by-zero protection |
| **A. Math & Variables** | Numeric placeholders & variables (int/float/double) | `mxMath`, `<mx.var.*>`, `<caster.*>`, `<target.*>`, `<skill.*>`, `<global.*>` | **FULL** | Unit tests | Supports default values `<key\|default>`, nested expressions `$[...]`, and optional PlaceholderAPI |
| **A. Math & Variables** | Dynamic MetaSkill parameters & inheritance | `mxSkill`, `<mx.param.*>` | **HIGH** | Unit + scope isolation tests | Uses `mxSkill{skill=...;params=...;inherit=true}` to avoid colliding with built-in `skill`; provides strict lexical isolation |
| **A. Math & Variables** | Custom skill execution origin | `mxOrigin`, `mxSkill{origin=...}` | **HIGH** | Unit geometric & origin-override tests | Supports `CASTER`, `CASTER_EYE`, `TARGET`, `TARGET_EYE`, `EXPLICIT`, `CURRENT` + Cartesian & directional (`forward`/`side`/`up`) offsets; custom origins and `fromOrigin=true` are honored by `mxProjectile`, `mxRaytrace`, `mxRaytraceTo`, and `mxChainMissile` |
| **A. Targeters** | Inline conditions inside targeters | `@mxFiltered`, `@mxEntitiesInRadius`, `@mxLocationsInRadius` | **HIGH** | Unit + parser tests | Supports `AND`/`OR`/`!`, parentheses, entity/location/distance/permission/health/custom conditions |
| **A. Damage System** | Custom damage types/elements & modifiers | `mxDamage`, `mxOnDamaged` (`mxDamageModifier`, `mxElementShield`), `MythicDamageEvent` listener, `<mx.damage.*>` | **HIGH** | Unit + timed/charge aura + loop-guard tests | Supports `FIRE`, `ICE`, `WATER`, `LIGHTNING`, `EARTH`, `WIND`, `VOID`, `PHYSICAL`, and config-defined custom elements; static mob profiles + dynamic timed/charge-limited `mxOnDamaged` auras (resistances, immunities, absorption, cancel, `onHitSkill`), crits, recursive-event guard |
| **A. Scaling** | Configurable mob health & damage scaling equations | `MobScalingListener` (`config.yml` `scaling.*`) | **HIGH** | Unit + `v`/`l` alias + clamp tests | Evaluates per-mob or default equations on `MythicMobSpawnEvent` with `base`/`v`, `level`/`l`, `power`, `health`, `damage`, `armor` and min/max safety bounds |
| **B. Advanced Mechanics** | `chainMissile` | `mxChainMissile` (alias: `mxChain`) | **HIGH** | Unit + chain selection tests | Cross-checked against official Wiki: supports `bounces`/`b`, `bounceradius`/`bouncerange`/`radius`/`r`, `bounceConditions`/`conditions`/`cond`, `returnToCaster`/`return`/`rtc`, `onStartSkill`, `onHitSkill`, `onEndSkill`, `fromOrigin`, delay, falloff, exclusions, particle beam |
| **B. Advanced Mechanics** | `raytrace` & `raytraceTo` | `mxRaytrace`, `mxRaytraceTo` | **HIGH** | Unit + collision & headshot tests | Cross-checked against official Wiki: supports `maxDistance`/`md`, `rayWidth`/`rw`, `entitySkill`/`es`, `locationSkill`/`ls`, `headshotSkill`/`hs`, `headshotMultiplier`/`hsm`, `ignoreEntities`/`ie`, `raytraceConditions`/`rc`, `fromOrigin`, `hit-block-type` param |
| **B. WorldEdit / FAWE** | `pasteSchematic`, `fawePaste`, `wePaste`, `worldEditReplace`, `weReplace` | `mxPasteSchematic` (`mxFawePaste`, `mxWePaste`), `mxWeReplace` (`mxWorldEditReplace`) | **PARTIAL** | Limiter, cuboid & validation unit tests | Cross-checked against official Wiki: supports `pasteAir`/`air`/`a`, `xOffset`/`xo`/`x`, `yOffset`/`yo`/`y`, `zOffset`/`zo`/`z`, `rotation`/`rot`/`r`, asymmetric `dx`/`dy`/`dz` cuboid bounds, negated masks (`!AIR`), optional WorldEdit 7 / FAWE API with abuse limits |
| **C. Projectiles** | Bouncing projectiles (`bounces`, `onBounceSkill`, `hitConditions`) | `mxProjectile` (alias: `mxBounceProjectile`) | **HIGH** | Unit bounce physics & alias tests | Cross-checked against official Wiki: supports `bounces`/`bounce` (both `true` and integer/expr), `bounceVelocity`/`bv`, `onBounceSkill`/`onBounce`, `onHitBlockSkill`/`obh`, `stopAtBlock`/`sB`, `fromOrigin`, `hitConditions`/`conditions`/`cond`/`c`, `stopAtEntity`/`sE`, `hRadius`/`hR`, homing, piercing, trails |
| **D. AI Goals** | `doNothing` (`nothing`), `fleeConditional` (`fleeIf`), `nearestConditionalTarget` (`nearestIf`) | `mxAiGoal` (`mxDoNothing`, `mxFleeIf`, `mxNearestIf`) | **HIGH** | Unit AI condition & entity context tests | Implemented via Paper's official `Bukkit.getMobGoals()` API (zero NMS) with populated caster/target `VariableContext` |
| **D. Boss AI (Extra)** | Boss phases & threat tables | `mxBossPhase`, `mxBossThreat` (`mxThreat`), `<mx.boss.phase>`, `<mx.boss.phase_time>`, `<mx.boss.topthreat>` | **HIGH** | Unit state-machine, timer & threat tests | Health-based, time-based (`t=30`), combined (`60@30`), and forced phase transitions + threat table & taunt mechanics |
| **E. Capability Condition** | `premium` capability check | `mxCapable` (alias: `mxPremium`) | **HIGH** | Unit tests | Reports MythicExpansion module availability cleanly without touching MythicMobs licensing |
| **F. GUI Editor** | `/mx` inventory GUI editor | `/mx`, `/mx menu`, `/mx mobs browse\|edit`, `/mx items browse\|edit`, `/mx reload`, `/mx debug`, `/mx version` | **HIGH** | Safe YAML backup, per-line lore/enchant & mob options tests | Supports browsing/search/pagination, mob editing (`Display`, `Type`, `Health`, `Damage`, `Armor`, `Faction`, `MovementSpeed`, `AlwaysShowName`, `PreventOtherDrops`, test spawning), per-line lore editor, per-enchantment editor, multi-slot attribute editor, confirmation dialogs, async saves with automatic backups, and unknown-field preservation |

## Official API Comparison: `Mythic-Dist:5.3.3` vs `Mythic-Dist:5.14.0` (Lumine Maven)

Verified directly against official public Maven artifacts (`https://mvn.lumine.io/repository/maven-public/io/lumine/Mythic-Dist/`):

| Area | `Mythic-Dist:5.3.3` | `Mythic-Dist:5.14.0` | Impact on MythicExpansion |
| --- | --- | --- | --- |
| Built-in spec classes | `ChainMissileMechanic`, `RaytraceMechanic`, `RaytraceToMechanic`, `WEPasteSchematicMechanic`, `WEReplaceMechanic`, `ProjectileMechanic`, `DamageMechanic`, `MetaSkillMechanic`, `PremiumCondition`, `DoNothingGoal` all already exist | All still exist (plus `SlashProjectileMechanic`, `RayTracePlaceholder`) | Confirms `mx*` canonical names are required on both `5.3.3` and `5.14.0` to avoid colliding with built-ins |
| `WEReplaceMechanic` dispatch | Implements `INoTargetSkill` | Implements `INoTargetSkill` | Updated `mxWeReplace` and `mxPasteSchematic` to implement `INoTargetSkill` (origin fallback) in addition to entity/location targeting |
| Public Events | No `MythicPlaceholdersLoadEvent`, `MythicSkillEvent`, `MythicTargetEvent`, `MythicAuraStartEvent` | Added 25+ new events including `MythicPlaceholdersLoadEvent` | MythicExpansion targets `5.14.0` (`MythicPlaceholdersLoadEvent` + immediate fallback registration in `onEnable`) |
| `DamageMetadata` | Has `getAmount()`, `getElement()`, `ignoresArmor`, `preventsImmunity`, `preventsKnockback` | Adds `getMultiplier()`, `getBonusDamage()`, `getBonusDamageModifiers()`, `getTags()`, `getMetadata()` | `MythicDamageListener` leverages `5.14.0` `getMultiplier()` cleanly |
| Custom AI volatile adapters | NMS `v1_16_R3` – `v1_20_R1` (`FleeConditionalGoal`, `NearestConditionalTargetGoal`) | NMS `v1_20_R1` – `v26_3` | MythicExpansion uses Paper's official `Bukkit.getMobGoals()` API (zero NMS across versions) |

