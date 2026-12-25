package dev.mythicexpansion.modules.item;

import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves mathematical expressions and placeholders in MythicItem attribute definitions
 * (P-005 & P-006) safely using the unified {@link VariableResolver} pipeline.
 *
 * <p>Supports expressions under both {@code <Item>.MythicExpansion.Attributes.<Slot>.<Attribute>}
 * and dynamic expression entries under {@code <Item>.Attributes.<Slot>.<Attribute>}
 * (e.g. {@code Damage: "5 + <item.droplevel|1> * 1.5"} or {@code MovementSpeed: "0.02 * <caster.level|1> MULTIPLY"}).
 */
public final class ItemAttributeEngine {

    private static final double MIN_SAFE_ATTR = -10_000.0;
    private static final double MAX_SAFE_ATTR = 10_000.0;

    public record AttributeRule(
            String slotName,
            String attributeName,
            String expression,
            AttributeModifier.Operation operation
    ) {}

    public record EvaluatedAttribute(
            AttributeRule rule,
            double value
    ) {}

    private record CachedRules(long lastModified, List<AttributeRule> rules) {}

    private final VariableResolver variableResolver;
    private final Map<String, CachedRules> fileRuleCache = new ConcurrentHashMap<>();

    public ItemAttributeEngine(VariableResolver variableResolver) {
        this.variableResolver = variableResolver;
    }

    public void clearCache() {
        fileRuleCache.clear();
    }

