# MythicExpansion

## Master Development Specification

**Project type:** Independent Minecraft server plugin and MythicMobs
extension\
**Primary language:** Java\
**Build system:** Gradle\
**Target server:** Paper\
**Target integration:** MythicMobs Free\
**Primary objective:** Reproduce the observable functionality,
configuration experience, and practical workflows of the specified
MythicMobs Premium features through independently implemented
extensions.

------------------------------------------------------------------------

# 1. Project Vision

Build **MythicExpansion**, a production-quality plugin that extends
MythicMobs Free with advanced mechanics, skill capabilities, damage
systems, projectile behavior, AI goals, scaling formulas, WorldEdit
integration, and in-game editing tools.

The plugin must run directly on a Minecraft server. Players must not
need client-side mods or additional client installations.

MythicExpansion is an extension for MythicMobs Free, not a replacement
for the MythicMobs core.

The goal is not merely to provide vaguely similar features. The goal is
to reproduce the complete observable behavior and user-facing experience
of the specified Premium features as closely as technically and legally
possible, using independently developed implementations.

## Core principles

1.  Use supported public MythicMobs APIs wherever possible.
2.  Do not modify MythicMobs JAR files.
3.  Do not bypass, spoof, or alter MythicMobs license checks.
4.  Do not redistribute proprietary MythicMobs source code or binaries.
5.  Independently implement equivalent functionality.
6.  Prioritize behavioral parity over the number of features.
7.  Never claim a feature is complete unless it is implemented and
    tested.
8.  Keep the project modular, maintainable, and extensible.

------------------------------------------------------------------------

# 2. Target Environment and Version Verification

## Official Stable Baseline

-   **MythicMobs Stable Baseline:** `5.14.0` (`io.lumine:Mythic-Dist:5.14.0`).
-   **Experimental / Development Reference (non-baseline):** `5.14.1-SNAPSHOT` — tracked for future compatibility testing only; never mixed into stable `5.14.0` commitments.
-   **Minecraft / Paper Target:** Paper `26.3` (`io.papermc.paper:paper-api:26.3.build.277-stable`).
-   **Language & Build:** Java `25` (OpenJDK 25) + Gradle `9.2.1` wrapper.
-   **Optional Integrations:** PlaceholderAPI `2.11.6+`, WorldEdit `7.4.6+` / FastAsyncWorldEdit.

All compatibility claims are version-bound and audited in [`COMPATIBILITY_MATRIX.md`](COMPATIBILITY_MATRIX.md) and the runtime [`ComponentRegistry`](../src/main/java/dev/mythicexpansion/core/registry/ComponentRegistry.java).

## Reference resources

-   MythicMobs API: https://wiki.mythiccraft.io/mythicmobs/API
-   MythicMobs Premium Features: https://wiki.mythiccraft.io/mythicmobs/Premium-Features
-   MythicMobs changelogs: https://wiki.mythiccraft.io/mythicmobs/changelogs/Changelogs
-   MythicMobs releases: https://hangar.papermc.io/Lumine/MythicMobs/versions/
-   Paper developer documentation: https://docs.papermc.io/paper/dev/

Never invent API methods, dependency coordinates, or compatibility claims. Verify them against the actual dependency.

------------------------------------------------------------------------

# 3. Premium Feature Inventory to Reimplement (Baseline: MythicMobs 5.14.0)

This inventory is anchored to the **MythicMobs 5.14.0 stable** Premium feature set (`P-001` through `P-021`, audited in [`MythicExpansion_Premium_Parity_Gap_Analysis.md`](MythicExpansion_Premium_Parity_Gap_Analysis.md) and [`COMPATIBILITY_MATRIX.md`](COMPATIBILITY_MATRIX.md)). MythicExpansion product extensions (GUI editors, Spawner Browser/Editor, Boss Phase & Threat Controllers) are explicitly separated in Section 4.

## A. Advanced skill, formula, item, drop, and variable system

Implement equivalent functionality for:

