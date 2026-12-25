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
Output JAR: `build/libs/MythicExpansion-2.0.0.jar`

## Documentation & Examples
- [Sổ Tay Wiki & Hướng Dẫn Tiếng Việt](docs/WIKI_HUONG_DAN_TIENG_VIET.md)
- [Master Specification](docs/MythicExpansion_Master_Specification.md)
- [Premium Parity Gap Analysis (5.14.0 Addendum)](docs/MythicExpansion_Premium_Parity_Gap_Analysis.md)
- [Compatibility Matrix & 5.14.0 Parity Audit](docs/COMPATIBILITY_MATRIX.md)
- [Behavioral Specifications](docs/BEHAVIORAL_SPECIFICATIONS.md)
- [Administrator Guide](docs/ADMIN_GUIDE.md)
- [Developer Guide](docs/DEVELOPER_GUIDE.md)
- Example YAML Packs: `examples/mobs/`, `examples/skills/`, `examples/items/`, `examples/drops/`, `examples/conditions/`
