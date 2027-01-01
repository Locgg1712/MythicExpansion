package dev.mythicexpansion.modules.damage;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Input parameters for an elemental damage calculation, including MythicMobs 5.13.1+
 * {@code bonusDamage}, {@code bonusDamageModifiers}, and {@code tags}.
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
        String sourceTag,
        Map<DamageElement, Double> bonusDamage,
        Map<DamageElement, Double> bonusDamageModifiers,
        Set<String> tags,
        String castId
) {
    public DamageCalculationRequest {
        bonusDamage = bonusDamage == null || bonusDamage.isEmpty()
                ? Map.of()
                : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(bonusDamage));
        bonusDamageModifiers = bonusDamageModifiers == null || bonusDamageModifiers.isEmpty()
                ? Map.of()
                : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(bonusDamageModifiers));
        if (tags == null || tags.isEmpty()) {
            tags = Set.of();
        } else {
            Set<String> normalized = new LinkedHashSet<>();
            for (String t : tags) {
                if (t != null && !t.isBlank()) {
                    normalized.add(t.trim().toLowerCase(Locale.ROOT));
                }
            }
            tags = java.util.Collections.unmodifiableSet(normalized);
        }
        castId = (castId == null || castId.isBlank()) ? UUID.randomUUID().toString() : castId.trim();
    }

    public DamageCalculationRequest(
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
            String sourceTag,
            Map<DamageElement, Double> bonusDamage,
            Map<DamageElement, Double> bonusDamageModifiers,
            Set<String> tags
    ) {
        this(baseAmount, element, multiplier, critChance, critMultiplier,
                ignoreArmor, preventImmunity, preventKnockback,
                attackerId, victimId, sourceTag, bonusDamage, bonusDamageModifiers, tags,
                UUID.randomUUID().toString());
    }

    public DamageCalculationRequest(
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
    ) {
        this(baseAmount, element, multiplier, critChance, critMultiplier,
                ignoreArmor, preventImmunity, preventKnockback,
                attackerId, victimId, sourceTag,
                Map.of(), Map.of(), Set.of(), UUID.randomUUID().toString());
    }
}
