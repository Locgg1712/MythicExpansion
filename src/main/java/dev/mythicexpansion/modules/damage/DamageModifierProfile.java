package dev.mythicexpansion.modules.damage;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Per-mob or per-entity elemental resistance, immunity, and absorption profile.
 */
public final class DamageModifierProfile {

    private static final DamageModifierProfile NEUTRAL = new DamageModifierProfile(Map.of(), Set.of(), Map.of());

    private final Map<String, Double> resistances;
    private final Set<String> immunities;
    private final Map<String, Double> absorption;

    public DamageModifierProfile(
            Map<String, Double> resistances,
            Set<String> immunities,
            Map<String, Double> absorption
    ) {
        Map<String, Double> resCopy = new HashMap<>();
        if (resistances != null) {
            resistances.forEach((k, v) -> {
                if (k != null && v != null && Double.isFinite(v)) {
                    resCopy.put(k.trim().toUpperCase(Locale.ROOT), Math.max(0.0, v));
                }
            });
        }
        Set<String> immCopy = new HashSet<>();
        if (immunities != null) {
            immunities.forEach(s -> {
                if (s != null && !s.isBlank()) immCopy.add(s.trim().toUpperCase(Locale.ROOT));
            });
        }
        Map<String, Double> absCopy = new HashMap<>();
        if (absorption != null) {
            absorption.forEach((k, v) -> {
                if (k != null && v != null && Double.isFinite(v)) {
                    absCopy.put(k.trim().toUpperCase(Locale.ROOT), Math.max(0.0, v));
                }
            });
        }
        this.resistances = Collections.unmodifiableMap(resCopy);
        this.immunities = Collections.unmodifiableSet(immCopy);
        this.absorption = Collections.unmodifiableMap(absCopy);
    }

    public static DamageModifierProfile neutral() {
        return NEUTRAL;
    }

    public boolean isImmune(DamageElement element) {
        return immunities.contains(element.id());
    }

    /**
     * Resistance multiplier applied to incoming elemental damage.
     * {@code 1.0} = normal, {@code 0.5} = 50% reduced, {@code 1.5} = 50% vulnerable, {@code 0.0} = immune.
     */
    public double resistanceMultiplier(DamageElement element) {
        return resistances.getOrDefault(element.id(), 1.0);
    }

    public double flatAbsorption(DamageElement element) {
        return absorption.getOrDefault(element.id(), 0.0);
    }
}
