package dev.mythicexpansion.api;

import dev.mythicexpansion.core.debug.SkillTraceEngine;
import dev.mythicexpansion.core.integration.ModelHitboxSyncEngine;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.combat.CombatStateEngine;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;

import java.util.Set;

/**
 * Frozen MythicExpansion 4.0 public extension API facade.
 * Provides stable read/integration access to core registries, validation, combat, tracing,
 * profiling, pins, weapons, and BetterModel bone-hitbox synchronization.
 */
@ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
public interface MythicExpansionApi {

    String API_VERSION = "4.0";

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    String apiVersion();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    String pluginVersion();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    ComponentRegistry componentRegistry();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    PackValidatorEngine packValidator();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    WeaponRegistry weaponRegistry();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    WeaponSkillEngine weaponSkillEngine();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    PinEngine pinEngine();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    CombatStateEngine combatStateEngine();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    SkillTraceEngine skillTraceEngine();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    EngineProfiler engineProfiler();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    ModelHitboxSyncEngine modelHitboxSyncEngine();

    @ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
    Set<String> frozenStableComponentIds();
}
