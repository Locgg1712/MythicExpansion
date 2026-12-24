package dev.mythicexpansion.modules.weapon;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Maps a weapon trigger to its MythicMobs skill and cooldown, with optional per-form overrides.
 */
public record WeaponSkillBinding(
        String defaultSkill,
        Map<String, String> formSkills,
        double cooldownSeconds,
        Map<String, Double> formCooldowns,
        String displayName,
        boolean cancelVanillaInteract
) {
    public WeaponSkillBinding {
        Map<String, String> normalizedSkills = new LinkedHashMap<>();
        if (formSkills != null) {
            formSkills.forEach((k, v) -> {
                if (k != null && v != null && !v.isBlank()) {
                    normalizedSkills.put(k.trim().toUpperCase(Locale.ROOT), v.trim());
                }
            });
        }
        Map<String, Double> normalizedCooldowns = new LinkedHashMap<>();
        if (formCooldowns != null) {
            formCooldowns.forEach((k, v) -> {
                if (k != null && v != null) {
                    normalizedCooldowns.put(k.trim().toUpperCase(Locale.ROOT), Math.max(0.0, v));
                }
            });
        }
        defaultSkill = defaultSkill != null ? defaultSkill.trim() : "";
        formSkills = Collections.unmodifiableMap(normalizedSkills);
        cooldownSeconds = Math.max(0.0, cooldownSeconds);
        formCooldowns = Collections.unmodifiableMap(normalizedCooldowns);
        displayName = (displayName == null || displayName.isBlank()) ? defaultSkill : displayName.trim();
    }

    public String resolveSkill(String form) {
        if (form != null && !form.isBlank()) {
            String key = form.trim().toUpperCase(Locale.ROOT);
            String override = formSkills.get(key);
            if (override != null && !override.isBlank()) {
                return override;
            }
        }
        return defaultSkill;
    }

    public double resolveCooldown(String form) {
        if (form != null && !form.isBlank()) {
            String key = form.trim().toUpperCase(Locale.ROOT);
            Double override = formCooldowns.get(key);
            if (override != null) {
                return Math.max(0.0, override);
            }
        }
        return cooldownSeconds;
    }
}
