# MythicExpansion

**MythicExpansion v2.0.0** is an independent, modular Paper server plugin that extends **MythicMobs Free** (`5.14.0`) with safe mathematical expressions, scoped variables, dynamic item attributes (`MythicMobItemGenerateEvent`), dynamic drop table amounts (`mxDrop`), isolated MetaSkill parameters with defaults & inheritance, `mxVarSkill`, `mxExec`, targeter-derived execution origins (`origin=@targeter`), inline targeter conditions & `@mxBound` geometric targeters, elemental damage systems with `bonusDamage`/`bonusDamageModifiers`/`tags` & `mxOnDamaged` auras, per-world & multi-stat mob scaling equations (`scaling.worlds`), bouncing/homing projectiles (`stopConditions`/`blockConditions`), orbitals, curving missiles, chain missiles, raytracing, terminable auras (`onAttack`/`onShoot`/`onDeath`/`rebound`), optional WorldEdit/FAWE cuboid mechanics, 5 Paper-native conditional AI goals (`mxGoToIf` included), boss phase & threat controllers, **Custom YAML Menus (`mxOpenMenu`)**, **Native MC 26.3 Dialogs (`mxDialog`)**, **CommandSkills (`mxCommandSkill`)**, `/mx convert`, and an async inventory-based GUI editor for Mobs, Items, and Spawners.

## Verified Environment
- **Minecraft / Paper**: `26.3` (`io.papermc.paper:paper-api:26.3.build.277-stable`)
- **MythicMobs Free (Baseline)**: `5.14.0` (`io.lumine:Mythic-Dist:5.14.0`)
- **Java**: OpenJDK `25`
- **Build System**: Gradle `9.2.1` (Wrapper included)
- **Optional Integrations**: `PlaceholderAPI`, `WorldEdit 7.4+`, `FastAsyncWorldEdit`

## Core Principles
- Uses **only** supported public MythicMobs and Paper APIs (zero NMS, zero MythicMobs JAR modifications, zero license bypasses).
- Never silently overrides built-in MythicMobs identifiers; all components are registered cleanly via `MythicMechanicLoadEvent`, `MythicConditionLoadEvent`, `MythicTargeterLoadEvent`, `MythicDropLoadEvent`, `MythicPlaceholdersLoadEvent`, and `MythicMobItemGenerateEvent`.
- Optional dependencies degrade gracefully with clear diagnostics.
- Asynchronous saves with automatic timestamped backups and unknown-field preservation on every GUI YAML edit.

## Quick Build & Test
```bash
./gradlew build
```
Output JAR: `build/libs/MythicExpansion-3.0.0.jar` (release copy: `releases/MythicExpansion-3.0.0.jar`, `folia-supported: true`)

## What's New in v3.0.0 (`T-01` → `T-15` Clean-Room Parity + Folia)
- **10/10 Conditional AI Goals (`T-01`):** Added `mxMeleeIf`, `mxArrowIf`, `mxBowIf`, `mxCrossbowIf`, and `mxMoveWithinIf` alongside the existing 5 goals.
- **Zero-NMS AI Performance (`T-02`):** `AdaptiveAiThrottle` + `AsyncAiSnapshotExecutor` (bounded daemon worker pool, configurable under `ai.adaptive-throttling`).
- **General Targeter Wrapper (`T-03`):** `@mxFilter{targeter=@...;conditions="...";fallback=@...;sudoParent;sudoOwner;sudoTrigger;sort;limit}`.
- **Pack Converter & Source-Pack Compiler (`T-04`):** `packinfo.yml` `MythicMobsPremium` dependency stripping + `/mx convert compile [packName]`.
- **6 Dedicated Common Mechanics (`T-05`):** `mxHeal`, `mxPotion`, `mxParticle`, `mxSound`, `mxTeleport`, `mxVelocity` with inline math and origin support.
- **Dialog & Menu v3 (`T-06`, `T-07`):** `DIALOG_LIST`, `SERVER_LINKS`, `body-items`, `SELECT` dropdowns, `MxDialogOpenEvent`/`MxDialogClickEvent`, conditional lore (`?cond::text` & `lore-sections`), and live `refresh-interval-ticks`.
- **Aura v3 (`T-08`):** `deep=true` recursive child termination, `GLOW`/`FLY`/`STUN`/`FEAR`/`STAT`/`CHUNK_LOAD` components, and 6 new hooks (`onBlockBreak`, `onBlockPlace`, `onInteract`, `onLeftClick`, `onChat`, `onPlayerInput`).
- **Item Stats & MC 26.3 Components Editors (`T-09`):** New GUI submenus + CLI quick-edit `/mx items edit <item> <lore|enchants|stats|components>`.
- **Console CommandSkills & Dynamic Stats (`T-10`, `T-11`):** `player-only: false` (`@p` / player name / command-block targeting), `MythicExpansion.DynamicOptions` on mobs, and `MythicExpansion.Components` (`CustomModelData`, `MaxStackSize`).
- **Next-Gen Systems (`T-12`–`T-14`):** `mxBullet` (3D `ItemDisplay`/`TextDisplay` raycast bullets), `mxCamera` (`/mx camera` cinematic paths), and `mxPin` + `@mxEntitiesNearPin` / `@mxBlocksInPinRegion` (`/mx pin`).
- **Folia Support (`T-15`):** `SchedulerAdapter` auto-detecting Folia/Paper + `folia-supported: true` in `plugin.yml`.

## Documentation & Examples
- [Sổ Tay Wiki & Hướng Dẫn Tiếng Việt](docs/WIKI_HUONG_DAN_TIENG_VIET.md)
- [Master Specification](docs/MythicExpansion_Master_Specification.md)
- [Premium Parity Gap Analysis (5.14.0 Addendum)](docs/MythicExpansion_Premium_Parity_Gap_Analysis.md)
- [Compatibility Matrix & 5.14.0 Parity Audit](docs/COMPATIBILITY_MATRIX.md)
- [Premium vs v3.0.0 Full Parity Audit (58 Bytecode Gates)](docs/PREMIUM_PARITY_AUDIT_V2.md)
- [Behavioral Specifications](docs/BEHAVIORAL_SPECIFICATIONS.md)
- [Administrator Guide](docs/ADMIN_GUIDE.md)
- [Developer Guide](docs/DEVELOPER_GUIDE.md)
- Example YAML Packs: `examples/mobs/`, `examples/skills/`, `examples/items/`, `examples/drops/`, `examples/conditions/`
