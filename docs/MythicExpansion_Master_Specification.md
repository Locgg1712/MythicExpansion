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

## Initial target

-   MythicMobs: latest stable release available when development begins.
-   Initial reference baseline: MythicMobs 5.14.0, subject to
    verification.
-   Minecraft: 26.3, subject to actual compatibility of the selected
    MythicMobs release.
-   Server: Paper.
-   Language: Java.
-   Build: Gradle.
-   Java toolchain: determine from the actual Paper and MythicMobs
    runtime requirements.

Do not assume that the initial baseline remains the latest release.
Before implementation:

1.  Check the latest stable MythicMobs release.
2.  Inspect its changelog.
3.  Inspect official developer documentation.
4.  Verify the dependency coordinates and repository.
5.  Inspect the public API and component registration mechanism.
6.  Verify compatibility with the selected Paper API and Minecraft
    version.
7.  Record the exact tested versions in a compatibility matrix.

## Reference resources

-   MythicMobs API: https://wiki.mythiccraft.io/mythicmobs/API
-   MythicMobs changelogs:
    https://wiki.mythiccraft.io/mythicmobs/changelogs/Changelogs
-   MythicMobs releases:
    https://hangar.papermc.io/Lumine/MythicMobs/versions/
-   Paper developer documentation: https://docs.papermc.io/paper/dev/
-   GitHub MythicMobs topic: https://github.com/topics/mythicmobs

Never invent API methods, dependency coordinates, or compatibility
claims. Verify them against the actual dependency.

------------------------------------------------------------------------

# 3. Premium Feature Inventory to Reimplement

The following inventory is based on the supplied analysis of MythicMobs
5.3.3 Premium. Treat it as a historical feature specification, not proof
that every behavior or implementation remains unchanged in current
MythicMobs versions.

## A. Advanced skill, formula, and variable system

Implement equivalent functionality for:

1.  Mathematical expressions in numeric parameters.
2.  Numeric placeholders and variables.
3.  Integer, float, and double expression resolution.
4.  Dynamic MetaSkill parameters.
5.  Passing parameters from parent skills to child skills.
6.  Custom skill execution origin.
7.  Inline conditions inside targeters.
8.  Custom damage types/elements.
9.  Custom damage modifiers in damage-related mechanics.
10. Configurable mob damage and health scaling equations.

### Expression engine

Support: - Addition, subtraction, multiplication, division, modulo. -
Exponentiation. - Parentheses. - Common mathematical functions. -
Variables and placeholders. - Safe evaluation. - Division-by-zero
handling. - Invalid-expression diagnostics. - Compiled-expression
caching.

Illustrative examples:

``` yaml
- damage{amount="<caster.level>*10"} @target
- damage{amount="(20+<caster.level>*5)"} @target
- damage{amount="sqrt(health)*2"} @target
```

These examples are illustrative. Verify actual placeholder names and
parsing rules before claiming compatibility.

### Variable and placeholder resolver

Support: - Integer, float, and double values. - Caster variables. -
Target variables. - Skill metadata variables. - PlaceholderAPI
integration when installed. - Nested expression evaluation. - Default
values. - Safe type conversion.

### MetaSkill parameter system

Support: - Named parameters. - Dynamic parameter values. - Parameter
inheritance. - Parameter overrides. - Validation. - Nested MetaSkills. -
Context isolation to prevent unintended variable leakage.

### Custom origin system

Support: - Caster origin. - Target origin. - Explicit location origin. -
Offset origin. - Directional origin. - Configurable origin resolution.

### Targeter conditions

Support: - Multiple conditions. - AND/OR logic. - Negation. - Entity and
location conditions. - Distance filtering. - Permission filtering. -
Health filtering. - Custom extension conditions.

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

## F. GUI management and editing

Provide an inventory-based GUI editor with commands:

-   `/mx`
-   `/mx menu`
-   `/mx mobs browse`
-   `/mx mobs edit`
-   `/mx items browse`
-   `/mx items edit`
-   `/mx reload`
-   `/mx debug`
-   `/mx version`

Features: - Browse existing mobs. - Browse existing items. - Edit
supported mob properties. - Edit supported item properties. - Edit
enchantments. - Edit lore. - Edit attributes. - Search and pagination. -
Permission checks. - Configuration validation. - Safe save operations. -
Confirmation before destructive actions.

Requirements: - Do not overwrite MythicMobs files without backups. -
Preserve unknown YAML fields. - Avoid corrupting formatting or unrelated
configuration. - Clearly identify unsupported properties. - Do not claim
that every MythicMobs property is editable unless implemented.

Use `/mx` commands to avoid conflicts with official MythicMobs commands.

------------------------------------------------------------------------

# 4. Additional Advanced Features

In addition to the historical Premium feature inventory, design the
architecture to support further advanced capabilities.

## Advanced damage system

Potential damage types: - FIRE - ICE - WATER - LIGHTNING - EARTH -
WIND - VOID - PHYSICAL - User-defined elements

Features: - Custom damage types. - Damage multipliers. - Damage
resistance. - Damage immunity. - Damage absorption. - Critical damage. -
Damage source tracking. - Attacker and victim metadata. - Damage events.

Illustrative configuration:

``` yaml
- damage{amount=100;element=FIRE} @target
- damage{amount=50;element=ICE;multiplier=1.5} @target
```

Integrate safely with Minecraft's native damage system and other
plugins. Prevent recursive damage-event loops and unintended double
application.

## Advanced projectile system

Potential additional capabilities: - Homing projectiles. - Piercing. -
Target switching. - Custom trajectories. - Projectile lifetime and
range. - Collision filters. - Custom visual trails.

## Advanced boss AI

Potential additional capabilities: - Boss phases. - Threat tables. -
Conditional targeting. - Behavior states. - Phase transitions based on
health, time, or events.

These are additional roadmap features and must not be represented as
historical Premium features unless verified.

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

Do not assume that APIs from MythicMobs 5.3.3 remain available in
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
