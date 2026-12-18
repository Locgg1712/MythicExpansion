# MythicExpansion Behavioral Specifications

This document captures the pre-implementation behavioral specifications required by Section 5.3 of `MythicExpansion_Master_Specification.md`.

## 1. Expression & Variable Engine (`mxMath`, `<mx.math.*>`, `<mx.var.*>`)
- **Input parameters**: `var`/`variable`/`name` (String, required), `scope` (`caster`|`target`|`global`, default `caster`), `expr`/`expression`/`value` (String, default `0`), `type` (`double`|`float`|`int`, default `double`), `default`/`fallback` (double, default `0.0`).
- **Evaluation semantics**:
  - Placeholder substitution runs up to 6 passes (`<scope.key|default>`, optional PlaceholderAPI `%...%`, inline `$[...]`).
  - Operator precedence: `()` > `^` (right-associative) > unary `+`/`-` > `*`/`/`/`%` > `+`/`-`.
  - Division or modulo by zero (`|divisor| < 1e-12`) returns configured `math.division-by-zero-fallback` (default `0.0`) rather than `NaN`/`Infinity`.
  - Expressions longer than `math.max-expression-length` or deeper than `math.max-ast-depth` fail safely with `ExpressionException` diagnostics.
- **Caching**: Compiled ASTs are cached in a synchronized LRU cache bounded by `math.cache-max-size`.

## 2. MetaSkill Parameters & Custom Origin (`mxSkill`, `mxOrigin`)
- **Input parameters (`mxSkill`)**: `skill`/`s` (String, required), `params`/`parameters`/`p` (comma-separated `k=v` list), `inherit`/`inheritParams` (boolean, default `true`), `origin`/`origintype` (`CASTER`|`CASTER_EYE`|`TARGET`|`TARGET_EYE`|`EXPLICIT`|`CURRENT`), `originWorld`, `ox`/`oy`/`oz`, `forward`/`side`/`up`.
- **Isolation & inheritance**:
  - Child skill runs on a `deepClone()` of `SkillMetadata` with a new immutable `ParameterScope`.
  - Child overrides parent keys locally; parent scope is never mutated.
  - Maximum nesting depth is 32 to prevent infinite recursion.

## 3. Targeter Inline Conditions (`@mxFiltered`, `@mxEntitiesInRadius`, `@mxLocationsInRadius`)
- **Input parameters**: `radius`/`r` (double, default `16.0`, clamped to safe limits), `conditions`/`cond`/`c` (boolean expression supporting `AND`/`&&`, `OR`/`||`, `!`/`NOT`, parentheses), `limit`/`max` (int, default `64`), `sort` (`nearest`|`farthest`|`lowest_health`|`highest_health`|`none`), `includeCaster` (boolean, default `false`).
- **Supported predicates**: `isLiving`, `isPlayer`, `isMob`, `isMythicMob`, `health<op><val>`, `healthPercent<op><val>`, `distance<op><val>`, `hasPermission:<perm>`, `entityType:<type>`, `inBiome:<biome>`, `onGround`, `inWater`, `onFire`, `y<op><val>`, `expr:<mathComparison>`.

## 4. Elemental Damage Engine (`mxDamage`)
- **Input parameters**: `amount`/`a` (expression, default `1.0`), `element`/`type`/`e` (String, default `PHYSICAL`), `multiplier`/`m` (expression, default `1.0`), `critChance`/`cc` (0.0..1.0, default `0.0`), `critMultiplier`/`cm` (double, default config `1.5`), `ignoreArmor`/`ia` (boolean, default `false`), `preventImmunity`/`pi` (boolean, default `false`), `preventKnockback`/`pk` (boolean, default `false`).
- **Calculation order**:
  1. `base = max(0, amount) * max(0, multiplier)`
  2. If element is in target's immunity set -> final damage `0.0`, absorbed `0.0`, blocked `true`.
  3. Apply elemental resistance multiplier (`resistanceMultiplier`, default `1.0`; `< 1.0` reduces damage, `> 1.0` amplifies vulnerability).
  4. Apply critical hit roll (`critMultiplier` if triggered).
  5. Subtract elemental absorption shield (`min(damage, absorption)`), tracking absorbed amount.
  6. Apply final damage through Bukkit/Paper entity damage with a thread-local re-entrancy guard (`DamageEventGuard`) to prevent recursive event loops.

