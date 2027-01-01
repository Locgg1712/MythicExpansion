package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;

import java.util.UUID;
import java.util.function.Function;

/**
 * Shared service registry bound during plugin enable/registration and cleared on disable,
 * enabling MythicMobs {@code 5.14+} class-based {@code @MythicPlaceholder} instances
 * (constructed via reflection with only {@code GenericPlaceholderArguments}) to access
 * MythicExpansion runtime engines cleanly without deprecated factory lambdas.
 */
public record MxPlaceholderServices(
        VariableResolver variableResolver,
        Function<UUID, String> bossPhaseLookup,
        AiAndBossEngine aiAndBossEngine,
        DamageEngine damageEngine,
        WeaponRegistry weaponRegistry,
        WeaponSkillEngine weaponSkillEngine,
        WeaponCooldownManager weaponCooldownManager,
        AuraEngine auraEngine
) {
    private static volatile MxPlaceholderServices active;

    public static void bind(MxPlaceholderServices services) {
        active = services;
    }

    public static void clear() {
        active = null;
    }

    public static MxPlaceholderServices current() {
        return active;
    }
}
