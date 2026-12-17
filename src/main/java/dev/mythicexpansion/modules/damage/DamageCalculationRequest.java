package dev.mythicexpansion.modules.damage;

import java.util.UUID;

/**
 * Input parameters for an elemental damage calculation.
 */
public record DamageCalculationRequest(
        double baseAmount,
        DamageElement element,
        double multiplier,
        double critChance,
        double critMultiplier,
        boolean ignoreArmor,
        boolean preventImmunity,
        boolean preventKnockback,
        UUID attackerId,
        UUID victimId,
        String sourceTag
) {}
