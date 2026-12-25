package dev.mythicexpansion.modules.damage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Detailed outcome of an elemental damage computation, including immunity, crit, absorption,
 * bonus elemental breakdown, damage tags, and source tracking.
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
        String sourceTag,
        Map<DamageElement, Double> bonusBreakdown,
        Set<String> tags
) {
    public DamageCalculationResult {
        bonusBreakdown = bonusBreakdown == null || bonusBreakdown.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(bonusBreakdown));
        if (tags == null || tags.isEmpty()) {
            tags = Set.of();
        } else {
            Set<String> normalized = new LinkedHashSet<>();
            for (String t : tags) {
                if (t != null && !t.isBlank()) {
                    normalized.add(t.trim().toLowerCase(Locale.ROOT));
                }
            }
            tags = Collections.unmodifiableSet(normalized);
        }
    }

    public DamageCalculationResult(
            double rawDamage,
            double finalDamage,
            double absorbedAmount,
            boolean critical,
            boolean immune,
            DamageElement element,
            UUID attackerId,
            UUID victimId,
            String sourceTag
    ) {
        this(rawDamage, finalDamage, absorbedAmount, critical, immune,
                element, attackerId, victimId, sourceTag, Map.of(), Set.of());
    }
}
