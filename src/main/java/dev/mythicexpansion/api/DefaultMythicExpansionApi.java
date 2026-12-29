package dev.mythicexpansion.api;

import dev.mythicexpansion.core.debug.SkillTraceEngine;
import dev.mythicexpansion.core.integration.ModelHitboxSyncEngine;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.combat.CombatStateEngine;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Default implementation of the frozen {@link MythicExpansionApi} 4.0 contract.
 */
@ApiStability(level = ApiStability.Level.STABLE, since = "4.0")
public final class DefaultMythicExpansionApi implements MythicExpansionApi {

    private final String pluginVersion;
    private final ComponentRegistry componentRegistry;
    private final PackValidatorEngine packValidator;
    private final WeaponRegistry weaponRegistry;
    private final WeaponSkillEngine weaponSkillEngine;
    private final PinEngine pinEngine;
    private final CombatStateEngine combatStateEngine;
    private final SkillTraceEngine skillTraceEngine;
    private final EngineProfiler engineProfiler;
    private final ModelHitboxSyncEngine modelHitboxSyncEngine;

    public DefaultMythicExpansionApi(
            String pluginVersion,
            ComponentRegistry componentRegistry,
            PackValidatorEngine packValidator,
            WeaponRegistry weaponRegistry,
            WeaponSkillEngine weaponSkillEngine,
            PinEngine pinEngine,
            CombatStateEngine combatStateEngine,
            SkillTraceEngine skillTraceEngine,
            EngineProfiler engineProfiler,
            ModelHitboxSyncEngine modelHitboxSyncEngine
    ) {
        this.pluginVersion = pluginVersion == null ? "4.0" : pluginVersion;
        this.componentRegistry = componentRegistry;
        this.packValidator = packValidator;
        this.weaponRegistry = weaponRegistry;
        this.weaponSkillEngine = weaponSkillEngine;
        this.pinEngine = pinEngine;
        this.combatStateEngine = combatStateEngine;
        this.skillTraceEngine = skillTraceEngine;
        this.engineProfiler = engineProfiler;
        this.modelHitboxSyncEngine = modelHitboxSyncEngine;
    }

    @Override
    public String apiVersion() {
        return API_VERSION;
    }

    @Override
    public String pluginVersion() {
        return pluginVersion;
    }

    @Override
    public ComponentRegistry componentRegistry() {
        return componentRegistry;
    }

    @Override
    public PackValidatorEngine packValidator() {
        return packValidator;
    }

    @Override
    public WeaponRegistry weaponRegistry() {
        return weaponRegistry;
    }

    @Override
    public WeaponSkillEngine weaponSkillEngine() {
        return weaponSkillEngine;
    }

    @Override
    public PinEngine pinEngine() {
        return pinEngine;
    }

    @Override
    public CombatStateEngine combatStateEngine() {
        return combatStateEngine;
    }

    @Override
    public SkillTraceEngine skillTraceEngine() {
        return skillTraceEngine;
    }

    @Override
    public EngineProfiler engineProfiler() {
        return engineProfiler;
    }

    @Override
    public ModelHitboxSyncEngine modelHitboxSyncEngine() {
        return modelHitboxSyncEngine;
    }

    @Override
    public Set<String> frozenStableComponentIds() {
        if (componentRegistry == null) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (ComponentDescriptor d : componentRegistry.listAll()) {
            ids.add(d.canonicalName());
        }
        return Collections.unmodifiableSet(ids);
    }
}
