package dev.mythicexpansion.core.compat;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;

import java.util.Locale;

/**
 * Version-resilient attribute lookup supporting canonical aliases across Paper/MC {@code 26.x}
 * and dynamic registry resolution via Paper's {@code RegistryAccess} (zero NMS).
 */
public final class AttributeCompat {

    private AttributeCompat() {}

    public static String canonicalKey(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "";
        }
        String norm = rawName.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (norm.startsWith("MINECRAFT:")) {
            norm = norm.substring("MINECRAFT:".length());
        }
        return switch (norm) {
            case "DAMAGE", "ATTACK_DAMAGE", "ATTACKDAMAGE", "GENERIC_ATTACK_DAMAGE" -> "attack_damage";
            case "ATTACK_SPEED", "ATTACKSPEED", "GENERIC_ATTACK_SPEED" -> "attack_speed";
            case "ATTACK_KNOCKBACK", "ATTACKKNOCKBACK", "GENERIC_ATTACK_KNOCKBACK" -> "attack_knockback";
            case "HEALTH", "MAX_HEALTH", "MAXHEALTH", "GENERIC_MAX_HEALTH" -> "max_health";
            case "ARMOR", "GENERIC_ARMOR" -> "armor";
            case "ARMOR_TOUGHNESS", "ARMORTOUGHNESS", "TOUGHNESS", "GENERIC_ARMOR_TOUGHNESS" -> "armor_toughness";
            case "MOVEMENT_SPEED", "MOVEMENTSPEED", "SPEED", "GENERIC_MOVEMENT_SPEED" -> "movement_speed";
            case "KNOCKBACK_RESISTANCE", "KNOCKBACKRESISTANCE", "GENERIC_KNOCKBACK_RESISTANCE" -> "knockback_resistance";
            case "LUCK", "GENERIC_LUCK" -> "luck";
            case "SCALE", "GENERIC_SCALE" -> "scale";
            case "STEP_HEIGHT", "STEPHEIGHT" -> "step_height";
            case "JUMP_STRENGTH", "JUMPSTRENGTH" -> "jump_strength";
            case "SAFE_FALL_DISTANCE", "SAFEFALLDISTANCE" -> "safe_fall_distance";
            case "MINING_EFFICIENCY", "MININGEFFICIENCY" -> "mining_efficiency";
            case "BLOCK_BREAK_SPEED", "BLOCKBREAKSPEED" -> "block_break_speed";
            case "MAX_ABSORPTION", "MAXABSORPTION" -> "max_absorption";
            default -> norm.toLowerCase(Locale.ROOT);
        };
    }

    public static Attribute resolve(String rawName) {
        String key = canonicalKey(rawName);
        if (key.isEmpty()) {
            return null;
        }
        if (Bukkit.getServer() == null) {
            return null;
        }
        return resolveFromRegistry(key);
    }

    private static Attribute resolveFromRegistry(String keyPath) {
        if (Bukkit.getServer() == null) {
            return null;
        }
        NamespacedKey key = NamespacedKey.minecraft(keyPath);
        try {
            var access = io.papermc.paper.registry.RegistryAccess.registryAccess();
            Registry<Attribute> reg = access.getRegistry(io.papermc.paper.registry.RegistryKey.ATTRIBUTE);
            if (reg != null) {
                Attribute found = reg.get(key);
                if (found != null) {
                    return found;
                }
            }
        } catch (Throwable ignored) {
            // Fall through to legacy Registry.ATTRIBUTE lookup
        }
        try {
            return Registry.ATTRIBUTE.get(key);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
