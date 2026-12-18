package dev.mythicexpansion.modules.damage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Per-mob or per-entity elemental resistance, immunity, absorption, and ordered modifier rule profile.
 */
public final class DamageModifierProfile {

    /**
     * Ordered arithmetic modifier operation applied during the damage pipeline (Section 3.6).
     */
    public enum ModifierOperation {
        ADD,
        MULTIPLY,
        SET,
        MIN,
        MAX
    }

    /**
     * Element-scoped (or wildcard {@code "*"}) modifier rule with explicit operation and numeric value.
     */
    public record ModifierRule(
            String elementFilter,
            ModifierOperation operation,
            double value
    ) {
        public ModifierRule {
            elementFilter = (elementFilter == null || elementFilter.isBlank())
                    ? "*"
                    : elementFilter.trim().toUpperCase(Locale.ROOT);
            operation = operation != null ? operation : ModifierOperation.ADD;
            if (!Double.isFinite(value)) {
                value = 0.0;
            }
        }

        public boolean matches(DamageElement element) {
            return elementFilter.equals("*") || (element != null && elementFilter.equals(element.id()));
        }
    }

    private static final DamageModifierProfile NEUTRAL = new DamageModifierProfile(Map.of(), Set.of(), Map.of(), List.of());

    private final Map<String, Double> resistances;
    private final Set<String> immunities;
    private final Map<String, Double> absorption;
    private final List<ModifierRule> rules;

    public DamageModifierProfile(
            Map<String, Double> resistances,
            Set<String> immunities,
            Map<String, Double> absorption
    ) {
        this(resistances, immunities, absorption, List.of());
    }

    public DamageModifierProfile(
            Map<String, Double> resistances,
            Set<String> immunities,
            Map<String, Double> absorption,
            List<ModifierRule> rules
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
        this.rules = rules == null ? List.of() : List.copyOf(rules);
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

    public Map<String, Double> resistances() {
        return resistances;
    }

    public Set<String> immunities() {
        return immunities;
    }

    public Map<String, Double> absorption() {
        return absorption;
    }

    public List<ModifierRule> rules() {
        return rules;
    }

    public boolean isEmpty() {
        return resistances.isEmpty() && immunities.isEmpty() && absorption.isEmpty() && rules.isEmpty();
    }

    /**
     * Composes two modifier profiles: multiplies resistance multipliers, unions immunities,
     * sums flat absorption values per element, and appends ordered modifier rules.
     */
    public static DamageModifierProfile merge(DamageModifierProfile base, DamageModifierProfile overlay) {
        if (base == null || base.isEmpty()) {
            return overlay != null ? overlay : NEUTRAL;
        }
        if (overlay == null || overlay.isEmpty()) {
            return base;
        }
        Map<String, Double> mergedRes = new HashMap<>(base.resistances);
        overlay.resistances.forEach((elem, mult) -> mergedRes.merge(elem, mult, (a, b) -> a * b));

        Set<String> mergedImm = new HashSet<>(base.immunities);
        mergedImm.addAll(overlay.immunities);

        Map<String, Double> mergedAbs = new HashMap<>(base.absorption);
        overlay.absorption.forEach((elem, val) -> mergedAbs.merge(elem, val, Double::sum));

        List<ModifierRule> mergedRules = new ArrayList<>(base.rules.size() + overlay.rules.size());
        mergedRules.addAll(base.rules);
        mergedRules.addAll(overlay.rules);

        return new DamageModifierProfile(mergedRes, mergedImm, mergedAbs, mergedRules);
    }
}
