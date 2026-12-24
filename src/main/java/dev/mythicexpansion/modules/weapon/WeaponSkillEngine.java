package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.bukkit.MythicBukkit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates player class weapon form switching, item_model / ItemsAdder visual swapping,
 * cooldown checks, ActionBar HUD feedback, and MythicMobs Free skill invocation.
 */
public final class WeaponSkillEngine {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final WeaponRegistry registry;
    private final WeaponCooldownManager cooldownManager;
    private final VariableStore variableStore;
    private final ItemsAdderBridge itemsAdderBridge;
    private boolean actionBarHudEnabled;

    public WeaponSkillEngine(
            WeaponRegistry registry,
            WeaponCooldownManager cooldownManager,
            VariableStore variableStore,
            boolean actionBarHudEnabled
    ) {
        this(registry, cooldownManager, variableStore, ItemsAdderBridge.disabled(null), actionBarHudEnabled);
    }

    public WeaponSkillEngine(
            WeaponRegistry registry,
            WeaponCooldownManager cooldownManager,
            VariableStore variableStore,
            ItemsAdderBridge itemsAdderBridge,
            boolean actionBarHudEnabled
    ) {
        this.registry = registry;
        this.cooldownManager = cooldownManager;
        this.variableStore = variableStore;
        this.itemsAdderBridge = itemsAdderBridge != null ? itemsAdderBridge : ItemsAdderBridge.disabled(null);
        this.actionBarHudEnabled = actionBarHudEnabled;
    }

    public void setActionBarHudEnabled(boolean enabled) {
        this.actionBarHudEnabled = enabled;
    }

    public String getForm(UUID playerId, WeaponDefinition weapon) {
        if (playerId == null || weapon == null) {
            return "DEFAULT";
        }
        return getForm(playerId, weapon.formVariable(), weapon.defaultForm());
    }

    public String getForm(UUID playerId, String varName, String defaultForm) {
        if (playerId == null || varName == null || varName.isBlank()) {
            return defaultForm != null ? defaultForm.toUpperCase(Locale.ROOT) : "DEFAULT";
        }
        return variableStore.getEntity(playerId, varName)
                .map(Object::toString)
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .orElse(defaultForm != null ? defaultForm.toUpperCase(Locale.ROOT) : "DEFAULT");
    }

    public String toggleForm(
            Player player,
            WeaponDefinition weapon,
            boolean updateItemModel,
            boolean notify
    ) {
        if (player == null || weapon == null) {
            return "DEFAULT";
        }
        String current = getForm(player.getUniqueId(), weapon);
        String next = weapon.nextForm(current);
        return setForm(player, weapon, next, updateItemModel, notify);
    }

    public String setForm(
            Player player,
            WeaponDefinition weapon,
            String targetForm,
            boolean updateItemModel,
            boolean notify
    ) {
        String normalized = targetForm == null || targetForm.isBlank()
                ? (weapon != null ? weapon.defaultForm() : "DEFAULT")
                : targetForm.trim().toUpperCase(Locale.ROOT);
        String varName = weapon != null ? weapon.formVariable() : "weapon_form";
        variableStore.setEntity(player.getUniqueId(), varName, normalized);

        if (updateItemModel && weapon != null) {
            ItemStack held = player.getInventory().getItemInMainHand();
            boolean iaApplied = false;
            if (itemsAdderBridge.isAvailable()) {
                String iaId = weapon.getItemsAdderIdForForm(normalized);
                if (iaId != null && !iaId.isBlank()) {
                    iaApplied = itemsAdderBridge.applyVisualFromCustomStack(held, iaId);
                }
            }
            if (!iaApplied) {
                String modelKeyStr = weapon.getItemModelForForm(normalized);
                applyItemModel(held, modelKeyStr);
            }
        }
        if (notify && actionBarHudEnabled && (weapon == null || weapon.actionBarEnabled())) {
            NamedTextColor col = normalized.equals("RANGED") ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.AQUA;
            player.sendActionBar(Component.text()
                    .append(Component.text("✦ Form: ", NamedTextColor.GRAY))
                    .append(Component.text(normalized, col))
                    .build());
        }
        return normalized;
    }

    public void setFormRaw(UUID playerId, String varName, String form) {
        if (playerId == null || varName == null || varName.isBlank() || form == null || form.isBlank()) {
            return;
        }
        variableStore.setEntity(playerId, varName, form.trim().toUpperCase(Locale.ROOT));
    }

    public String toggleFormRaw(UUID playerId, String varName, List<String> forms) {
        List<String> valid = (forms == null || forms.isEmpty()) ? List.of("MELEE", "RANGED") : forms.stream()
                .filter(f -> f != null && !f.isBlank())
                .map(f -> f.trim().toUpperCase(Locale.ROOT))
                .toList();
        String current = getForm(playerId, varName, valid.get(0));
        int idx = valid.indexOf(current);
        String next = valid.get(idx < 0 ? 0 : (idx + 1) % valid.size());
        setFormRaw(playerId, varName, next);
        return next;
    }