1.  Mathematical expressions and placeholders in mob attributes (`P-001`, `P-002`).
2.  Mathematical expressions and placeholders in skill/mechanic parameters (`P-003`, `P-004`).
3.  Mathematical expressions and placeholders in item attributes (`P-005`, `P-006`) via `MythicMobItemGenerateEvent`.
4.  Mathematical expressions and placeholders in drop table amounts and chances (`P-007`, `P-008`) via `MythicDropLoadEvent` / `IItemDrop`.
5.  Dynamic MetaSkill parameters, callee defaults, typed reads, and lexical parameter inheritance (`P-009`, `P-010`).
6.  Custom skill execution origin including `origin=@targeter`, multi-origin selection (`FIRST`/`NEAREST`/`FARTHEST`/`RANDOM`/`ALL`), empty-result policy, world-mismatch guard, and local/world offsets (`P-016`).
7.  Inline conditions inside targeters (`P-011`, `P-015`) plus 5.14.0 `@mxBound` geometric bounds targeter.
8.  Custom damage types/elements and ordered damage modifiers (`ADD`/`MULTIPLY`/`SET`/`MIN`/`MAX`, resistances, immunities, absorption, timed/charge auras) (`P-020`, `P-021`).
9.  Configurable mob damage and health scaling equations (`base`/`v`, `level`/`l`).

### Expression engine

Support: - Addition, subtraction, multiplication, division, modulo. - Exponentiation. - Parentheses. - Whitelisted mathematical functions (including 1- and 2-argument `round`). - Variables and placeholders across caster, target, trigger, skill, item, drop, and global contexts. - Safe evaluation with length limit, AST depth limit, and operation-count budget (no `eval` or arbitrary script engines). - Division-by-zero and non-finite handling. - Distinct parse vs runtime evaluation diagnostics. - Bounded LRU compiled-expression caching.

### Variable and placeholder resolver

Support: - Integer, float, and double values. - Caster, target, trigger, skill, item (`<item.droplevel>`), drop (`<drop.level>`), and global variables. - PlaceholderAPI integration when installed. - Nested expression evaluation (`$[...]`). - Default values (`<key|default>`). - Safe type conversion and null-context resilience.

### MetaSkill parameter system

Support: - Named parameters. - Callee default parameter declarations (`defaults="..."`). - Dynamic parameter values. - Precedence: caller explicit > inherited parent > callee default. - Typed getters with safe fallback on wrong types. - Nested MetaSkills (depth limit 32). - Immutable context isolation to prevent variable leakage.

### Custom origin system (`origin=@targeter`)

Support: - Caster, caster eye, target, target eye, explicit coordinates, current origin, and targeter-derived origins (`origin=@targeter`). - Multi-location selection (`FIRST`, `NEAREST`, `FARTHEST`, `RANDOM`, `ALL`). - Empty-result policy (`FALLBACK_CURRENT`, `FALLBACK_CASTER`, `CANCEL`). - World-mismatch guard (`requireSameWorld`). - Yaw/pitch inheritance and Cartesian/directional (`forward`/`side`/`up`) offsets.

### Targeter conditions & 5.14.0 bounds

Support: - Multiple conditions (`AND`/`OR`/`!` + parentheses). - Entity and location conditions (`isLiving`, `isPlayer`, `isMob`, `isMythicMob`, distance, permission, health, biome, math `expr:`). - `@mxBound` cuboid, sphere, and cylinder targeter with inclusive boundaries and world-mismatch validation.

## B. Advanced mechanics

Implement equivalent functionality for:

-   `chainMissile`
-   `raytrace`
-   `raytraceTo`
-   `pasteSchematic`
-   `fawePaste`
-   `wePaste`
-   `worldEditReplace`
-   `weReplace`

### Chain missile

Features: - Initial target. - Maximum chain count. - Chain radius. -
Chain delay. - Damage per target. - Damage falloff. - Maximum travel
distance. - Excluded targets. - Visual projectile effects. - Custom
impact skills. - Target filtering.

### Raytrace and raytraceTo

Features: - Directional raycasting. - Raycasting toward a target
location. - Block collision detection. - Entity collision detection. -
Configurable range. - Ray width. - Penetration. - Maximum targets. -
Collision filters. - Hit callbacks. - Visual particles. - Custom impact
skills.

### WorldEdit and FAWE integration

Mechanics: - Schematic pasting. - Block replacement within regions.

Features: - Rotation. - Offset. - Ignore air. - Mask support. - Region
selection. - Clipboard handling. - Configurable operation limits.

Requirements: - Detect WorldEdit and FAWE. - Use supported public
APIs. - Keep these integrations optional. - Avoid large blocking
operations on the server thread. - Protect against abusive or
excessively large operations.

## C. Projectile and missile extensions

Support the following parameter aliases where technically possible:

-   `bounces`
-   `bounce`
-   `onBounceSkill`
-   `onbounce`
-   `hitConditions`
-   `conditions`
-   `cond`

