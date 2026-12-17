package dev.mythicexpansion.modules.damage;

import java.util.UUID;

/**
 * Detailed outcome of an elemental damage computation, including immunity, crit, absorption, and source tracking.
 */
public record DamageCalculationResult(
        double rawDamage,
        double finalDamage,
        double absorbedAmount,
        boolean critical,
        boolean immune,
        DamageElement element,
        UUID attackerId,
        UUID victimId,
        String sourceTag
) {}
