package dev.mythicexpansion.core.compat;

import dev.mythicexpansion.modules.item.ItemAttributeEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reflection-probed, version-resilient bridge for all 16 MC {@code 26.x} Data Components.
 * Uses Paper's {@code DataComponentTypes} API dynamically when available on the running server build
 * (without hard-linking version-volatile builder types) and falls back cleanly to {@link ItemMeta}
 * whenever applicable. Guarantees compile & runtime safety across Paper {@code 26.1}–{@code 26.4+}.
 */
public final class DataComponentBridge {

    private static final String DCT_CLASS = "io.papermc.paper.datacomponent.DataComponentTypes";
    private static final String DCT_BASE = "io.papermc.paper.datacomponent.DataComponentType";
    private static final String DCT_VALUED = "io.papermc.paper.datacomponent.DataComponentType$Valued";
    private static final String DCT_NON_VALUED = "io.papermc.paper.datacomponent.DataComponentType$NonValued";

    private static final Map<String, String> KEY_TO_FIELD;
    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("CustomModelData", "CUSTOM_MODEL_DATA");
        m.put("MaxDamage", "MAX_DAMAGE");
        m.put("Unbreakable", "UNBREAKABLE");
        m.put("EnchantmentGlintOverride", "ENCHANTMENT_GLINT_OVERRIDE");
        m.put("Consumable", "CONSUMABLE");
        m.put("AttackRange", "ATTACK_RANGE");
        m.put("BreakSound", "BREAK_SOUND");
        m.put("BlocksAttacks", "BLOCKS_ATTACKS");
        m.put("DeathProtection", "DEATH_PROTECTION");
        m.put("Equippable", "EQUIPPABLE");
        m.put("Tool", "TOOL");
        m.put("Weapon", "WEAPON");
        m.put("HideTooltip", "TOOLTIP_DISPLAY");
        m.put("Rarity", "RARITY");
        m.put("MaxStackSize", "MAX_STACK_SIZE");
        m.put("FireResistant", "DAMAGE_RESISTANT");
        KEY_TO_FIELD = Collections.unmodifiableMap(m);
    }

    private static final Class<?> dataComponentTypesClass = findClass(DCT_CLASS);
    private static final Class<?> dataComponentTypeClass = findClass(DCT_BASE);
    private static final Class<?> valuedClass = findClass(DCT_VALUED);
    private static final Class<?> nonValuedClass = findClass(DCT_NON_VALUED);
    private static final Method setValuedMethod = findMethod(ItemStack.class, "setData", valuedClass, Object.class);
    private static final Method setNonValuedMethod = findMethod(ItemStack.class, "setData", nonValuedClass);
    private static final Method unsetDataMethod = findMethod(ItemStack.class, "unsetData", dataComponentTypeClass);

    private DataComponentBridge() {}

    public static boolean isDataComponentApiAvailable() {
        return dataComponentTypesClass != null && setValuedMethod != null && unsetDataMethod != null;
    }

    /**
     * Probes every one of the 16 canonical component keys against the current Paper {@code 26.x}
     * runtime classpath (either a live {@code DataComponentTypes.<FIELD>} entry or {@link ItemMeta} fallback).
     */
    public static Map<String, Boolean> probeSupportedComponents() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : KEY_TO_FIELD.entrySet()) {
            String key = e.getKey();
            String fieldName = e.getValue();
            boolean supported = hasDataComponentField(fieldName) || hasMetaFallback(key);
            out.put(key, supported);
        }
        return out;
    }

    public static int countSupportedComponents() {
        int count = 0;
        for (boolean ok : probeSupportedComponents().values()) {
            if (ok) count++;
        }
        return count;
    }

    /**
     * Applies a single normalized component key (lowercased, stripped of {@code _} and {@code -})
     * onto {@code stack}. Returns {@code true} if the stack was updated via Data Components or {@link ItemMeta}.
     */
    public static boolean applyComponent(
            ItemStack stack,
            String normalizedKey,
            String rawVal,
            ItemAttributeEngine engine,
            VariableContext context
    ) {
        if (stack == null || normalizedKey == null) {
            return false;
        }
        try {
            return switch (normalizedKey) {
                case "custommodeldata" -> applyCustomModelData(stack, engine, rawVal, context);
                case "maxstacksize" -> applyMaxStackSize(stack, engine, rawVal, context);
                case "maxdamage" -> applyMaxDamage(stack, engine, rawVal, context);
                case "unbreakable" -> applyUnbreakable(stack, rawVal);
                case "enchantmentglintoverride" -> applyGlintOverride(stack, rawVal);
                case "consumable" -> applyConsumable(stack, engine, rawVal, context);
                case "attackrange" -> applyAttackRange(stack, engine, rawVal, context);
                case "breaksound" -> applyBreakSound(stack, rawVal);
                case "blocksattacks" -> applyToggleBuilder(stack, "BLOCKS_ATTACKS",
                        "io.papermc.paper.datacomponent.item.BlocksAttacks", "blocksAttacks", rawVal);
                case "deathprotection" -> applyToggleBuilder(stack, "DEATH_PROTECTION",
                        "io.papermc.paper.datacomponent.item.DeathProtection", "deathProtection", rawVal);
                case "equippable" -> applyEquippable(stack, rawVal);
                case "tool" -> applyTool(stack, engine, rawVal, context);
                case "weapon" -> applyWeapon(stack, engine, rawVal, context);
                case "hidetooltip" -> applyHideTooltip(stack, rawVal);
                case "rarity" -> applyRarity(stack, rawVal);
                case "fireresistant" -> applyFireResistant(stack, rawVal);
                default -> false;
            };
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean applyCustomModelData(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        int cmd = engine.evaluateComponentInt(rawVal, ctx, 0, Integer.MAX_VALUE, -1);
        if (cmd < 0) return false;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        meta.setCustomModelData(cmd);
        stack.setItemMeta(meta);
        return true;
    }

    private static boolean applyMaxStackSize(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        int maxStack = engine.evaluateComponentInt(rawVal, ctx, 1, 99, -1);
        if (maxStack < 1) return false;
        if (setValued(stack, "MAX_STACK_SIZE", maxStack)) return true;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        meta.setMaxStackSize(maxStack);
        stack.setItemMeta(meta);
        return true;
    }

    private static boolean applyMaxDamage(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        int maxDmg = engine.evaluateComponentInt(rawVal, ctx, 1, Integer.MAX_VALUE, -1);
        if (maxDmg < 1) return false;
        if (setValued(stack, "MAX_DAMAGE", maxDmg)) return true;
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof Damageable dmg) {
            dmg.setMaxDamage(maxDmg);
            stack.setItemMeta(meta);
            return true;
        }
        return false;
    }

    private static boolean applyUnbreakable(ItemStack stack, String rawVal) {
        boolean flag = ItemAttributeEngine.parseComponentBool(rawVal);
        if (flag ? setNonValued(stack, "UNBREAKABLE") : unsetData(stack, "UNBREAKABLE")) {
            return true;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        meta.setUnbreakable(flag);
        stack.setItemMeta(meta);
        return true;
    }

    private static boolean applyGlintOverride(ItemStack stack, String rawVal) {
        boolean flag = ItemAttributeEngine.parseComponentBool(rawVal);
        if (setValued(stack, "ENCHANTMENT_GLINT_OVERRIDE", flag)) return true;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        meta.setEnchantmentGlintOverride(flag);
        stack.setItemMeta(meta);
        return true;
    }

    private static boolean applyConsumable(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        if (ItemAttributeEngine.parseComponentBool(rawVal)) {
            Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.Consumable", "consumable", null, null);
            return built != null && setValued(stack, "CONSUMABLE", built);
        }
        double sec = engine.evaluateComponentDouble(rawVal, ctx, 0.1, 60.0, -1.0);
        if (sec > 0.0) {
            Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.Consumable", "consumable",
                    "consumeSeconds", (float) sec);
            return built != null && setValued(stack, "CONSUMABLE", built);
        }
        return unsetData(stack, "CONSUMABLE");
    }

    private static boolean applyAttackRange(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        double maxReach = engine.evaluateComponentDouble(rawVal, ctx, 0.5, 64.0, -1.0);
        if (maxReach <= 0.0) return false;
        Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.AttackRange", "attackRange",
                "maxReach", (float) maxReach);
        return built != null && setValued(stack, "ATTACK_RANGE", built);
    }

    private static boolean applyBreakSound(ItemStack stack, String rawVal) {
        if (rawVal == null || rawVal.isBlank()) return false;
        String normalized = rawVal.trim().toLowerCase(java.util.Locale.ROOT).replace('_', '.');
        Key soundKey = normalized.contains(":")
                ? Key.key(normalized)
                : Key.key(Key.MINECRAFT_NAMESPACE, normalized);
        return setValued(stack, "BREAK_SOUND", soundKey);
    }

    private static boolean applyToggleBuilder(ItemStack stack, String fieldName, String clsName, String factory, String rawVal) {
        if (ItemAttributeEngine.parseComponentBool(rawVal)) {
            Object built = invokeZeroArgBuilder(clsName, factory, null, null);
            return built != null && setValued(stack, fieldName, built);
        }
        return unsetData(stack, fieldName);
    }

    private static boolean applyEquippable(ItemStack stack, String rawVal) {
        if (rawVal == null || rawVal.isBlank()) return false;
        EquipmentSlot slot = ItemAttributeEngine.parseEquipmentSlot(rawVal);
        Class<?> cls = findClass("io.papermc.paper.datacomponent.item.Equippable");
        if (cls == null) return false;
        try {
            Method factory = cls.getMethod("equippable", EquipmentSlot.class);
            Object builder = factory.invoke(null, slot);
            Method build = builder.getClass().getMethod("build");
            return setValued(stack, "EQUIPPABLE", build.invoke(builder));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean applyTool(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        double speed = engine.evaluateComponentDouble(rawVal, ctx, 0.1, 100.0, -1.0);
        if (speed > 0.0) {
            Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.Tool", "tool",
                    "defaultMiningSpeed", (float) speed);
            return built != null && setValued(stack, "TOOL", built);
        }
        if (ItemAttributeEngine.parseComponentBool(rawVal)) {
            Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.Tool", "tool", null, null);
            return built != null && setValued(stack, "TOOL", built);
        }
        return false;
    }

    private static boolean applyWeapon(ItemStack stack, ItemAttributeEngine engine, String rawVal, VariableContext ctx) {
        int dmgPerAtk = engine.evaluateComponentInt(rawVal, ctx, 0, 100, -1);
        if (dmgPerAtk >= 0) {
            Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.Weapon", "weapon",
                    "itemDamagePerAttack", dmgPerAtk);
            return built != null && setValued(stack, "WEAPON", built);
        }
        if (ItemAttributeEngine.parseComponentBool(rawVal)) {
            Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.Weapon", "weapon", null, null);
            return built != null && setValued(stack, "WEAPON", built);
        }
        return false;
    }

    private static boolean applyHideTooltip(ItemStack stack, String rawVal) {
        boolean flag = ItemAttributeEngine.parseComponentBool(rawVal);
        Object built = invokeZeroArgBuilder("io.papermc.paper.datacomponent.item.TooltipDisplay", "tooltipDisplay",
                "hideTooltip", flag);
        if (built != null && setValued(stack, "TOOLTIP_DISPLAY", built)) {
            return true;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        meta.setHideTooltip(flag);
        stack.setItemMeta(meta);
        return true;
    }

    private static boolean applyRarity(ItemStack stack, String rawVal) {
        ItemRarity rarity = ItemAttributeEngine.parseRarity(rawVal);
        if (setValued(stack, "RARITY", rarity)) return true;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        meta.setRarity(rarity);
        stack.setItemMeta(meta);
        return true;
    }

    private static boolean applyFireResistant(ItemStack stack, String rawVal) {
        boolean flag = ItemAttributeEngine.parseComponentBool(rawVal);
        if (!flag) {
            if (unsetData(stack, "DAMAGE_RESISTANT")) return true;
            return tryMetaFireResistant(stack, false);
        }
        if (Bukkit.getServer() != null) {
            try {
                Class<?> regAccessCls = findClass("io.papermc.paper.registry.RegistryAccess");
                Class<?> regKeyCls = findClass("io.papermc.paper.registry.RegistryKey");
                Class<?> tagKeysCls = findClass("io.papermc.paper.registry.keys.tags.DamageTypeTagKeys");
                Class<?> dmgResCls = findClass("io.papermc.paper.datacomponent.item.DamageResistant");
                if (regAccessCls != null && regKeyCls != null && tagKeysCls != null && dmgResCls != null) {
                    Object access = regAccessCls.getMethod("registryAccess").invoke(null);
                    Object dmgTypeKey = regKeyCls.getField("DAMAGE_TYPE").get(null);
                    Method getReg = access.getClass().getMethod("getRegistry", regKeyCls);
                    Object reg = getReg.invoke(access, dmgTypeKey);
                    Object isFireKey = tagKeysCls.getField("IS_FIRE").get(null);
                    Method getTag = findSingleArgMethod(reg.getClass(), "getTag");
                    if (getTag != null) {
                        Object fireTag = getTag.invoke(reg, isFireKey);
                        Method dmgResFactory = findSingleArgMethod(dmgResCls, "damageResistant");
                        if (dmgResFactory != null && fireTag != null) {
                            Object built = dmgResFactory.invoke(null, fireTag);
                            if (setValued(stack, "DAMAGE_RESISTANT", built)) return true;
                        }
                    }
                }
            } catch (Throwable ignored) {
                // Fall back to ItemMeta below
            }
        }
        return tryMetaFireResistant(stack, true);
    }

    private static boolean tryMetaFireResistant(ItemStack stack, boolean flag) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        try {
            Method m = meta.getClass().getMethod("setFireResistant", boolean.class);
            m.invoke(meta, flag);
            stack.setItemMeta(meta);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasDataComponentField(String fieldName) {
        if (dataComponentTypesClass == null || fieldName == null) return false;
        try {
            Field f = dataComponentTypesClass.getField(fieldName);
            return Bukkit.getServer() == null || f.get(null) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasMetaFallback(String canonicalKey) {
        return switch (canonicalKey) {
            case "CustomModelData", "MaxStackSize", "MaxDamage", "Unbreakable",
                 "EnchantmentGlintOverride", "HideTooltip", "Rarity" -> true;
            case "FireResistant" -> findMethod(ItemMeta.class, "setFireResistant", boolean.class) != null;
            default -> false;
        };
    }

    private static Object getDataComponentType(String fieldName) {
        if (dataComponentTypesClass == null || fieldName == null) return null;
        try {
            return dataComponentTypesClass.getField(fieldName).get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean setValued(ItemStack stack, String fieldName, Object value) {
        if (setValuedMethod == null || value == null) return false;
        Object type = getDataComponentType(fieldName);
        if (type == null) return false;
        try {
            setValuedMethod.invoke(stack, type, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean setNonValued(ItemStack stack, String fieldName) {
        if (setNonValuedMethod == null) return false;
        Object type = getDataComponentType(fieldName);
        if (type == null) return false;
        try {
            setNonValuedMethod.invoke(stack, type);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean unsetData(ItemStack stack, String fieldName) {
        if (unsetDataMethod == null) return false;
        Object type = getDataComponentType(fieldName);
        if (type == null) return false;
        try {
            unsetDataMethod.invoke(stack, type);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object invokeZeroArgBuilder(String className, String factoryName, String setterName, Object setterArg) {
        Class<?> cls = findClass(className);
        if (cls == null) return null;
        try {
            Object builder = cls.getMethod(factoryName).invoke(null);
            if (setterName != null && setterArg != null) {
                Method setter = findSingleArgMethod(builder.getClass(), setterName);
                if (setter != null) {
                    builder = setter.invoke(builder, setterArg);
                }
            }
            Method build = builder.getClass().getMethod("build");
            return build.invoke(builder);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findSingleArgMethod(Class<?> cls, String name) {
        for (Method m : cls.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == 1) {
                return m;
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) return null;
        for (Class<?> p : params) {
            if (p == null) return null;
        }
        try {
            return cls.getMethod(name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Class<?> findClass(String name) {
        try {
            return Class.forName(name, false, DataComponentBridge.class.getClassLoader());
        } catch (Throwable ignored) {
            return null;
        }
    }
}
