# MythicExpansion

**MythicExpansion** is an independent, modular Paper server plugin that extends **MythicMobs Free** (`5.14.0`) with advanced mathematical expressions, scoped variables, isolated MetaSkill parameters, custom execution origins, inline targeter conditions, elemental damage systems & dynamic `mxOnDamaged` auras, configurable mob scaling equations (`base`/`v`, `level`/`l`), bouncing/homing projectiles, chain missiles, raytracing, optional WorldEdit/FAWE cuboid mechanics, Paper-native custom AI goals, boss phase & threat controllers, and an async inventory-based GUI editor with safe YAML persistence.

## Verified Environment
- **Minecraft / Paper**: `26.3` (`io.papermc.paper:paper-api:26.3.build.277-stable`)
- **MythicMobs Free**: `5.14.0` (`io.lumine:Mythic-Dist:5.14.0`)
- **Java**: OpenJDK `25`
- **Build System**: Gradle `9.2.1` (Wrapper included)
- **Optional Integrations**: `PlaceholderAPI`, `WorldEdit 7.4+`, `FastAsyncWorldEdit`

## Core Principles
- Uses **only** supported public MythicMobs and Paper APIs (zero NMS, zero MythicMobs JAR modifications, zero license bypasses).
- Never silently overrides built-in MythicMobs identifiers; all components are registered cleanly via `MythicMechanicLoadEvent`, `MythicConditionLoadEvent`, `MythicTargeterLoadEvent`, and `MythicPlaceholdersLoadEvent`.
- Optional dependencies degrade gracefully with clear diagnostics.
- Asynchronous saves with automatic timestamped backups and unknown-field preservation on every GUI YAML edit.

## Quick Build & Test
```bash
./gradlew build
```
Output JAR: `build/libs/MythicExpansion-1.1.0.jar`

## Documentation & Examples
- [Compatibility Matrix](docs/COMPATIBILITY_MATRIX.md)
- [Behavioral Specifications](docs/BEHAVIORAL_SPECIFICATIONS.md)
- [Administrator Guide](docs/ADMIN_GUIDE.md)
- [Developer Guide](docs/DEVELOPER_GUIDE.md)
- Example YAML Packs: `examples/mobs/`, `examples/skills/`, `examples/items/`
