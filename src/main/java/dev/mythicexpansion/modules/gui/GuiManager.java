package dev.mythicexpansion.modules.gui;

import dev.mythicexpansion.core.config.PluginConfig;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.items.MythicItem;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Inventory-based GUI editor for browsing and safely editing MythicMobs and MythicItems.
 * Supports search, pagination, mob/item editing (display, health, damage, lore, enchantments,
 * attributes), confirmation prompts before destructive actions, and backed-up YAML persistence.
 */
public final class GuiManager implements Listener {

    public enum ViewType {
        MAIN_MENU,
        MOB_BROWSER,
        MOB_EDITOR,
        ITEM_BROWSER,
        ITEM_EDITOR,
        CONFIRM
    }

    private static final class MxInventoryHolder implements InventoryHolder {
        final ViewType viewType;
        final Map<Integer, Runnable> clickActions = new LinkedHashMap<>();
        Inventory inventory;

        MxInventoryHolder(ViewType viewType) {
            this.viewType = viewType;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private record ChatPrompt(String promptLabel, Consumer<String> onInput) {}

    private final Plugin plugin;
    private volatile PluginConfig config;
    private volatile SafeYamlPersistence persistence;
    private final Map<UUID, ChatPrompt> pendingPrompts = new ConcurrentHashMap<>();

    public GuiManager(Plugin plugin, PluginConfig config) {
        this.plugin = plugin;
        reload(config);
    }

    public void reload(PluginConfig newConfig) {
        this.config = newConfig;
        this.persistence = new SafeYamlPersistence(
                plugin.getDataFolder().toPath().resolve(newConfig.getBackupDirectory()),
                newConfig.getMaxBackupsPerFile()
        );
    }

    public void shutdown() {
        pendingPrompts.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof MxInventoryHolder) {
                player.closeInventory();
            }
        }
    }

    public void openMainMenu(Player player) {
        if (!player.hasPermission("mythicexpansion.gui.menu")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.menu", NamedTextColor.RED));
            return;
        }
        MxInventoryHolder holder = new MxInventoryHolder(ViewType.MAIN_MENU);
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("MythicExpansion Editor", NamedTextColor.AQUA));
        holder.inventory = inv;

        inv.setItem(11, icon(Material.ZOMBIE_HEAD, "Browse MythicMobs", NamedTextColor.GREEN,
                List.of("Search, paginate, and edit mob YAML safely.", "Permission: mythicexpansion.gui.mobs.browse")));
        holder.clickActions.put(11, () -> openMobBrowser(player, "", 0));

        inv.setItem(13, icon(Material.DIAMOND_SWORD, "Browse MythicItems", NamedTextColor.GOLD,
                List.of("Inspect & edit item lore, enchantments, attributes.", "Permission: mythicexpansion.gui.items.browse")));
        holder.clickActions.put(13, () -> openItemBrowser(player, "", 0));

        inv.setItem(15, icon(Material.BOOK, "Safe YAML Guarantee", NamedTextColor.YELLOW,
                List.of("Automatic backups before every write.", "Unknown YAML fields are preserved.", "Unsupported properties are clearly marked.")));

