# MythicExpansion Administrator Guide

## Requirements
- **Server**: Paper `26.3` (verified on `26.3.build.277-stable`, compatible with Paper 1.21.1–26.3 where Java 25 / API matches)
- **Java**: OpenJDK `25`
- **Required Dependency**: MythicMobs Free `5.14.0`
- **Optional Dependencies** (auto-detected, graceful degradation when absent):
  - `PlaceholderAPI` (`2.11.6+`)
  - `WorldEdit` (`7.4.6+`) or `FastAsyncWorldEdit`

## Installation
1. Install **MythicMobs Free 5.14.0** in `plugins/`.
2. Drop `MythicExpansion-1.0.0.jar` into `plugins/`.
3. Restart the server (do not use `/reload`).
4. Review and customize `plugins/MythicExpansion/config.yml`.
5. Run `/mx version` and `/mx debug` to confirm all modules and optional integrations are detected.

## Commands & Permissions

| Command | Permission | Description |
| --- | --- | --- |
| `/mx` / `/mx menu` | `mythicexpansion.gui.menu` | Opens the main inventory GUI |
| `/mx mobs browse [query]` | `mythicexpansion.gui.mobs.browse` | Opens the searchable, paginated MythicMobs browser |
| `/mx mobs edit <mob>` | `mythicexpansion.gui.mobs.edit` | Opens the safe YAML editor GUI for a MythicMob |
| `/mx items browse [query]` | `mythicexpansion.gui.items.browse` | Opens the searchable, paginated MythicItems browser |
| `/mx items edit <item>` | `mythicexpansion.gui.items.edit` | Opens the safe YAML editor GUI for a MythicItem |
| `/mx spawners browse [query]` | `mythicexpansion.gui.spawners.browse` | Opens the searchable, paginated MythicSpawners browser |
| `/mx spawners edit <spawner>` | `mythicexpansion.gui.spawners.edit` | Opens the validated MythicSpawner editor GUI |
| `/mx reload` | `mythicexpansion.reload` | Reloads and validates `config.yml` |
| `/mx debug [registry]` | `mythicexpansion.debug` | Displays active modules, integrations, cache stats, or Compatibility Registry entries |
| `/mx version` | `mythicexpansion.use` | Displays plugin version, server target, and compatibility info |

## Performance & Security Limits (`config.yml`)
- **Math Cache**: `math.cache-max-size` (default `2048`), `math.max-expression-length` (`512`), `math.max-ast-depth` (`64`).
- **Projectiles**: `projectiles.max-active-projectiles` (`256`), `projectiles.max-bounces-limit` (`20`), `projectiles.max-lifetime-ticks` (`400`), `projectiles.max-range-limit` (`128.0`), `projectiles.max-chain-targets-limit` (`32`).
- **Raytrace**: `raytrace.max-range-limit` (`128.0`), `raytrace.max-targets-limit` (`64`).
- **WorldEdit / FAWE**: `worldedit.max-blocks-per-operation` (`50000`), `worldedit.max-radius` (`32`), `worldedit.min-cooldown-millis` (`1000`).
- **GUI Safe Persistence**: Every save writes a timestamped backup into `plugins/MythicExpansion/backups/` (pruned to `gui.max-backups-per-file`, default `10`) and preserves unknown YAML keys untouched.

## Upgrade & Migration Notes
- MythicExpansion uses canonical `mx*` component names (`mxDamage`, `mxSkill`, `mxProjectile`, `mxChainMissile`, `mxRaytrace`, `mxRaytraceTo`, `mxPasteSchematic`, `mxWeReplace`, `mxAiGoal`, `mxBossPhase`, `@mxEntitiesInRadius`, `mxCapable`, `mxExpr`) so your configs never collide with official MythicMobs built-ins across upgrades.
- Example YAML packs are provided in `examples/` and can be copied into `plugins/MythicMobs/` directly.
