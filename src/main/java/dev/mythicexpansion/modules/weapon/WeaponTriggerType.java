package dev.mythicexpansion.modules.weapon;

import java.util.Locale;
import java.util.Optional;

/**
 * Input trigger types supported by MythicExpansion RPG class weapons.
 */
public enum WeaponTriggerType {
    LEFT_CLICK("LMB"),
    RIGHT_CLICK("RMB"),
    SHIFT_LEFT_CLICK("Shift+LMB"),
    SHIFT_RIGHT_CLICK("Shift+RMB"),
    DOUBLE_SHIFT("Double Shift"),
    HOLD_SHIFT("Hold Shift");

    private final String displayLabel;

    WeaponTriggerType(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String displayLabel() {
        return displayLabel;
    }

    public static Optional<WeaponTriggerType> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_')
                .replace("+", "_");
        return switch (norm) {
            case "LEFT", "LEFT_CLICK", "LMB", "ATTACK" -> Optional.of(LEFT_CLICK);
            case "RIGHT", "RIGHT_CLICK", "RMB", "USE" -> Optional.of(RIGHT_CLICK);
            case "SHIFT_LEFT", "SHIFT_LEFT_CLICK", "SHIFT_LMB", "SNEAK_LEFT" -> Optional.of(SHIFT_LEFT_CLICK);
            case "SHIFT_RIGHT", "SHIFT_RIGHT_CLICK", "SHIFT_RMB", "SNEAK_RIGHT" -> Optional.of(SHIFT_RIGHT_CLICK);
            case "DOUBLE_SHIFT", "DOUBLE_SNEAK", "2X_SHIFT" -> Optional.of(DOUBLE_SHIFT);
            case "HOLD_SHIFT", "HOLD_SNEAK", "PASSIVE_SHIFT", "FORM_SHIFT" -> Optional.of(HOLD_SHIFT);
            default -> Optional.empty();
        };
    }
}
