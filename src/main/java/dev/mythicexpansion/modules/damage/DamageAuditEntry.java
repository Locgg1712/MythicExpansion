package dev.mythicexpansion.modules.damage;

import java.util.UUID;

/**
 * Immutable audit record emitted per damage application / castId capturing computed damage,
 * shield cancellation, absorption, actual health lost, and shield charges consumed.
 */
public record DamageAuditEntry(
        String castId,
        long timestampMillis,
        UUID attackerId,
        UUID victimId,
        String sourceTag,
        DamageElement element,
        double computedDamage,
        boolean cancelled,
        double absorbedDamage,
        double actualHealthLost,
        int shieldChargesConsumed
) {}