## 5. Scaling Equations (`MobScalingListener`)
- **Trigger**: `MythicMobSpawnEvent` (respects cancellation).
- **Variables**: `base`, `level`, `power`, `health`, `damage`, `armor`.
- **Clamping**: Evaluated values are clamped to `[min-health, max-health]` and `[min-damage, max-damage]`.

## 6. Bouncing Projectiles (`mxProjectile`)
- **Parameter aliases**: `bounces`/`bounce` (int, default `0`), `onBounceSkill`/`onbounce` (String), `hitConditions`/`conditions`/`cond` (String), `onHitSkill`/`onhit`, `onTickSkill`/`ontick`, `onEndSkill`/`onend`, `velocity`/`v` (double, default `1.5`), `gravity`/`g` (double, default `0.03`), `restitution`/`elasticity` (double, default `0.85`), `velocityRetention` (double, default `0.95`), `range`/`maxRange` (double, default `48.0`), `lifetime`/`maxDuration` (int ticks, default `100`), `pierce`/`piercing` (int, default `0`), `homing` (boolean, default `false`), `homingStrength` (double, default `0.2`), `homingRadius` (double, default `12.0`), `targetSwitch` (boolean, default `false`), `bounceEntities` (boolean, default `false`), `damage`/`amount` (expression, default `0.0`), `element` (String, default `PHYSICAL`), `particle` (String, default `CRIT`), `hitRadius` (double, default `0.6`).
- **Bounce reflection**: On solid block collision, velocity reflects along the hit `BlockFace` normal: `v' = (v - 2*(v·n)*n) * restitution * velocityRetention`. Decrements remaining bounces and fires `onBounceSkill` at the impact location.

## 7. Chain Missile (`mxChainMissile`)
- **Input parameters**: `maxChains`/`chains`/`bounces` (int, default `4`), `radius`/`chainRadius` (double, default `10.0`), `delay`/`chainDelay` (int ticks, default `4`), `damage`/`amount` (expression, default `10.0`), `falloff`/`damageFalloff` (double, default `0.85`), `maxDistance`/`range` (double, default `40.0`), `element` (String, default `LIGHTNING`), `onHitSkill`/`onhit`, `hitConditions`/`conditions`/`cond`, `particle` (String, default `ELECTRIC_SPARK`), `excludeCaster` (boolean, default `true`), `allowRehit` (boolean, default `false`).
- **Execution semantics**: Hits initial target, schedules subsequent hops after `delay` ticks, multiplies damage by `falloff` per hop, excludes already-visited entities unless `allowRehit=true`, stops when no valid target exists within `radius` or `maxDistance` is exceeded.

## 8. Raytrace & RaytraceTo (`mxRaytrace`, `mxRaytraceTo`)
- **Input parameters**: `range`/`maxRange` (double, default `32.0`), `width`/`rayWidth` (double, default `0.5`), `step`/`stepSize` (double, default `0.25`), `penetrate`/`pierce` (boolean, default `false`), `maxTargets` (int, default `1`), `stopOnBlock` (boolean, default `true`), `conditions`/`hitConditions`/`cond` (String), `onHitSkill`/`onhit`, `onBlockHitSkill`/`onblock`, `particle` (String, default `FLAME`), `damage`/`amount` (expression, default `0.0`), `element` (String, default `PHYSICAL`).
- **Collision**: Marches from origin along normalized direction (caster look vector for `mxRaytrace`, vector toward target location for `mxRaytraceTo`), checking solid blocks and spatial entity hitboxes expanded by `rayWidth`.