    /**
     * Loads dynamic attribute rules for a MythicItem from its backing YAML file (with mtime cache).
     */
    public List<AttributeRule> loadRulesFromFile(File file, String itemInternalName) {
        if (file == null || !file.isFile() || itemInternalName == null || itemInternalName.isBlank()) {
            return List.of();
        }
        String cacheKey = file.getAbsolutePath() + "#" + itemInternalName;
        long mtime = file.lastModified();
        CachedRules cached = fileRuleCache.get(cacheKey);
        if (cached != null && cached.lastModified() == mtime) {
            return cached.rules();
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection itemSec = yaml.getConfigurationSection(itemInternalName);
        List<AttributeRule> rules = parseRulesFromSection(itemSec);
        fileRuleCache.put(cacheKey, new CachedRules(mtime, rules));
        return rules;
    }

    /**
     * Extracts dynamic attribute rules from an item's {@link ConfigurationSection}.
     * Pure helper testable without a running Paper server.
     */
    public static List<AttributeRule> parseRulesFromSection(ConfigurationSection itemSection) {
        if (itemSection == null) {
            return List.of();
        }
        List<AttributeRule> rules = new ArrayList<>();
        // 1. Explicit MythicExpansion.Attributes.<Slot>.<Attr> (always evaluated as expressions)
        ConfigurationSection mxAttrs = itemSection.getConfigurationSection("MythicExpansion.Attributes");
        if (mxAttrs != null) {
            collectSlotRules(mxAttrs, rules, true);
        }
        // 2. Native Attributes.<Slot>.<Attr> entries whose values contain expressions or placeholders
        ConfigurationSection nativeAttrs = itemSection.getConfigurationSection("Attributes");
        if (nativeAttrs != null) {
            collectSlotRules(nativeAttrs, rules, false);
        }
        return List.copyOf(rules);
    }

    private static void collectSlotRules(ConfigurationSection root, List<AttributeRule> out, boolean includePlainNumbers) {
        for (String slotKey : root.getKeys(false)) {
            ConfigurationSection slotSec = root.getConfigurationSection(slotKey);
            if (slotSec == null) continue;
            for (String attrKey : slotSec.getKeys(false)) {
                Object raw = slotSec.get(attrKey);
                if (raw == null) continue;
                String text = String.valueOf(raw).trim();
                if (text.isEmpty()) continue;
                if (!includePlainNumbers && !isDynamicExpression(text)) {
                    continue;
                }
                ParsedExprSpec parsed = parseExprAndOperation(text);
                out.add(new AttributeRule(slotKey, attrKey, parsed.expr(), parsed.operation()));
            }
        }
    }

    /**
     * Detects whether an attribute value requires dynamic expression or placeholder evaluation.
     */
    public static boolean isDynamicExpression(String text) {
        if (text == null || text.isBlank()) return false;
        if (text.indexOf('<') >= 0 || text.indexOf('%') >= 0 || text.contains("$[")) {
            return true;
        }
        // Check if it's a plain finite number
        try {
            Double.parseDouble(text);
            return false;
        } catch (NumberFormatException ignored) {
            // Contains operators, functions, variables, or operation keywords
            return true;
        }
    }

    private record ParsedExprSpec(String expr, AttributeModifier.Operation operation) {}

    private static ParsedExprSpec parseExprAndOperation(String raw) {
        String trimmed = raw.trim();
        AttributeModifier.Operation op = AttributeModifier.Operation.ADD_NUMBER;
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (upper.endsWith(" MULTIPLY_SCALAR_1")) {
            op = AttributeModifier.Operation.MULTIPLY_SCALAR_1;
            trimmed = trimmed.substring(0, trimmed.length() - " MULTIPLY_SCALAR_1".length()).trim();
        } else if (upper.endsWith(" MULTIPLY")) {
            op = AttributeModifier.Operation.MULTIPLY_SCALAR_1;
            trimmed = trimmed.substring(0, trimmed.length() - " MULTIPLY".length()).trim();
        } else if (upper.endsWith(" ADD_SCALAR")) {
            op = AttributeModifier.Operation.ADD_SCALAR;
            trimmed = trimmed.substring(0, trimmed.length() - " ADD_SCALAR".length()).trim();
        } else if (upper.endsWith(" PERCENT")) {
            op = AttributeModifier.Operation.ADD_SCALAR;
            trimmed = trimmed.substring(0, trimmed.length() - " PERCENT".length()).trim();
        } else if (upper.endsWith(" ADD_NUMBER")) {
            op = AttributeModifier.Operation.ADD_NUMBER;
            trimmed = trimmed.substring(0, trimmed.length() - " ADD_NUMBER".length()).trim();
        } else if (upper.endsWith(" ADD")) {
            op = AttributeModifier.Operation.ADD_NUMBER;
            trimmed = trimmed.substring(0, trimmed.length() - " ADD".length()).trim();
        }
        return new ParsedExprSpec(trimmed, op);
    }

    /**
     * Evaluates all dynamic attribute rules against the given item/drop {@link VariableContext}.
     */
    public List<EvaluatedAttribute> evaluateRules(List<AttributeRule> rules, VariableContext context) {
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        List<EvaluatedAttribute> evaluated = new ArrayList<>(rules.size());
        for (AttributeRule rule : rules) {
            double val = variableResolver.resolveDouble(rule.expression(), context, Double.NaN);
            if (!Double.isFinite(val)) {
                continue;
            }
            double clamped = Math.max(MIN_SAFE_ATTR, Math.min(MAX_SAFE_ATTR, val));
            evaluated.add(new EvaluatedAttribute(rule, clamped));
        }
        return List.copyOf(evaluated);
    }

    /**
     * Applies evaluated dynamic attributes onto a generated {@link ItemStack} without duplicating modifiers.
     */
    public boolean applyEvaluatedAttributes(Plugin plugin, ItemStack stack, List<EvaluatedAttribute> attributes) {
        if (stack == null || attributes == null || attributes.isEmpty()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return false;
        }
        boolean modified = false;
        for (EvaluatedAttribute eval : attributes) {
            Attribute bukkitAttr = resolveBukkitAttribute(eval.rule().attributeName());
            if (bukkitAttr == null) continue;
            EquipmentSlotGroup slotGroup = resolveSlotGroup(eval.rule().slotName());
            String keyId = sanitizeKey("mx_attr_" + eval.rule().slotName() + "_" + eval.rule().attributeName());
            NamespacedKey key = plugin != null
                    ? new NamespacedKey(plugin, keyId)
                    : NamespacedKey.fromString("mythicexpansion:" + keyId);
            if (key == null) continue;

            // Remove existing modifier with same key if regenerating
            var existing = meta.getAttributeModifiers(bukkitAttr);
            if (existing != null) {
                for (AttributeModifier mod : new ArrayList<>(existing)) {
                    if (key.equals(mod.getKey())) {
                        meta.removeAttributeModifier(bukkitAttr, mod);
                    }
                }
            }
            AttributeModifier modifier = new AttributeModifier(key, eval.value(), eval.rule().operation(), slotGroup);
            meta.addAttributeModifier(bukkitAttr, modifier);
            modified = true;
        }
        if (modified) {
            stack.setItemMeta(meta);
        }
        return modified;
    }

    public static Attribute resolveBukkitAttribute(String name) {
        if (name == null || name.isBlank()) return null;
        String norm = name.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(" ", "_");
        return switch (norm) {
            case "DAMAGE", "ATTACK_DAMAGE", "ATTACKDAMAGE", "GENERIC_ATTACK_DAMAGE" -> Attribute.ATTACK_DAMAGE;
            case "ATTACK_SPEED", "ATTACKSPEED", "GENERIC_ATTACK_SPEED" -> Attribute.ATTACK_SPEED;
            case "ATTACK_KNOCKBACK", "ATTACKKNOCKBACK", "GENERIC_ATTACK_KNOCKBACK" -> Attribute.ATTACK_KNOCKBACK;
            case "HEALTH", "MAX_HEALTH", "MAXHEALTH", "GENERIC_MAX_HEALTH" -> Attribute.MAX_HEALTH;
            case "ARMOR", "GENERIC_ARMOR" -> Attribute.ARMOR;
            case "ARMOR_TOUGHNESS", "ARMORTOUGHNESS", "TOUGHNESS", "GENERIC_ARMOR_TOUGHNESS" -> Attribute.ARMOR_TOUGHNESS;
            case "MOVEMENT_SPEED", "MOVEMENTSPEED", "SPEED", "GENERIC_MOVEMENT_SPEED" -> Attribute.MOVEMENT_SPEED;
            case "KNOCKBACK_RESISTANCE", "KNOCKBACKRESISTANCE", "GENERIC_KNOCKBACK_RESISTANCE" -> Attribute.KNOCKBACK_RESISTANCE;
            case "LUCK", "GENERIC_LUCK" -> Attribute.LUCK;
            case "SCALE", "GENERIC_SCALE" -> Attribute.SCALE;
            case "STEP_HEIGHT", "STEPHEIGHT" -> Attribute.STEP_HEIGHT;
            case "JUMP_STRENGTH", "JUMPSTRENGTH" -> Attribute.JUMP_STRENGTH;
            case "SAFE_FALL_DISTANCE", "SAFEFALLDISTANCE" -> Attribute.SAFE_FALL_DISTANCE;
            case "MINING_EFFICIENCY", "MININGEFFICIENCY" -> Attribute.MINING_EFFICIENCY;
            case "BLOCK_BREAK_SPEED", "BLOCKBREAKSPEED" -> Attribute.BLOCK_BREAK_SPEED;
            case "MAX_ABSORPTION", "MAXABSORPTION" -> Attribute.MAX_ABSORPTION;
            default -> {
                try {
                    if (org.bukkit.Bukkit.getServer() != null) {
                        yield org.bukkit.Registry.ATTRIBUTE.get(NamespacedKey.minecraft(norm.toLowerCase(Locale.ROOT)));
                    }
                    yield null;
                } catch (Throwable ignored) {
                    yield null;
                }
            }
        };
    }

    public static EquipmentSlotGroup resolveSlotGroup(String slotName) {
        if (slotName == null || slotName.isBlank()) return EquipmentSlotGroup.ANY;
        return switch (slotName.trim().toUpperCase(Locale.ROOT)) {
            case "MAINHAND", "MAIN_HAND" -> EquipmentSlotGroup.MAINHAND;
            case "OFFHAND", "OFF_HAND" -> EquipmentSlotGroup.OFFHAND;
            case "HAND" -> EquipmentSlotGroup.HAND;
            case "HEAD", "HELMET" -> EquipmentSlotGroup.HEAD;
            case "CHEST", "CHESTPLATE" -> EquipmentSlotGroup.CHEST;
            case "LEGS", "LEGGINGS" -> EquipmentSlotGroup.LEGS;
            case "FEET", "BOOTS" -> EquipmentSlotGroup.FEET;
            case "ARMOR" -> EquipmentSlotGroup.ARMOR;
            case "BODY" -> EquipmentSlotGroup.BODY;
            default -> EquipmentSlotGroup.ANY;
        };
    }

    /**
     * Returns all 16 canonical MC 26.3 item component keys supported by MythicExpansion.
     */
    public static List<String> supportedComponentKeys() {
        return List.of(
                "CustomModelData",
                "MaxDamage",
                "Unbreakable",
                "EnchantmentGlintOverride",
                "Consumable",
                "AttackRange",
                "BreakSound",
                "BlocksAttacks",
                "DeathProtection",
                "Equippable",
                "Tool",
                "Weapon",
                "HideTooltip",
                "Rarity",
                "MaxStackSize",
                "FireResistant"
        );
    }

    public static boolean parseComponentBool(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        return norm.equals("true") || norm.equals("yes") || norm.equals("1") || norm.equals("on");
    }

    public static org.bukkit.inventory.ItemRarity parseRarity(String raw) {
        if (raw == null || raw.isBlank()) return org.bukkit.inventory.ItemRarity.COMMON;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> org.bukkit.inventory.ItemRarity.UNCOMMON;
            case "RARE" -> org.bukkit.inventory.ItemRarity.RARE;
            case "EPIC" -> org.bukkit.inventory.ItemRarity.EPIC;
            default -> org.bukkit.inventory.ItemRarity.COMMON;
        };
    }

