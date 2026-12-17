package dev.mythicexpansion.modules.damage;

import java.util.Locale;
import java.util.Objects;

/**
 * Represents a built-in or user-defined elemental damage type.
 */
public final class DamageElement {

    public static final DamageElement FIRE = of("FIRE");
    public static final DamageElement ICE = of("ICE");
    public static final DamageElement WATER = of("WATER");
    public static final DamageElement LIGHTNING = of("LIGHTNING");
    public static final DamageElement EARTH = of("EARTH");
    public static final DamageElement WIND = of("WIND");
    public static final DamageElement VOID = of("VOID");
    public static final DamageElement PHYSICAL = of("PHYSICAL");

    private final String id;

    private DamageElement(String id) {
        this.id = id;
    }

    public static DamageElement of(String raw) {
        if (raw == null || raw.isBlank()) {
            return PHYSICAL;
        }
        return new DamageElement(raw.trim().toUpperCase(Locale.ROOT));
    }

    public String id() {
        return id;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DamageElement that)) return false;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return id;
    }
}