Features: - Block bounce. - Entity bounce where appropriate. - Maximum
bounce count. - Bounce coefficient. - Velocity retention. - Custom
bounce effects. - Bounce callback skill. - Hit conditions. - Entity and
block hit filtering. - Projectile lifetime. - Maximum range. - Custom
impact damage. - Custom projectile trails. - Piercing. - Homing. -
Target switching. - Custom trajectories.

Example configuration, subject to parser verification:

``` yaml
- projectile{
    bounces=5;
    onBounceSkill=ProjectileBounce;
    hitConditions=[isLiving]
  } @target
```

## D. Advanced AI goals and conditions

Implement equivalent functionality for:

-   `doNothing`
-   `nothing`
-   `fleeConditional`
-   `fleeIf`
-   `nearestConditionalTarget`
-   `nearestIf`

### DoNothingGoal

Features: - Disable selected AI behaviors. - Conditional activation. -
Configurable duration. - Restore previous AI state safely.

### FleeConditionalGoal

Features: - Flee from entities satisfying configured conditions. -
Detection range. - Flee distance. - Movement speed. - Multiple
conditions. - Conditional activation.

### NearestConditionalTargetGoal

Features: - Find the nearest valid entity. - Multiple conditions. -
Target priority. - Detection radius. - Target switching. - Target
blacklist. - Faction support where available.

Use supported Paper and MythicMobs APIs. Avoid unstable NMS dependencies
unless no supported alternative exists. If NMS is unavoidable, isolate
it in version-specific adapters.

## E. Premium condition compatibility

Provide an extension capability condition named `premium` only if it can
be registered safely through the supported MythicMobs API.

It must represent the availability of the relevant MythicExpansion
capability. It must not impersonate or alter the official MythicMobs
license verification system.

## F. GUI management and editing (MythicExpansion Product Roadmap)

> **Scope note:** Inventory GUI editors (Mobs, Items, Spawners) are **MythicExpansion product features**, not claimed as MythicMobs 5.14.0 official Premium parity. Every Spawner Editor field is verified against MythicMobs 5.14.0's public `MythicSpawner` API and validated via `SpawnerValidator` before persisting.

Provide an inventory-based GUI editor with commands:

-   `/mx` / `/mx menu`
-   `/mx mobs browse [query]` / `/mx mobs edit <mob>`
-   `/mx items browse [query]` / `/mx items edit <item>`
-   `/mx spawners browse [query]` / `/mx spawners edit <spawner>`
-   `/mx reload`
-   `/mx debug [registry]`
-   `/mx version`

Features: - Browse existing mobs, items, and spawners. - Edit supported mob, item, and spawner properties (display, health, damage, armor, faction, options, per-line lore, per-enchantment, multi-slot attributes, spawner mob type/level/group/cooldown/warmup/chance/limits/radius/activation/leash/toggles). - Search and pagination. - Per-action permission checks. - Configuration validation. - Safe save operations with timestamped backups and unknown-field preservation. - Confirmation before destructive actions.

------------------------------------------------------------------------

# 4. Product Roadmap Extensions, Compatibility Registry & 5.14.0 Changelog Coverage

## 4.1 Explicit Separation: Official 5.14.0 Premium vs. Product Extensions

-   **Official 5.14.0 Premium Parity (`P-001`–`P-021`)**: Math & placeholders in mob/skill/item/drop contexts, skill parameters & inheritance, inline target conditions, projectile hit conditions & bounce, conditional AI goals & targeters, `origin=@targeter`, chain missile, raytrace / raytraceTo, custom damage types & ordered modifiers.
-   **MythicExpansion Product Roadmap Extensions**: Boss phases (`mxBossPhase`), Boss threat tables (`mxBossThreat`), Inventory GUI editors (`/mx mobs`, `/mx items`, `/mx spawners`).
-   **Explicit Non-Claims**: **Async Pathfinding**, **Async AI Target Scanning**, and **Configurable Thread Count** are **not** verified features of MythicMobs 5.14.0 and are **not** claimed as 5.14.0 Premium parity.

## 4.2 Compatibility Registry & 5.14.0 Changelog Coverage