    public static org.bukkit.inventory.EquipmentSlot parseEquipmentSlot(String raw) {
        if (raw == null || raw.isBlank()) return org.bukkit.inventory.EquipmentSlot.HEAD;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "CHEST", "CHESTPLATE" -> org.bukkit.inventory.EquipmentSlot.CHEST;
            case "LEGS", "LEGGINGS" -> org.bukkit.inventory.EquipmentSlot.LEGS;
            case "FEET", "BOOTS" -> org.bukkit.inventory.EquipmentSlot.FEET;
            case "OFF_HAND", "OFFHAND" -> org.bukkit.inventory.EquipmentSlot.OFF_HAND;
            case "HAND", "MAIN_HAND", "MAINHAND" -> org.bukkit.inventory.EquipmentSlot.HAND;
            case "BODY" -> org.bukkit.inventory.EquipmentSlot.BODY;
            default -> org.bukkit.inventory.EquipmentSlot.HEAD;
        };
    }

    /**
     * Evaluates an integer-valued {@code MythicExpansion.Components} expression safely and clamps to {@code [min, max]}.
     */
    public int evaluateComponentInt(String expr, VariableContext context, int min, int max, int fallback) {
        if (expr == null || expr.isBlank() || variableResolver == null) {
            return fallback;
        }
        double val = variableResolver.resolveDouble(expr.trim(), context, Double.NaN);
        if (!Double.isFinite(val)) {
            return fallback;
        }
        int rounded = (int) Math.round(val);
        return Math.max(min, Math.min(max, rounded));
    }

    /**
     * Evaluates a floating-point {@code MythicExpansion.Components} expression safely and clamps to {@code [min, max]}.
     */
    public double evaluateComponentDouble(String expr, VariableContext context, double min, double max, double fallback) {
        if (expr == null || expr.isBlank() || variableResolver == null) {
            return fallback;
        }
        double val = variableResolver.resolveDouble(expr.trim(), context, Double.NaN);
        if (!Double.isFinite(val)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, val));
    }

    /**
     * Parses dynamic component expressions under {@code <Item>.MythicExpansion.Components}.
     */
    public static Map<String, String> parseComponentRulesFromSection(ConfigurationSection itemSection) {
        if (itemSection == null) {
            return Map.of();
        }
        ConfigurationSection compSec = itemSection.getConfigurationSection("MythicExpansion.Components");
        if (compSec == null) {
            return Map.of();
        }
        Map<String, String> map = new java.util.LinkedHashMap<>();
        for (String key : compSec.getKeys(false)) {
            Object raw = compSec.get(key);
            if (raw != null) {
                String val = String.valueOf(raw).trim();
                if (!val.isEmpty()) {
                    map.put(key.trim(), val);
                }
            }
        }
        return Map.copyOf(map);
    }

    /**
     * Evaluates and applies all 16 supported MC 26.3 {@code MythicExpansion.Components} entries onto a generated {@link ItemStack}
     * via Paper's {@code DataComponentTypes} API (zero NMS).
     */
    public boolean applyComponentRules(ItemStack stack, Map<String, String> rules, VariableContext context) {
        if (stack == null || rules == null || rules.isEmpty()) {
            return false;
        }
        boolean modified = false;
        ItemMeta meta = stack.getItemMeta();
        boolean metaModified = false;

        for (Map.Entry<String, String> entry : rules.entrySet()) {
            String key = entry.getKey().toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
            String rawVal = entry.getValue();
            try {
                switch (key) {
                    case "custommodeldata" -> {
                        if (meta != null) {
                            int cmd = evaluateComponentInt(rawVal, context, 0, Integer.MAX_VALUE, -1);
                            if (cmd >= 0) {
                                meta.setCustomModelData(cmd);
                                metaModified = true;
                            }
                        }
                    }
                    case "maxstacksize" -> {
                        int maxStack = evaluateComponentInt(rawVal, context, 1, 99, -1);
                        if (maxStack >= 1) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_STACK_SIZE, maxStack);
                            modified = true;
                        }
                    }
                    case "maxdamage" -> {
                        int maxDmg = evaluateComponentInt(rawVal, context, 1, Integer.MAX_VALUE, -1);
                        if (maxDmg >= 1) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_DAMAGE, maxDmg);
                            modified = true;
                        }
                    }
                    case "unbreakable" -> {
                        if (parseComponentBool(rawVal)) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.UNBREAKABLE);
                        } else {
                            stack.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.UNBREAKABLE);
                        }
                        modified = true;
                    }
                    case "enchantmentglintoverride" -> {
                        stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,
                                parseComponentBool(rawVal));
                        modified = true;
                    }
                    case "consumable" -> {
                        if (parseComponentBool(rawVal)) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE,
                                    io.papermc.paper.datacomponent.item.Consumable.consumable().build());
                        } else {
                            double sec = evaluateComponentDouble(rawVal, context, 0.1, 60.0, -1.0);
                            if (sec > 0.0) {
                                stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE,
                                        io.papermc.paper.datacomponent.item.Consumable.consumable()
                                                .consumeSeconds((float) sec).build());
                            } else {
                                stack.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE);
                            }
                        }
                        modified = true;
                    }
                    case "attackrange" -> {
                        double maxReach = evaluateComponentDouble(rawVal, context, 0.5, 64.0, -1.0);
                        if (maxReach > 0.0) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.ATTACK_RANGE,
                                    io.papermc.paper.datacomponent.item.AttackRange.attackRange()
                                            .maxReach((float) maxReach).build());
                            modified = true;
                        }
                    }
                    case "breaksound" -> {
                        if (!rawVal.isBlank()) {
                            String normalized = rawVal.trim().toLowerCase(Locale.ROOT).replace('_', '.');
                            net.kyori.adventure.key.Key soundKey = normalized.contains(":")
                                    ? net.kyori.adventure.key.Key.key(normalized)
                                    : net.kyori.adventure.key.Key.key(net.kyori.adventure.key.Key.MINECRAFT_NAMESPACE, normalized);
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.BREAK_SOUND, soundKey);
                            modified = true;
                        }
                    }
                    case "blocksattacks" -> {
                        if (parseComponentBool(rawVal)) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS,
                                    io.papermc.paper.datacomponent.item.BlocksAttacks.blocksAttacks().build());
                        } else {
                            stack.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS);
                        }
                        modified = true;
                    }
                    case "deathprotection" -> {
                        if (parseComponentBool(rawVal)) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.DEATH_PROTECTION,
                                    io.papermc.paper.datacomponent.item.DeathProtection.deathProtection().build());
                        } else {
                            stack.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.DEATH_PROTECTION);
                        }
                        modified = true;
                    }
                    case "equippable" -> {
                        if (!rawVal.isBlank()) {
                            org.bukkit.inventory.EquipmentSlot slot = parseEquipmentSlot(rawVal);
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE,
                                    io.papermc.paper.datacomponent.item.Equippable.equippable(slot).build());
                            modified = true;
                        }
                    }
                    case "tool" -> {
                        double speed = evaluateComponentDouble(rawVal, context, 0.1, 100.0, -1.0);
                        if (speed > 0.0) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.TOOL,
                                    io.papermc.paper.datacomponent.item.Tool.tool()
                                            .defaultMiningSpeed((float) speed).build());
                            modified = true;
                        } else if (parseComponentBool(rawVal)) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.TOOL,
                                    io.papermc.paper.datacomponent.item.Tool.tool().build());
                            modified = true;
                        }
                    }
                    case "weapon" -> {
                        int dmgPerAtk = evaluateComponentInt(rawVal, context, 0, 100, -1);
                        if (dmgPerAtk >= 0) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.WEAPON,
                                    io.papermc.paper.datacomponent.item.Weapon.weapon()
                                            .itemDamagePerAttack(dmgPerAtk).build());
                            modified = true;
                        } else if (parseComponentBool(rawVal)) {
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.WEAPON,
                                    io.papermc.paper.datacomponent.item.Weapon.weapon().build());
                            modified = true;
                        }
                    }
                    case "hidetooltip" -> {
                        stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.TOOLTIP_DISPLAY,
                                io.papermc.paper.datacomponent.item.TooltipDisplay.tooltipDisplay()
                                        .hideTooltip(parseComponentBool(rawVal)).build());
                        modified = true;
                    }
                    case "rarity" -> {
                        stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.RARITY, parseRarity(rawVal));
                        modified = true;
                    }
                    case "fireresistant" -> {
                        if (parseComponentBool(rawVal) && org.bukkit.Bukkit.getServer() != null) {
                            var reg = io.papermc.paper.registry.RegistryAccess.registryAccess()
                                    .getRegistry(io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE);
                            var fireTag = reg.getTag(io.papermc.paper.registry.keys.tags.DamageTypeTagKeys.IS_FIRE);
                            stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE_RESISTANT,
                                    io.papermc.paper.datacomponent.item.DamageResistant.damageResistant(fireTag));
                            modified = true;
                        } else if (!parseComponentBool(rawVal)) {
                            stack.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE_RESISTANT);
                            modified = true;
                        }
                    }
                    default -> {}
                }
            } catch (Throwable ignored) {
                // Skip invalid or unsupported component values cleanly
            }
        }
        if (metaModified && meta != null) {
            stack.setItemMeta(meta);
            modified = true;
        }
        return modified;
    }

    private static String sanitizeKey(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }
}