        player.openInventory(inv);
    }

    public void openMobBrowser(Player player, String query, int page) {
        if (!player.hasPermission("mythicexpansion.gui.mobs.browse")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.mobs.browse", NamedTextColor.RED));
            return;
        }
        String normQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<MythicMob> mobs = MythicBukkit.inst().getMobManager().getMobTypes().stream()
                .filter(m -> normQuery.isEmpty() || m.getInternalName().toLowerCase(Locale.ROOT).contains(normQuery))
                .sorted(Comparator.comparing(MythicMob::getInternalName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int perPage = Math.min(45, Math.max(9, config.getGuiItemsPerPage()));
        int totalPages = Math.max(1, (int) Math.ceil(mobs.size() / (double) perPage));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.MOB_BROWSER);
        String title = "Mobs (" + (clampedPage + 1) + "/" + totalPages + ")" + (normQuery.isEmpty() ? "" : " [" + normQuery + "]");
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text(title, NamedTextColor.GREEN));
        holder.inventory = inv;

        int start = clampedPage * perPage;
        for (int i = 0; i < perPage && (start + i) < mobs.size(); i++) {
            MythicMob mob = mobs.get(start + i);
            String fileName = mob.getFile() != null ? mob.getFile().getName() : "unknown";
            inv.setItem(i, icon(Material.SPAWNER, mob.getInternalName(), NamedTextColor.AQUA, List.of(
                    "Entity: " + mob.getEntityTypeString(),
                    "File: " + fileName,
                    "Click to edit supported properties"
            )));
            holder.clickActions.put(i, () -> openMobEditor(player, mob.getInternalName()));
        }

        addBrowserFooter(inv, holder, player, clampedPage, totalPages,
                () -> openMobBrowser(player, normQuery, clampedPage - 1),
                () -> openMobBrowser(player, normQuery, clampedPage + 1),
                () -> requestChatInput(player, "Enter mob search filter (or 'clear' / 'cancel'):",
                        input -> openMobBrowser(player, input.equalsIgnoreCase("clear") ? "" : input, 0))
        );
        player.openInventory(inv);
    }

    public void openMobEditor(Player player, String mobName) {
        if (!player.hasPermission("mythicexpansion.gui.mobs.edit")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.mobs.edit", NamedTextColor.RED));
            return;
        }
        Optional<MythicMob> opt = MythicBukkit.inst().getMobManager().getMythicMob(mobName);
        if (opt.isEmpty()) {
            player.sendMessage(Component.text("MythicMob not found: " + mobName, NamedTextColor.RED));
            return;
        }
        MythicMob mob = opt.get();
        File file = mob.getFile();
        if (file == null || !file.isFile()) {
            player.sendMessage(Component.text("Cannot edit '" + mobName + "': backing YAML file unavailable.", NamedTextColor.RED));
            return;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String prefix = mob.getInternalName() + ".";
        String display = yaml.getString(prefix + "Display", mob.getInternalName());
        String type = yaml.getString(prefix + "Type", mob.getEntityTypeString());
        double health = yaml.getDouble(prefix + "Health", 20.0);
        double damage = yaml.getDouble(prefix + "Damage", 5.0);
        double armor = yaml.getDouble(prefix + "Armor", 0.0);

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.MOB_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 36, Component.text("Edit Mob: " + mob.getInternalName(), NamedTextColor.GREEN));
        holder.inventory = inv;

        inv.setItem(10, icon(Material.NAME_TAG, "Display Name", NamedTextColor.YELLOW, List.of("Current: " + display, "Click to edit")));
        holder.clickActions.put(10, () -> requestChatInput(player, "Enter new Display name (or 'cancel'):",
                val -> saveMobField(player, file, mob.getInternalName(), "Display", val)));

        inv.setItem(11, icon(Material.ZOMBIE_SPAWN_EGG, "Entity Type", NamedTextColor.GOLD, List.of("Current: " + type, "Click to edit (e.g. ZOMBIE, SKELETON)")));
        holder.clickActions.put(11, () -> requestChatInput(player, "Enter valid Bukkit EntityType (or 'cancel'):",
                val -> saveMobField(player, file, mob.getInternalName(), "Type", val.toUpperCase(Locale.ROOT))));

        inv.setItem(12, icon(Material.RED_DYE, "Health", NamedTextColor.RED, List.of("Current: " + health, "Click to edit (must be > 0)")));
        holder.clickActions.put(12, () -> requestChatInput(player, "Enter new Health number (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Health", d))));

        inv.setItem(13, icon(Material.IRON_SWORD, "Damage", NamedTextColor.RED, List.of("Current: " + damage, "Click to edit (must be >= 0)")));
        holder.clickActions.put(13, () -> requestChatInput(player, "Enter new Damage number (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Damage", d))));

        inv.setItem(14, icon(Material.IRON_CHESTPLATE, "Armor", NamedTextColor.AQUA, List.of("Current: " + armor, "Click to edit (must be >= 0)")));
        holder.clickActions.put(14, () -> requestChatInput(player, "Enter new Armor number (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Armor", d))));

        inv.setItem(16, icon(Material.BARRIER, "Unsupported Properties (Preserved)", NamedTextColor.GRAY,
                List.of("Complex sections (Skills, AIGoalSelectors, BossBar, Drops)", "are NOT editable here and are preserved untouched.")));

        inv.setItem(31, icon(Material.ARROW, "Back to Mob Browser", NamedTextColor.WHITE, List.of()));
        holder.clickActions.put(31, () -> openMobBrowser(player, "", 0));

        player.openInventory(inv);
    }

    public void openItemBrowser(Player player, String query, int page) {
        if (!player.hasPermission("mythicexpansion.gui.items.browse")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.items.browse", NamedTextColor.RED));
            return;
        }
        String normQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<MythicItem> items = MythicBukkit.inst().getItemManager().getItems().stream()
                .filter(it -> normQuery.isEmpty() || it.getInternalName().toLowerCase(Locale.ROOT).contains(normQuery))
                .sorted(Comparator.comparing(MythicItem::getInternalName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int perPage = Math.min(45, Math.max(9, config.getGuiItemsPerPage()));
        int totalPages = Math.max(1, (int) Math.ceil(items.size() / (double) perPage));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ITEM_BROWSER);
        String title = "Items (" + (clampedPage + 1) + "/" + totalPages + ")" + (normQuery.isEmpty() ? "" : " [" + normQuery + "]");
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text(title, NamedTextColor.GOLD));
        holder.inventory = inv;

        int start = clampedPage * perPage;
        for (int i = 0; i < perPage && (start + i) < items.size(); i++) {
            MythicItem item = items.get(start + i);
            Material iconMat = item.getMaterial() != null && !item.getMaterial().isAir() ? item.getMaterial() : Material.PAPER;
            String fileName = item.getFile() != null ? item.getFile().getName() : "unknown";
            inv.setItem(i, icon(iconMat, item.getInternalName(), NamedTextColor.GOLD, List.of(
                    "Material: " + iconMat.name(),
                    "File: " + fileName,
                    "Click to edit lore, enchantments, attributes"
            )));
            holder.clickActions.put(i, () -> openItemEditor(player, item.getInternalName()));
        }

        addBrowserFooter(inv, holder, player, clampedPage, totalPages,
                () -> openItemBrowser(player, normQuery, clampedPage - 1),
                () -> openItemBrowser(player, normQuery, clampedPage + 1),
                () -> requestChatInput(player, "Enter item search filter (or 'clear' / 'cancel'):",
                        input -> openItemBrowser(player, input.equalsIgnoreCase("clear") ? "" : input, 0))
        );
        player.openInventory(inv);
    }

    public void openItemEditor(Player player, String itemName) {
        if (!player.hasPermission("mythicexpansion.gui.items.edit")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.items.edit", NamedTextColor.RED));
            return;
        }
        Optional<MythicItem> opt = MythicBukkit.inst().getItemManager().getItem(itemName);
        if (opt.isEmpty()) {
            player.sendMessage(Component.text("MythicItem not found: " + itemName, NamedTextColor.RED));
            return;
        }
        MythicItem item = opt.get();
        File file = item.getFile();
        if (file == null || !file.isFile()) {
            player.sendMessage(Component.text("Cannot edit '" + itemName + "': backing YAML file unavailable.", NamedTextColor.RED));
            return;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String prefix = item.getInternalName() + ".";
        String display = yaml.getString(prefix + "Display", item.getInternalName());
        String matId = yaml.getString(prefix + "Id", item.getMaterial() != null ? item.getMaterial().name() : "STONE");
        List<String> lore = new ArrayList<>(yaml.getStringList(prefix + "Lore"));
        List<String> enchants = new ArrayList<>(yaml.getStringList(prefix + "Enchantments"));
        double mainHandDamage = yaml.getDouble(prefix + "Attributes.MainHand.Damage", 0.0);

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ITEM_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 36, Component.text("Edit Item: " + item.getInternalName(), NamedTextColor.GOLD));
        holder.inventory = inv;

        inv.setItem(10, icon(Material.NAME_TAG, "Display Name", NamedTextColor.YELLOW, List.of("Current: " + display, "Click to edit")));
        holder.clickActions.put(10, () -> requestChatInput(player, "Enter new Item Display name (or 'cancel'):",
                val -> saveItemField(player, file, item.getInternalName(), "Display", val)));

        inv.setItem(11, icon(Material.ANVIL, "Material Id", NamedTextColor.AQUA, List.of("Current: " + matId, "Click to edit (e.g. DIAMOND_SWORD)")));
        holder.clickActions.put(11, () -> requestChatInput(player, "Enter valid Bukkit Material name (or 'cancel'):",
                val -> saveItemField(player, file, item.getInternalName(), "Id", val.toUpperCase(Locale.ROOT))));

        List<String> lorePreview = new ArrayList<>();
        lorePreview.add("Lines: " + lore.size());
        lorePreview.add("Click to append a lore line");
        inv.setItem(12, icon(Material.WRITABLE_BOOK, "Add Lore Line", NamedTextColor.GREEN, lorePreview));
        holder.clickActions.put(12, () -> requestChatInput(player, "Enter new Lore line to append (or 'cancel'):", val -> {
            lore.add(val);
            saveItemField(player, file, item.getInternalName(), "Lore", lore);
        }));

        inv.setItem(13, icon(Material.ENCHANTED_BOOK, "Add Enchantment", NamedTextColor.LIGHT_PURPLE,
                List.of("Current count: " + enchants.size(), "Format: SHARPNESS:5")));
        holder.clickActions.put(13, () -> requestChatInput(player, "Enter Enchantment as NAME:LEVEL (e.g. SHARPNESS:5):", val -> {
            enchants.add(val.toUpperCase(Locale.ROOT));
            saveItemField(player, file, item.getInternalName(), "Enchantments", enchants);
        }));

        inv.setItem(14, icon(Material.DIAMOND_SWORD, "MainHand Damage Attribute", NamedTextColor.RED,
                List.of("Current: " + mainHandDamage, "Click to edit")));
        holder.clickActions.put(14, () -> requestChatInput(player, "Enter MainHand Damage attribute value:",
                val -> parseDoubleAndRun(player, val, d -> saveItemField(player, file, item.getInternalName(), "Attributes.MainHand.Damage", d))));

        inv.setItem(15, icon(Material.TNT, "Clear Lore (Confirm)", NamedTextColor.RED,
                List.of("Destructive action — requires confirmation.")));
        holder.clickActions.put(15, () -> openConfirm(player, "Clear all lore on " + item.getInternalName() + "?",
                () -> saveItemField(player, file, item.getInternalName(), "Lore", List.of()),
                () -> openItemEditor(player, item.getInternalName())));

        inv.setItem(16, icon(Material.BARRIER, "Clear Enchantments (Confirm)", NamedTextColor.RED,
                List.of("Destructive action — requires confirmation.")));
        holder.clickActions.put(16, () -> openConfirm(player, "Clear all enchantments on " + item.getInternalName() + "?",
                () -> saveItemField(player, file, item.getInternalName(), "Enchantments", List.of()),
                () -> openItemEditor(player, item.getInternalName())));

        inv.setItem(31, icon(Material.ARROW, "Back to Item Browser", NamedTextColor.WHITE, List.of()));
        holder.clickActions.put(31, () -> openItemBrowser(player, "", 0));

        player.openInventory(inv);
    }

    public void openConfirm(Player player, String title, Runnable onConfirm, Runnable onCancel) {
        MxInventoryHolder holder = new MxInventoryHolder(ViewType.CONFIRM);
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("Confirm Action", NamedTextColor.RED));
        holder.inventory = inv;

        inv.setItem(11, icon(Material.LIME_WOOL, "CONFIRM", NamedTextColor.GREEN, List.of(title, "A YAML backup will be created first.")));
        holder.clickActions.put(11, onConfirm);

        inv.setItem(15, icon(Material.RED_WOOL, "CANCEL", NamedTextColor.RED, List.of("Abort and go back.")));
        holder.clickActions.put(15, onCancel);

        player.openInventory(inv);
    }

    private void saveMobField(Player player, File file, String mobName, String key, Object value) {
        var result = persistence.updateMobProperties(file, mobName, Map.of(key, value));
        player.sendMessage(Component.text(result.message(), result.success() ? NamedTextColor.GREEN : NamedTextColor.RED));
        if (result.success()) {
            player.sendMessage(Component.text("Run /mm reload to apply YAML edits live in MythicMobs.", NamedTextColor.GRAY));
        }
        openMobEditor(player, mobName);
    }

    private void saveItemField(Player player, File file, String itemName, String key, Object value) {
        var result = persistence.updateItemProperties(file, itemName, Map.of(key, value));
        player.sendMessage(Component.text(result.message(), result.success() ? NamedTextColor.GREEN : NamedTextColor.RED));
        if (result.success()) {
            player.sendMessage(Component.text("Run /mm reload to apply YAML edits live in MythicMobs.", NamedTextColor.GRAY));
        }
        openItemEditor(player, itemName);
    }

    private void requestChatInput(Player player, String prompt, Consumer<String> callback) {
        player.closeInventory();
        pendingPrompts.put(player.getUniqueId(), new ChatPrompt(prompt, callback));
        player.sendMessage(Component.text("[MythicExpansion] " + prompt, NamedTextColor.AQUA));
    }

    private void parseDoubleAndRun(Player player, String raw, Consumer<Double> onParsed) {
        try {
            double val = Double.parseDouble(raw.trim());
            onParsed.accept(val);
        } catch (NumberFormatException ex) {
            player.sendMessage(Component.text("Invalid number: " + raw, NamedTextColor.RED));
        }
    }

    private void addBrowserFooter(
            Inventory inv, MxInventoryHolder holder, Player player,
            int page, int totalPages, Runnable prevPage, Runnable nextPage, Runnable search
    ) {
        if (page > 0) {
            inv.setItem(45, icon(Material.ARROW, "Previous Page", NamedTextColor.YELLOW, List.of()));
            holder.clickActions.put(45, prevPage);
        }
        inv.setItem(48, icon(Material.COMPASS, "Search / Filter", NamedTextColor.AQUA, List.of("Click to filter by name")));
        holder.clickActions.put(48, search);

        inv.setItem(49, icon(Material.OAK_DOOR, "Main Menu", NamedTextColor.WHITE, List.of()));
        holder.clickActions.put(49, () -> openMainMenu(player));

        if (page + 1 < totalPages) {
            inv.setItem(53, icon(Material.ARROW, "Next Page", NamedTextColor.YELLOW, List.of()));
            holder.clickActions.put(53, nextPage);
        }
    }

    private static ItemStack icon(Material material, String name, NamedTextColor color, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>(loreLines.size());
            for (String line : loreLines) {
                lore.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MxInventoryHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getInventory()) {
            return;
        }
        Runnable action = holder.clickActions.get(event.getSlot());
        if (action != null) {
            action.run();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncChat(AsyncChatEvent event) {
        ChatPrompt prompt = pendingPrompts.remove(event.getPlayer().getUniqueId());
        if (prompt == null) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancel")) {
                player.sendMessage(Component.text("Edit cancelled.", NamedTextColor.YELLOW));
                return;
            }
            prompt.onInput().accept(text);
        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        // Nothing leaked; inventory holders are GC'd with inventory
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        pendingPrompts.remove(event.getPlayer().getUniqueId());
    }
}