-   Every registered MythicExpansion component is tracked in the central [`ComponentRegistry`](../src/main/java/dev/mythicexpansion/core/registry/ComponentRegistry.java) with fields: `id`, `type`, `module`, `aliases`, `introducedIn`, `requiresPremium`, `minMinecraft`, `maxMinecraft`, `platforms`, `compatibility`, `status` (`IMPLEMENTED` / `PARTIAL` / `DOCUMENTED_ONLY` / `MISSING` / `NOT_APPLICABLE` / `NEEDS_VERIFICATION`), `tests`, and `notes`.
-   Inspectable live via `/mx debug registry` and exportable via `ComponentRegistry.toYamlString()`.
-   5.14.0 changelog coverage (Pack loading, Menus, Mechanics, Conditions, `@mxBound` Targeter, Conditional AI, Triggers/Bounds, Dialogs, Placeholders, MC 26.3 Item Components) is audited item-by-item in [`COMPATIBILITY_MATRIX.md`](COMPATIBILITY_MATRIX.md).

## 4.3 Definition of Done & Test Matrix

A feature is marked `IMPLEMENTED` only when it has: syntax documentation, parser/registration, runtime implementation, validation & error handling, permissions (where applicable), unit & contract tests against MythicMobs `5.14.0` + Paper `26.3`, runnable example YAML, documented differences, and zero JAR modification or license interference.

| Test Environment | Purpose |
| --- | --- |
| MythicMobs Free 5.14.0 + Paper 26.3 | Primary stable baseline |
| MythicMobs Premium 5.14.0 + Paper 26.3 | Reference comparison (with valid license) |
| MythicMobs 5.14.1-SNAPSHOT | Experimental checks only (non-baseline) |
| Folia | Not claimed supported unless region-scheduler verified |

## Advanced damage system

Supported elements: `FIRE`, `ICE`, `WATER`, `LIGHTNING`, `EARTH`, `WIND`, `VOID`, `PHYSICAL`, and config-defined custom elements.

Ordered damage pipeline: `base * multiplier` -> `ADD` rules -> `MULTIPLY` rules -> immunity check -> resistance multiplier -> critical roll -> `SET` override -> flat absorption -> `MIN`/`MAX` clamps -> Bukkit/Paper damage with re-entrancy loop guard (`DamageEventGuard`).

## Advanced projectile & boss AI extensions

-   Projectiles: homing, piercing, target switching, bounce limits, concurrent projectile cap, unloaded-chunk cleanup, `cancelOnCasterDeath` on chain missiles, entity-vs-block slab priority on raytraces.
-   Boss AI (Product Extension): health/time/forced phase transitions (`mxBossPhase`) and threat tables (`mxBossThreat`), cleaned up automatically on both `EntityDeathEvent` and `MythicMobDespawnEvent`.

------------------------------------------------------------------------

# 5. Full Feature Parity and Behavioral Replication

This is one of the most important requirements.

MythicExpansion must reproduce the observable functionality,
configuration behavior, execution semantics, and practical user
experience of the selected Premium features as closely as technically
and legally possible.

It is not sufficient to create simplified substitutes when the complete
behavior can be implemented.

## 5.1 Feature parity requirements

For every requested feature:

1.  Reproduce its observable functionality.
2.  Reproduce configuration syntax wherever supported by the official
    extension API.
3.  Reproduce parameter names and accepted value types where verified.
4.  Reproduce default values where established by documentation or
    authorized reference testing.
5.  Reproduce execution timing and trigger semantics.
6.  Reproduce variable and placeholder resolution behavior.
7.  Reproduce targeting and filtering behavior.
8.  Reproduce error handling and configuration validation.
9.  Reproduce interactions with other MythicMobs mechanics.
10. Document unavoidable differences.

Do not invent undocumented behavior and claim it is identical.

## 5.2 YAML compatibility

Prioritize familiar MythicMobs-style YAML syntax and identifiers.

Use the historical identifiers listed in Section 3 as compatibility
targets. Where the current MythicMobs parser or public extension API
prevents exact native syntax, document the limitation and provide the
closest safe alternative.

Do not silently register conflicting identifiers or override official
components.

## 5.3 Behavioral specification

Before implementing each feature, write a behavioral specification
covering:

-   Input parameters.
-   Parameter types.
-   Default values.
-   Valid ranges.
-   Execution conditions.
-   Target resolution.
-   Origin resolution.
-   Event ordering.
-   Damage calculation.
-   Collision behavior.
-   Cancellation behavior.
-   Cooldown behavior.
-   Failure behavior.
-   Nested skill interactions.

## 5.4 Reference-based testing

Where authorized reference testing is available:

1.  Create a reference configuration.
2.  Establish its expected observable result.
3.  Create an equivalent MythicExpansion configuration.
4.  Run both in equivalent test environments.
5.  Compare results.
6.  Record discrepancies.
7.  Fix differences.
8.  Repeat until acceptance criteria are met.