    public boolean trigger(Player player, WeaponDefinition weapon, WeaponTriggerType trigger) {
        if (player == null || weapon == null || trigger == null) {
            return false;
        }
        WeaponSkillBinding binding = weapon.getBinding(trigger);
        if (binding == null) {
            return false;
        }
        String form = getForm(player.getUniqueId(), weapon);
        String skillName = binding.resolveSkill(form);
        if (skillName == null || skillName.isBlank()) {
            return false;
        }

        double cooldown = weapon.noCooldown() ? 0.0 : binding.resolveCooldown(form);
        if (cooldown > 0.0 && cooldownManager.isOnCooldown(player.getUniqueId(), weapon.id(), trigger)) {
            if (actionBarHudEnabled && weapon.actionBarEnabled()) {
                double rem = cooldownManager.getRemainingSeconds(player.getUniqueId(), weapon.id(), trigger);
                player.sendActionBar(Component.text()
                        .append(Component.text("[" + form + "] ", NamedTextColor.DARK_PURPLE))
                        .append(Component.text(binding.displayName() + " ", NamedTextColor.GRAY))
                        .append(Component.text(String.format(Locale.ROOT, "%.1fs", rem), NamedTextColor.RED))
                        .build());
            }
            return false;
        }

        boolean ok = castMythicSkill(player, skillName);
        if (ok) {
            if (cooldown > 0.0) {
                cooldownManager.setCooldown(player.getUniqueId(), weapon.id(), trigger, cooldown);
            }
            if (actionBarHudEnabled && weapon.actionBarEnabled()) {
                NamedTextColor fCol = form.equals("RANGED") ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.AQUA;
                player.sendActionBar(Component.text()
                        .append(Component.text("[" + form + "] ", fCol))
                        .append(Component.text(binding.displayName(), NamedTextColor.WHITE))
                        .build());
            }
        }
        return ok;
    }

    public void showHoldProgress(Player player, WeaponDefinition weapon, double progress) {
        if (!actionBarHudEnabled || !weapon.actionBarEnabled()) {
            return;
        }
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, progress)) * 10.0);
        String bar = "█".repeat(filled) + "░".repeat(10 - filled);
        String nextForm = weapon.nextForm(getForm(player.getUniqueId(), weapon));
        player.sendActionBar(Component.text()
                .append(Component.text("Shift ", NamedTextColor.LIGHT_PURPLE))
                .append(Component.text("[" + bar + "] ", NamedTextColor.DARK_PURPLE))
                .append(Component.text("→ " + nextForm, NamedTextColor.WHITE))
                .build());
    }

    /**
     * Gives a weapon by MythicExpansion ID. Priority:
     * 1. ItemsAdder CustomStack (when installed & configured)
     * 2. MythicMobs ItemExecutor template (when installed)
     * 3. Fallback Paper ItemStack with item_model + PDC tag so {@code /mx weapon give} always works.
     */
    public Optional<ItemStack> createWeaponStack(String weaponId) {
        Optional<WeaponDefinition> defOpt = registry.getById(weaponId);
        if (defOpt.isEmpty()) {
            return Optional.empty();
        }
        WeaponDefinition def = defOpt.get();
        ItemStack stack = null;

        // 1. Try ItemsAdder CustomStack first if available
        if (itemsAdderBridge.isAvailable()) {
            for (String iaId : def.itemsAdderIds()) {
                Optional<ItemStack> candidate = itemsAdderBridge.createItemStack(iaId);
                if (candidate.isPresent()) {
                    stack = candidate.get();
                    break;
                }
            }
            if (stack == null) {
                String defaultIa = def.getItemsAdderIdForForm(def.defaultForm());
                if (defaultIa != null) {
                    stack = itemsAdderBridge.createItemStack(defaultIa).orElse(null);
                }
            }
        }

        // 2. Try official MythicMobs ItemExecutor
        if (stack == null) {
            try {
                if (MythicBukkit.inst() != null && MythicBukkit.inst().getItemManager() != null) {
                    for (String mythicId : def.mythicItemIds()) {
                        ItemStack candidate = MythicBukkit.inst().getItemManager().getItemStack(mythicId);
                        if (candidate != null && !candidate.getType().isAir()) {
                            stack = candidate;
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 3. Clean Paper fallback ItemStack
        if (stack == null) {
            Material mat = Material.matchMaterial(def.fallbackMaterial());
            if (mat == null || !mat.isItem()) {
                mat = Material.NETHERITE_SWORD;
            }
            stack = new ItemStack(mat);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.displayName(LEGACY.deserialize(def.displayName()));
                meta.setUnbreakable(true);
                meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
                meta.lore(List.of(
                        Component.text("Hold Shift (1s): Switch Melee / Ranged Form", NamedTextColor.LIGHT_PURPLE),
                        Component.text("LMB / RMB / Double Shift / Shift+LMB / Shift+RMB", NamedTextColor.GRAY),
                        Component.text("MythicExpansion • BetterModel & ItemsAdder Ready", NamedTextColor.DARK_PURPLE)
                ));
                stack.setItemMeta(meta);
            }
        }

        // Tag with weapon_id PDC + default item_model for reliable detection and form swapping
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (registry.getWeaponIdKey() != null) {
                meta.getPersistentDataContainer().set(registry.getWeaponIdKey(), PersistentDataType.STRING, def.id());
            }
            if (!itemsAdderBridge.isAvailable() || !meta.hasCustomModelData()) {
                String defaultModel = def.getItemModelForForm(def.defaultForm());
                if (defaultModel != null && !defaultModel.isBlank()) {
                    NamespacedKey key = NamespacedKey.fromString(defaultModel);
                    if (key != null) {
                        meta.setItemModel(key);
                    }
                }
            }
            stack.setItemMeta(meta);
        }
        return Optional.of(stack);
    }

    public static void applyItemModel(ItemStack stack, String modelKeyStr) {
        if (stack == null || stack.getType().isAir() || modelKeyStr == null || modelKeyStr.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(modelKeyStr.trim());
        if (key == null) {
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setItemModel(key);
            stack.setItemMeta(meta);
        }
    }

    private boolean castMythicSkill(Player player, String skillName) {
        try {
            if (MythicBukkit.inst() != null && MythicBukkit.inst().getAPIHelper() != null) {
                return MythicBukkit.inst().getAPIHelper().castSkill(player, skillName);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
