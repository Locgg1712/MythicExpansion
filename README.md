# MythicExpansion

**MythicExpansion** is an independent, modular Paper server plugin that extends **MythicMobs Free** (`5.14.0`) with safe mathematical expressions, scoped variables, dynamic item attributes (`MythicMobItemGenerateEvent`), dynamic drop table amounts (`mxDrop`), isolated MetaSkill parameters with defaults & inheritance, targeter-derived execution origins (`origin=@targeter`), inline targeter conditions & `@mxBound` geometric targeters, elemental damage systems with ordered modifiers & `mxOnDamaged` auras, configurable mob scaling equations (`base`/`v`, `level`/`l`), bouncing/homing projectiles, chain missiles, raytracing, optional WorldEdit/FAWE cuboid mechanics, Paper-native custom AI goals, boss phase & threat controllers, and an async inventory-based GUI editor for Mobs, Items, and Spawners.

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
Output JAR: `build/libs/MythicExpansion-1.1.0.jar`

## Documentation & Examples
- [Sổ Tay Wiki & Hướng Dẫn Tiếng Việt](docs/WIKI_HUONG_DAN_TIENG_VIET.md)
- [Master Specification](docs/MythicExpansion_Master_Specification.md)
- [Premium Parity Gap Analysis (5.14.0 Addendum)](docs/MythicExpansion_Premium_Parity_Gap_Analysis.md)
- [Compatibility Matrix & 5.14.0 Parity Audit](docs/COMPATIBILITY_MATRIX.md)
- [Behavioral Specifications](docs/BEHAVIORAL_SPECIFICATIONS.md)
- [Administrator Guide](docs/ADMIN_GUIDE.md)
- [Developer Guide](docs/DEVELOPER_GUIDE.md)
- Example YAML Packs: `examples/mobs/`, `examples/skills/`, `examples/items/`, `examples/drops/`, `examples/conditions/`
