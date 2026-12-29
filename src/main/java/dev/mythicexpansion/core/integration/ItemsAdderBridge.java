package dev.mythicexpansion.core.integration;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * Optional runtime bridge to ItemsAdder (3.x / 4.x) using cached reflection.
 * Keeps ItemsAdder off the compile classpath and degrades gracefully when not installed.
 */
public final class ItemsAdderBridge {

    private final boolean available;
    private final Logger logger;

    private final Method byItemStackMethod;
    private final Method getInstanceMethod;
    private final Method getNamespacedIdMethod;
    private final Method getItemStackMethod;

    private ItemsAdderBridge(
            boolean available,
            Logger logger,
            Method byItemStackMethod,
            Method getInstanceMethod,
            Method getNamespacedIdMethod,
            Method getItemStackMethod
    ) {
        this.available = available;
        this.logger = logger;
        this.byItemStackMethod = byItemStackMethod;
        this.getInstanceMethod = getInstanceMethod;
        this.getNamespacedIdMethod = getNamespacedIdMethod;
        this.getItemStackMethod = getItemStackMethod;
    }

    public static ItemsAdderBridge disabled(Logger logger) {
        return new ItemsAdderBridge(false, logger, null, null, null, null);
    }

    public static ItemsAdderBridge detect(Plugin ownerPlugin, Logger logger) {
        try {
            Plugin ia = Bukkit.getPluginManager().getPlugin("ItemsAdder");
            if (ia == null || !ia.isEnabled()) {
                return disabled(logger);
            }
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Method byItemStack = customStackClass.getMethod("byItemStack", ItemStack.class);
            Method getInstance = customStackClass.getMethod("getInstance", String.class);
            Method getNamespacedId = customStackClass.getMethod("getNamespacedID");
            Method getItemStack = customStackClass.getMethod("getItemStack");

            if (logger != null) {
                logger.info("Detected ItemsAdder runtime API; custom item resolution & form visual swapping enabled.");
            }
            return new ItemsAdderBridge(true, logger, byItemStack, getInstance, getNamespacedId, getItemStack);
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("ItemsAdder detected but CustomStack API reflection failed; falling back to disabled bridge: " + ex.getMessage());
            }
            return disabled(logger);
        }
    }

    public boolean isAvailable() {
        return available;
    }

    /**
     * Resolves an ItemsAdder namespaced ID (e.g. {@code amethyst_spear:amethyst_spear_melee}) from an ItemStack.
     */
    public Optional<String> getNamespacedId(ItemStack item) {
        if (!available || item == null || item.getType().isAir()) {
            return Optional.empty();
        }
        try {
            Object cs = byItemStackMethod.invoke(null, item);
            if (cs == null) {
                return Optional.empty();
            }
            Object id = getNamespacedIdMethod.invoke(cs);
            if (id instanceof String s && !s.isBlank()) {
                return Optional.of(s.trim());
            }
        } catch (Throwable ex) {
            if (logger != null) {
                logger.fine("ItemsAdder getNamespacedId failed: " + ex.getMessage());
            }
        }
        return Optional.empty();
    }

    /**
     * Creates a cloned ItemStack for the given ItemsAdder namespaced ID.
     */
    public Optional<ItemStack> createItemStack(String namespacedId) {
        if (!available || namespacedId == null || namespacedId.isBlank()) {
            return Optional.empty();
        }
        try {
            Object cs = getInstanceMethod.invoke(null, namespacedId.trim());
            if (cs == null) {
                return Optional.empty();
            }
            Object stack = getItemStackMethod.invoke(cs);
            if (stack instanceof ItemStack is && !is.getType().isAir()) {
                return Optional.of(is.clone());
            }
        } catch (Throwable ex) {
            if (logger != null) {
                logger.fine("ItemsAdder createItemStack failed for '" + namespacedId + "': " + ex.getMessage());
            }
        }
        return Optional.empty();
    }

    /**
     * Copies visual model properties ({@code CustomModelData} and/or {@code ItemModel}) from an ItemsAdder
     * {@code CustomStack} onto {@code target} while preserving enchantments, durability, PDC, and lore.
     */
    public boolean applyVisualFromCustomStack(ItemStack target, String namespacedId) {
        if (!available || target == null || target.getType().isAir() || namespacedId == null || namespacedId.isBlank()) {
            return false;
        }
        Optional<ItemStack> templateOpt = createItemStack(namespacedId);
        if (templateOpt.isEmpty()) {
            return false;
        }
        ItemStack template = templateOpt.get();
        ItemMeta srcMeta = template.getItemMeta();
        ItemMeta dstMeta = target.getItemMeta();
        if (srcMeta == null || dstMeta == null) {
            return false;
        }
        boolean applied = false;
        if (srcMeta.hasItemModel()) {
            NamespacedKey modelKey = srcMeta.getItemModel();
            if (modelKey != null) {
                dstMeta.setItemModel(modelKey);
                applied = true;
            }
        }
        if (copyCustomModelDataComponent(srcMeta, dstMeta)) {
            applied = true;
        } else if (srcMeta.hasCustomModelData()) {
            dstMeta.setCustomModelData(srcMeta.getCustomModelData());
            applied = true;
        }
        if (applied) {
            target.setItemMeta(dstMeta);
        }
        return applied;
    }

    /**
     * Copies {@code CustomModelDataComponent} when present. Falls back gracefully on Paper {@code 1.21.4},
     * which exposes {@code get/setCustomModelDataComponent} without {@code hasCustomModelDataComponent}.
     */
    static boolean copyCustomModelDataComponent(ItemMeta srcMeta, ItemMeta dstMeta) {
        if (srcMeta == null || dstMeta == null) {
            return false;
        }
        try {
            if (srcMeta.hasCustomModelDataComponent()) {
                dstMeta.setCustomModelDataComponent(srcMeta.getCustomModelDataComponent());
                return true;
            }
            return false;
        } catch (NoSuchMethodError | UnsupportedOperationException ignored) {
            try {
                var comp = srcMeta.getCustomModelDataComponent();
                if (comp != null && (!comp.getFloats().isEmpty()
                        || !comp.getFlags().isEmpty()
                        || !comp.getStrings().isEmpty()
                        || !comp.getColors().isEmpty())) {
                    dstMeta.setCustomModelDataComponent(comp);
                    return true;
                }
            } catch (Throwable ignoredFallback) {
                return false;
            }
            return false;
        }
    }
}