Compare: - Damage output. - Entity targeting. - Projectile
trajectories. - Collision locations. - Skill execution order. - Variable
values. - AI state transitions. - World modification results. - GUI
operations. - Relevant error behavior.

Do not use unauthorized access, license circumvention, or proprietary
source redistribution as part of reference testing.

## 5.5 Compatibility levels

Every feature must have an explicit status:

-   **FULL:** Verified behavioral and configuration compatibility for
    the tested scope.
-   **HIGH:** Equivalent functionality with minor documented
    differences.
-   **PARTIAL:** Core functionality exists, but some behaviors are
    missing.
-   **UNSUPPORTED:** Not implemented.

Successful compilation alone is never sufficient to mark a feature FULL.

------------------------------------------------------------------------

# 6. Architecture

Use a modular architecture.

``` text
MythicExpansion/
├── core/
│   ├── registry/
│   ├── context/
│   ├── configuration/
│   ├── integration/
│   ├── compatibility/
│   ├── events/
│   └── utilities/
├── modules/
│   ├── skill-engine/
│   ├── math-engine/
│   ├── variable-engine/
│   ├── parameter-engine/
│   ├── targeter-engine/
│   ├── damage-engine/
│   ├── projectile-engine/
│   ├── raytrace-engine/
│   ├── ai-engine/
│   ├── scaling-engine/
│   ├── worldedit-integration/
│   └── gui-editor/
├── integrations/
│   ├── mythicmobs/
│   ├── paper/
│   ├── worldedit/
│   ├── fawe/
│   └── placeholderapi/
├── examples/
│   ├── mechanics/
│   ├── conditions/
│   ├── targeters/
│   ├── bosses/
│   └── items/
├── tests/
├── build.gradle
├── settings.gradle
└── README.md
```

Architecture requirements: - Independently structured modules. -
Interfaces and dependency injection where appropriate. - Centralized
component registry. - Dedicated MythicMobs compatibility adapters. -
Graceful degradation when optional dependencies are absent. -
Configuration reload support. - Detailed logging and diagnostics. -
Avoid unnecessary reflection and internal implementation classes.

The final repository structure may be adjusted to match the actual
Gradle multi-module design. Do not create artificial modules that add
complexity without value.

------------------------------------------------------------------------

# 7. Integration and Registration

Use official public MythicMobs extension APIs for registering:

-   Custom mechanics.
-   Custom conditions.
-   Custom targeters.
-   Relevant supported components.

Verify the actual API signatures and lifecycle for the selected
MythicMobs release.

Requirements: - Register components at the correct lifecycle stage. -
Validate parameters. - Avoid collisions with official component
identifiers. - Handle missing dependencies. - Handle plugin reload and
shutdown safely. - Avoid accessing unsupported internal classes. - Keep
version-specific behavior behind adapters.

Do not assume that APIs from older reference MythicMobs releases remain available in
current releases.

------------------------------------------------------------------------

# 8. Performance, Stability, and Security

This is a production server plugin.

Requirements: - No blocking file or network operations on the main
server thread. - Avoid excessive entity scans. - Use spatial
filtering. - Avoid unnecessary repeating tasks. - Cache compiled
expressions. - Prevent memory leaks. - Cancel tasks on plugin disable. -
Validate all user-supplied YAML values. - Handle unloaded worlds and
invalid entities. - Respect Paper thread-safety rules. - Protect
WorldEdit operations from abuse. - Provide configurable performance
limits. - Avoid unsafe asynchronous Bukkit/Paper API access. - Provide
meaningful error messages and diagnostics.

------------------------------------------------------------------------

# 9. Testing Strategy

Create automated tests for:

-   Expression parsing.
-   Placeholder resolution.
-   Parameter inheritance.
-   Targeter condition evaluation.
-   Damage calculations.
-   Damage modifiers.
-   Projectile bouncing.
-   Raytrace collision.
-   AI condition evaluation.
-   Scaling equations.
-   Configuration validation.
-   Registry conflicts.
-   Compatibility adapter behavior.

Create a Paper integration test environment using the actual target
dependencies.

For each feature, provide: - Unit tests. - Integration tests where
practical. - Example YAML. - Expected behavior. - Known limitations. -
Compatibility status.

Test real server behavior, not only isolated helper methods.

------------------------------------------------------------------------

# 10. Documentation and Examples