## 9. WorldEdit / FAWE Mechanics (`mxPasteSchematic`, `mxWeReplace`)
- **Safety limits**: Every operation passes through `WorldEditOperationLimiter` checking enabled flag, radius limit, estimated block volume `<= max-blocks-per-operation`, and per-caster cooldown `>= min-cooldown-millis`.
- **Degradation**: If WorldEdit/FAWE is not installed, returns `SkillResult.MISSING_COMPATIBILITY` with a clear log warning instead of throwing `NoClassDefFoundError`.

## 10. Custom AI Goals (`mxAiGoal`) & Boss Phases (`mxBossPhase`)
- **Goals**:
  - `doNothing`/`nothing`: Suspends selected AI goal types for a configurable duration while condition holds, safely restoring control on expiry.
  - `fleeConditional`/`fleeIf`: Moves mob away from nearest entity matching condition within detection range.
  - `nearestConditionalTarget`/`nearestIf`: Sets mob attack target to highest-priority / nearest valid entity matching condition, respecting blacklist and faction rules.
- **Implementation**: Built on Paper's official `Bukkit.getMobGoals()` API (`Goal<Mob>`) — no NMS required.

## 11. GUI Editor, Spawner Editor & Safe YAML Persistence (`/mx`)
- **Commands**: `/mx`, `/mx menu`, `/mx mobs browse|edit`, `/mx items browse|edit`, `/mx spawners browse|edit`, `/mx reload`, `/mx debug [registry]`, `/mx version`.
- **Persistence safety**: Always creates a timestamped backup under `plugins/MythicExpansion/backups/` before writing, updates only edited YAML keys while preserving unknown keys and sibling definitions, validates modified values before writing (including `SpawnerValidator` for every `MythicSpawner` field), and requires GUI confirmation before destructive operations.

## 12. Dynamic Item Attributes (`ItemAttributeEngine`, P-005 & P-006)
- **Trigger**: `MythicMobItemGenerateEvent`.
- **Syntax**: Any expression/placeholder under `Attributes.<Slot>.<Attribute>` or `MythicExpansion.Attributes.<Slot>.<Attribute>` (optional trailing operation keyword `ADD`, `ADD_SCALAR`/`PERCENT`, `MULTIPLY`/`MULTIPLY_SCALAR_1`).
- **Context**: Resolves `<item.droplevel>` (and legacy `<item.level>`), `<drop.level>`, `<drop.amount>`, `<drop.bias>`, `<caster.*>`, and `<trigger.*>`, clamping values to `[-10000, 10000]` and applying deterministic `NamespacedKey`-scoped Paper `AttributeModifier`s without duplication.

## 13. Dynamic Drop Table Amounts (`mxDrop` / `mxMathDrop`, P-007 & P-008)
- **Registration**: `MythicDropLoadEvent` (`IItemDrop`).
- **Parameters**: `item`/`i` (MythicItem), `material`/`m` (Bukkit material fallback), `amount`/`a` (math/placeholder expression, default `1`), `min` (default `0`), `max` (default `64`), `chance`/`c` (expression in `[0, 1]`, default `1.0`).
- **Safety**: Non-finite/negative/div-by-zero results clamp safely to `[min, max]`; returns `null` when chance fails or final amount `<= 0`.

## 14. Targeter-Derived Origins (`origin=@targeter`, P-016) & Bounds Targeter (`@mxBound`)
- **`origin=@targeter`**: Supported on `mxSkill` and `mxOrigin` with `originMode` (`FIRST`|`NEAREST`|`FARTHEST`|`RANDOM`|`ALL`), `onEmptyOrigin` (`FALLBACK_CURRENT`|`FALLBACK_CASTER`|`CANCEL`), `sameWorld`/`requireSameWorld`, yaw/pitch inheritance, and Cartesian + directional (`forward`/`side`/`up`) offsets.
- **`@mxBound` / `@mxBounds`**: Supports `shape` (`cuboid`|`sphere`|`cylinder`), explicit corners `x1/y1/z1` & `x2/y2/z2`, `radius`, `height`, inclusive boundary checks, world-mismatch guard, and inline boolean conditions.