Deliver: 1. Complete Gradle project. 2. Complete Java source code. 3.
`plugin.yml`. 4. Default configuration. 5. Example mob configurations.
6. Example skills. 7. Example conditions. 8. Example targeters. 9.
Example items. 10. Unit tests. 11. Integration tests. 12. Developer
documentation. 13. Administrator documentation. 14. Installation guide.
15. Compatibility matrix. 16. Compiled plugin JAR.

Documentation must explain: - Installation. - Dependencies. - Supported
MythicMobs versions. - Supported Minecraft and Paper versions. - Every
mechanic and parameter. - Default values. - Examples. - Permissions. -
Performance considerations. - Known limitations. - Upgrade and migration
notes.

------------------------------------------------------------------------

# 11. Development Workflow

Work incrementally. Do not stop after producing a design document.

## Phase 0: Research and verification

-   Verify latest MythicMobs release.
-   Inspect public API documentation.
-   Inspect dependency metadata.
-   Verify Paper compatibility.
-   Create a compatibility matrix.
-   Define the first implementation scope.

## Phase 1: Core and skill engine

-   Project skeleton.
-   Component registration.
-   Core context and registry.
-   Math engine.
-   Variable resolver.
-   MetaSkill parameter system.
-   Custom origin.

Build and test before proceeding.

## Phase 2: Targeter, damage, and scaling

-   Targeter conditions.
-   Damage engine.
-   Damage modifiers.
-   Scaling equations.

Build and test before proceeding.

## Phase 3: Advanced mechanics and projectiles

-   Chain missile.
-   Raytrace.
-   Raytrace to location.
-   Projectile bounce.
-   Bounce callbacks.
-   Hit conditions.
-   WorldEdit and FAWE integration.

Build and test before proceeding.

## Phase 4: AI engine

-   DoNothingGoal.
-   FleeConditionalGoal.
-   NearestConditionalTargetGoal.
-   Additional advanced boss behaviors where feasible.

Build and test before proceeding.

## Phase 5: GUI editor

-   Main menu.
-   Mob browser.
-   Mob editor.
-   Item browser.
-   Item editor.
-   Enchantment and lore editing.
-   Safe YAML persistence.

Build and test before proceeding.

## Phase 6: Production release

-   Full integration testing.
-   Compatibility verification.
-   Performance optimization.
-   Security review.
-   Documentation.
-   Release JAR.

After each phase: 1. Build the project. 2. Run tests. 3. Report
completed features. 4. Report incomplete features. 5. Report
compatibility status. 6. Fix errors before proceeding.

------------------------------------------------------------------------

# 12. Mandatory Development Rules

1.  Do not create empty placeholder classes for unfinished features.
2.  Do not claim a mechanic works unless implemented and tested.
3.  Do not fabricate MythicMobs API methods.
4.  Verify every API method against the actual dependency.
5.  Prefer official public APIs.
6.  Never modify MythicMobs license checks.
7.  Never inject classes to bypass Premium restrictions.
8.  Do not redistribute proprietary source code or binaries.
9.  Independently implement equivalent functionality.
10. Document limitations and unsupported features.
11. Maintain compatibility through dedicated adapters.
12. Build after each major module.
13. Fix compilation errors before continuing.
14. Preserve user configuration and create backups before modifications.
15. Do not silently change established YAML semantics.
16. Do not mark a feature FULL without behavioral tests.

------------------------------------------------------------------------

# 13. Final Acceptance Criteria

MythicExpansion is considered ready for release only when:

-   It installs as a real plugin on the documented Paper server version.
-   It works alongside the documented MythicMobs Free version.
-   Every advertised mechanic is actually implemented.
-   Supported mechanics can be invoked from real MythicMobs YAML
    configurations.
-   Parameters are validated.
-   Integration tests pass on the target server.
-   Compatibility levels are honestly documented.
-   No feature is falsely advertised as fully compatible.
-   Performance is acceptable for production use.
-   Optional dependencies degrade gracefully.
-   The project builds reproducibly.
-   The source code and documentation are complete.
-   The compiled JAR is provided.

## Final mission

Deliver an independently implemented, modular, production-ready
MythicMobs extension that reproduces the observable behavior and
practical user experience of the specified MythicMobs Premium feature
set as closely as technically and legally possible.

Prioritize correctness, behavioral parity, compatibility, stability, and
maintainability over implementation speed or feature count.

Do not stop at planning. Implement, build, test, document, and deliver
the working plugin.
