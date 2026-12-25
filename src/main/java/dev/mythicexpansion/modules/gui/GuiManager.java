package dev.mythicexpansion.modules.gui;

import dev.mythicexpansion.core.config.PluginConfig;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.BukkitAdapter;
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
import java.util.function.Supplier;

/**
 * Inventory-based GUI editor for browsing and safely editing MythicMobs and MythicItems.
 * Supports search, pagination, mob/item editing (display, health, damage, armor, faction,
 * movement speed, options, test spawning, per-line lore editing/removal, per-enchantment
 * editing/removal, multi-slot attributes), confirmation prompts before destructive actions,
 * and asynchronous backed-up YAML persistence.
 */
public final class GuiManager implements Listener {

    public enum ViewType {
        MAIN_MENU,
        MOB_BROWSER,
        MOB_EDITOR,
        ITEM_BROWSER,
        ITEM_EDITOR,
        LORE_EDITOR,
        ENCHANT_EDITOR,
        ATTRIBUTE_EDITOR,
        ITEM_STATS_EDITOR,
        ITEM_COMPONENTS_EDITOR,
        SPAWNER_BROWSER,
        SPAWNER_EDITOR,
        CONFIRM
    }

    private static final class MxInventoryHolder implements InventoryHolder {
        final ViewType viewType;
        final Map<Integer, Consumer<InventoryClickEvent>> clickActions = new LinkedHashMap<>();
        Inventory inventory;

        MxInventoryHolder(ViewType viewType) {
            this.viewType = viewType;
        }

        void onClick(int slot, Runnable action) {
            clickActions.put(slot, e -> action.run());
        }

        void onClickEvent(int slot, Consumer<InventoryClickEvent> action) {
            clickActions.put(slot, action);
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private record ChatPrompt(String promptLabel, Consumer<String> onInput) {}

    private final Plugin plugin;
    private dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter = new dev.mythicexpansion.core.scheduler.SchedulerAdapter();

    public void setSchedulerAdapter(dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }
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

        inv.setItem(10, icon(Material.ZOMBIE_HEAD, "Browse MythicMobs", NamedTextColor.GREEN,
                List.of("Search, paginate, edit mob YAML, and test-spawn.", "Permission: mythicexpansion.gui.mobs.browse")));
        holder.onClick(10, () -> openMobBrowser(player, "", 0));

        inv.setItem(12, icon(Material.DIAMOND_SWORD, "Browse MythicItems", NamedTextColor.GOLD,
                List.of("Inspect & edit lore lines, enchantments, and attributes.", "Permission: mythicexpansion.gui.items.browse")));
        holder.onClick(12, () -> openItemBrowser(player, "", 0));

        inv.setItem(14, icon(Material.SPAWNER, "Browse MythicSpawners", NamedTextColor.LIGHT_PURPLE,
                List.of("Search, inspect, teleport, and edit spawner settings.", "Permission: mythicexpansion.gui.spawners.browse")));
        holder.onClick(14, () -> openSpawnerBrowser(player, "", 0));

        inv.setItem(16, icon(Material.BOOK, "Safe YAML Guarantee", NamedTextColor.YELLOW,
                List.of("Async writes with automatic backups before every save.", "Unknown YAML fields are preserved.", "Unsupported properties are clearly marked.")));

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
                    "Left-click: Edit properties",
                    "Right-click: Spawn test mob here"
            )));
            holder.onClickEvent(i, click -> {
                if (click.getClick().isRightClick()) {
                    spawnMobAtPlayer(player, mob);
                } else {
                    openMobEditor(player, mob.getInternalName());
                }
            });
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
        String faction = yaml.getString(prefix + "Faction", "(none)");
        double moveSpeed = yaml.getDouble(prefix + "Options.MovementSpeed", 0.3);
        boolean alwaysShowName = yaml.getBoolean(prefix + "Options.AlwaysShowName", false);
        boolean preventOtherDrops = yaml.getBoolean(prefix + "Options.PreventOtherDrops", false);

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.MOB_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 45, Component.text("Edit Mob: " + mob.getInternalName(), NamedTextColor.GREEN));
        holder.inventory = inv;

        inv.setItem(10, icon(Material.NAME_TAG, "Display Name", NamedTextColor.YELLOW, List.of("Current: " + display, "Click to edit")));
        holder.onClick(10, () -> requestChatInput(player, "Enter new Display name (or 'cancel'):",
                val -> saveMobField(player, file, mob.getInternalName(), "Display", val)));

        inv.setItem(11, icon(Material.ZOMBIE_SPAWN_EGG, "Entity Type", NamedTextColor.GOLD, List.of("Current: " + type, "Click to edit (e.g. ZOMBIE, SKELETON)")));
        holder.onClick(11, () -> requestChatInput(player, "Enter valid Bukkit EntityType (or 'cancel'):",
                val -> saveMobField(player, file, mob.getInternalName(), "Type", val.toUpperCase(Locale.ROOT))));

        inv.setItem(12, icon(Material.RED_DYE, "Health", NamedTextColor.RED, List.of("Current: " + health, "Click to edit (must be > 0)")));
        holder.onClick(12, () -> requestChatInput(player, "Enter new Health number (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Health", d))));

        inv.setItem(13, icon(Material.IRON_SWORD, "Damage", NamedTextColor.RED, List.of("Current: " + damage, "Click to edit (must be >= 0)")));
        holder.onClick(13, () -> requestChatInput(player, "Enter new Damage number (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Damage", d))));

        inv.setItem(14, icon(Material.IRON_CHESTPLATE, "Armor", NamedTextColor.AQUA, List.of("Current: " + armor, "Click to edit (must be >= 0)")));
        holder.onClick(14, () -> requestChatInput(player, "Enter new Armor number (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Armor", d))));

        inv.setItem(15, icon(Material.WHITE_BANNER, "Faction", NamedTextColor.LIGHT_PURPLE, List.of("Current: " + faction, "Click to edit (or 'clear')")));
        holder.onClick(15, () -> requestChatInput(player, "Enter Faction name (or 'clear' / 'cancel'):",
                val -> saveMobField(player, file, mob.getInternalName(), "Faction", val.equalsIgnoreCase("clear") ? null : val)));

        inv.setItem(16, icon(Material.FEATHER, "Movement Speed", NamedTextColor.AQUA, List.of("Current: " + moveSpeed, "Click to edit (0 < speed <= 5.0)")));
        holder.onClick(16, () -> requestChatInput(player, "Enter MovementSpeed (e.g. 0.35):",
                val -> parseDoubleAndRun(player, val, d -> saveMobField(player, file, mob.getInternalName(), "Options.MovementSpeed", d))));

        inv.setItem(20, icon(alwaysShowName ? Material.LIME_DYE : Material.GRAY_DYE, "Always Show Name", NamedTextColor.YELLOW,
                List.of("Current: " + alwaysShowName, "Click to toggle")));
        holder.onClick(20, () -> saveMobField(player, file, mob.getInternalName(), "Options.AlwaysShowName", !alwaysShowName));

        inv.setItem(21, icon(preventOtherDrops ? Material.LIME_DYE : Material.GRAY_DYE, "Prevent Other Drops", NamedTextColor.YELLOW,
                List.of("Current: " + preventOtherDrops, "Click to toggle")));
        holder.onClick(21, () -> saveMobField(player, file, mob.getInternalName(), "Options.PreventOtherDrops", !preventOtherDrops));

        inv.setItem(23, icon(Material.EGG, "Test Spawn Mob", NamedTextColor.GREEN,
                List.of("Spawns " + mob.getInternalName() + " at your location.")));
        holder.onClick(23, () -> spawnMobAtPlayer(player, mob));

        inv.setItem(25, icon(Material.BARRIER, "Unsupported Properties (Preserved)", NamedTextColor.GRAY,
                List.of("Complex sections (Skills, AIGoalSelectors, BossBar, Drops)", "are NOT editable here and are preserved untouched.")));

        inv.setItem(40, icon(Material.ARROW, "Back to Mob Browser", NamedTextColor.WHITE, List.of()));
        holder.onClick(40, () -> openMobBrowser(player, "", 0));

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
            holder.onClick(i, () -> openItemEditor(player, item.getInternalName()));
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

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ITEM_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 36, Component.text("Edit Item: " + item.getInternalName(), NamedTextColor.GOLD));
        holder.inventory = inv;

        inv.setItem(10, icon(Material.NAME_TAG, "Display Name", NamedTextColor.YELLOW, List.of("Current: " + display, "Click to edit")));
        holder.onClick(10, () -> requestChatInput(player, "Enter new Item Display name (or 'cancel'):",
                val -> saveItemField(player, file, item.getInternalName(), "Display", val)));

        inv.setItem(11, icon(Material.ANVIL, "Material Id", NamedTextColor.AQUA, List.of("Current: " + matId, "Click to edit (e.g. DIAMOND_SWORD)")));
        holder.onClick(11, () -> requestChatInput(player, "Enter valid Bukkit Material name (or 'cancel'):",
                val -> saveItemField(player, file, item.getInternalName(), "Id", val.toUpperCase(Locale.ROOT))));

        inv.setItem(12, icon(Material.WRITABLE_BOOK, "Lore Editor (" + lore.size() + " lines)", NamedTextColor.GREEN,
                List.of("Add, edit, or delete individual lore lines.")));
        holder.onClick(12, () -> openLoreEditor(player, file, item.getInternalName()));

        inv.setItem(13, icon(Material.ENCHANTED_BOOK, "Enchantment Editor (" + enchants.size() + ")", NamedTextColor.LIGHT_PURPLE,
                List.of("Add, update level, or remove individual enchantments.")));
        holder.onClick(13, () -> openEnchantEditor(player, file, item.getInternalName()));

        inv.setItem(14, icon(Material.DIAMOND_SWORD, "Attributes Editor", NamedTextColor.RED,
                List.of("Edit MainHand, OffHand, and Armor slot attributes.")));
        holder.onClick(14, () -> openAttributeEditor(player, file, item.getInternalName()));

        inv.setItem(15, icon(Material.EXPERIENCE_BOTTLE, "Stats Editor", NamedTextColor.GOLD,
                List.of("Edit custom MythicExpansion.Stats values.")));
        holder.onClick(15, () -> openItemStatsEditor(player, file, item.getInternalName()));

        inv.setItem(16, icon(Material.NETHER_STAR, "Item Components (MC 26.x)", NamedTextColor.AQUA,
                List.of("Edit 16 MC 26.x item components & overrides.")));
        holder.onClick(16, () -> openItemComponentsEditor(player, file, item.getInternalName()));

        inv.setItem(22, icon(Material.BARRIER, "Unsupported Properties (Preserved)", NamedTextColor.GRAY,
                List.of("Custom NBT, Skills, and unknown keys are preserved untouched.")));

        inv.setItem(31, icon(Material.ARROW, "Back to Item Browser", NamedTextColor.WHITE, List.of()));
        holder.onClick(31, () -> openItemBrowser(player, "", 0));

        player.openInventory(inv);
    }

    public void openLoreEditor(Player player, File file, String itemName) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        List<String> lore = new ArrayList<>(yaml.getStringList(itemName + ".Lore"));

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.LORE_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Lore: " + itemName, NamedTextColor.GREEN));
        holder.inventory = inv;

        for (int i = 0; i < Math.min(45, lore.size()); i++) {
            final int lineIdx = i;
            String line = lore.get(i);
            inv.setItem(i, icon(Material.PAPER, "Line #" + (i + 1), NamedTextColor.YELLOW, List.of(
                    line,
                    "Left-click: Edit this line",
                    "Right-click: Remove this line (Confirm)"
            )));
            holder.onClickEvent(i, click -> {
                if (click.getClick().isRightClick()) {
                    openConfirm(player, "Remove lore line #" + (lineIdx + 1) + "?",
                            () -> runAsyncSave(player, () -> persistence.removeLoreLine(file, itemName, lineIdx),
                                    () -> openLoreEditor(player, file, itemName)),
                            () -> openLoreEditor(player, file, itemName));
                } else {
                    requestChatInput(player, "Enter new text for Lore line #" + (lineIdx + 1) + " (or 'cancel'):",
                            val -> runAsyncSave(player, () -> persistence.updateLoreLine(file, itemName, lineIdx, val),
                                    () -> openLoreEditor(player, file, itemName)));
                }
            });
        }

        inv.setItem(47, icon(Material.EMERALD, "Add Lore Line", NamedTextColor.GREEN, List.of("Append a new line to Lore.")));
        holder.onClick(47, () -> requestChatInput(player, "Enter new Lore line to append (or 'cancel'):", val -> {
            List<String> next = new ArrayList<>(lore);
            next.add(val);
            runAsyncSave(player, () -> persistence.updateItemProperties(file, itemName, Map.of("Lore", next)),
                    () -> openLoreEditor(player, file, itemName));
        }));

        inv.setItem(49, icon(Material.ARROW, "Back to Item Editor", NamedTextColor.WHITE, List.of()));
        holder.onClick(49, () -> openItemEditor(player, itemName));

        inv.setItem(51, icon(Material.TNT, "Clear All Lore (Confirm)", NamedTextColor.RED, List.of("Destructive — requires confirmation.")));
        holder.onClick(51, () -> openConfirm(player, "Clear all lore on " + itemName + "?",
                () -> runAsyncSave(player, () -> persistence.updateItemProperties(file, itemName, Map.of("Lore", List.of())),
                        () -> openLoreEditor(player, file, itemName)),
                () -> openLoreEditor(player, file, itemName)));

        player.openInventory(inv);
    }

    public void openEnchantEditor(Player player, File file, String itemName) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        List<String> enchants = new ArrayList<>(yaml.getStringList(itemName + ".Enchantments"));

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ENCHANT_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Enchants: " + itemName, NamedTextColor.LIGHT_PURPLE));
        holder.inventory = inv;

        for (int i = 0; i < Math.min(45, enchants.size()); i++) {
            String spec = enchants.get(i);
            String enchantKey = spec.contains(":") ? spec.substring(0, spec.indexOf(':')).trim() : spec.trim();
            inv.setItem(i, icon(Material.ENCHANTED_BOOK, spec, NamedTextColor.LIGHT_PURPLE, List.of(
                    "Left-click: Change level",
                    "Right-click: Remove enchantment (Confirm)"
            )));
            holder.onClickEvent(i, click -> {
                if (click.getClick().isRightClick()) {
                    openConfirm(player, "Remove enchantment " + enchantKey + "?",
                            () -> runAsyncSave(player, () -> persistence.removeEnchantment(file, itemName, enchantKey),
                                    () -> openEnchantEditor(player, file, itemName)),
                            () -> openEnchantEditor(player, file, itemName));
                } else {
                    requestChatInput(player, "Enter new level for " + enchantKey + " (e.g. 5):",
                            val -> runAsyncSave(player, () -> persistence.upsertEnchantment(file, itemName, enchantKey + ":" + val.trim()),
                                    () -> openEnchantEditor(player, file, itemName)));
                }
            });
        }

        inv.setItem(47, icon(Material.EMERALD, "Add / Update Enchantment", NamedTextColor.GREEN, List.of("Format: NAME:LEVEL (e.g. SHARPNESS:5)")));
        holder.onClick(47, () -> requestChatInput(player, "Enter Enchantment as NAME:LEVEL (e.g. SHARPNESS:5):",
                val -> runAsyncSave(player, () -> persistence.upsertEnchantment(file, itemName, val),
                        () -> openEnchantEditor(player, file, itemName))));

        inv.setItem(49, icon(Material.ARROW, "Back to Item Editor", NamedTextColor.WHITE, List.of()));
        holder.onClick(49, () -> openItemEditor(player, itemName));

        inv.setItem(51, icon(Material.BARRIER, "Clear All Enchantments (Confirm)", NamedTextColor.RED, List.of("Destructive — requires confirmation.")));
        holder.onClick(51, () -> openConfirm(player, "Clear all enchantments on " + itemName + "?",
                () -> runAsyncSave(player, () -> persistence.updateItemProperties(file, itemName, Map.of("Enchantments", List.of())),
                        () -> openEnchantEditor(player, file, itemName)),
                () -> openEnchantEditor(player, file, itemName)));

        player.openInventory(inv);
    }

    public void openAttributeEditor(Player player, File file, String itemName) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String prefix = itemName + ".";

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ATTRIBUTE_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 36, Component.text("Attributes: " + itemName, NamedTextColor.RED));
        holder.inventory = inv;

        record AttrSlot(int slot, Material mat, String label, String yamlKey) {}
        List<AttrSlot> slots = List.of(
                new AttrSlot(10, Material.DIAMOND_SWORD, "MainHand Damage", "Attributes.MainHand.Damage"),
                new AttrSlot(11, Material.GOLDEN_SWORD, "MainHand AttackSpeed", "Attributes.MainHand.AttackSpeed"),
                new AttrSlot(12, Material.SHIELD, "OffHand Armor", "Attributes.OffHand.Armor"),
                new AttrSlot(13, Material.DIAMOND_CHESTPLATE, "Chest Armor", "Attributes.Chest.Armor"),
                new AttrSlot(14, Material.GOLDEN_APPLE, "Head Health", "Attributes.Head.Health"),
                new AttrSlot(15, Material.DIAMOND_BOOTS, "Feet MovementSpeed", "Attributes.Feet.MovementSpeed")
        );

        for (AttrSlot a : slots) {
            double cur = yaml.getDouble(prefix + a.yamlKey(), 0.0);
            inv.setItem(a.slot(), icon(a.mat(), a.label(), NamedTextColor.GOLD, List.of("Current: " + cur, "Click to edit")));
            holder.onClick(a.slot(), () -> requestChatInput(player, "Enter value for " + a.label() + " (or 'cancel'):",
                    val -> parseDoubleAndRun(player, val, d -> runAsyncSave(
                            player,
                            () -> persistence.updateItemProperties(file, itemName, Map.of(a.yamlKey(), d)),
                            () -> openAttributeEditor(player, file, itemName)
                    ))));
        }

        inv.setItem(31, icon(Material.ARROW, "Back to Item Editor", NamedTextColor.WHITE, List.of()));
        holder.onClick(31, () -> openItemEditor(player, itemName));

        player.openInventory(inv);
    }

    public SafeYamlPersistence getPersistence() {
        return persistence;
    }

    public void openItemStatsEditor(Player player, File file, String itemName) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String statsPrefix = itemName + ".MythicExpansion.Stats.";

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ITEM_STATS_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 36, Component.text("Stats: " + itemName, NamedTextColor.GOLD));
        holder.inventory = inv;

        List<String> presetKeys = List.of(
                "CRITICAL_STRIKE_CHANCE",
                "CRITICAL_STRIKE_POWER",
                "SPELL_POWER",
                "ATTACK_DAMAGE",
                "MAX_HEALTH",
                "ARMOR",
                "MOVEMENT_SPEED"
        );
        int slot = 10;
        for (String key : presetKeys) {
            String cur = String.valueOf(yaml.get(statsPrefix + key, "0"));
            inv.setItem(slot, icon(Material.EXPERIENCE_BOTTLE, key, NamedTextColor.YELLOW,
                    List.of("Current: " + cur, "Click to set value or math expression")));
            final String statKey = key;
            holder.onClick(slot, () -> requestChatInput(player, "Enter value for stat " + statKey + " (or 'cancel'):",
                    val -> runAsyncSave(
                            player,
                            () -> persistence.updateItemProperties(file, itemName, Map.of("MythicExpansion.Stats." + statKey, val)),
                            () -> openItemStatsEditor(player, file, itemName)
                    )));
            slot++;
        }

        inv.setItem(22, icon(Material.ANVIL, "Add Custom Stat Key", NamedTextColor.GREEN,
                List.of("Format: KEY=VALUE (e.g. MANA=50)")));
        holder.onClick(22, () -> requestChatInput(player, "Enter KEY=VALUE for custom stat (or 'cancel'):", val -> {
            int eq = val.indexOf('=');
            if (eq <= 0 || eq >= val.length() - 1) {
                player.sendMessage(Component.text("Invalid format. Use KEY=VALUE.", NamedTextColor.RED));
                return;
            }
            String k = val.substring(0, eq).trim().toUpperCase(Locale.ROOT);
            String v = val.substring(eq + 1).trim();
            runAsyncSave(
                    player,
                    () -> persistence.updateItemProperties(file, itemName, Map.of("MythicExpansion.Stats." + k, v)),
                    () -> openItemStatsEditor(player, file, itemName)
            );
        }));

        inv.setItem(31, icon(Material.ARROW, "Back to Item Editor", NamedTextColor.WHITE, List.of()));
        holder.onClick(31, () -> openItemEditor(player, itemName));

        player.openInventory(inv);
    }

    public void openItemComponentsEditor(Player player, File file, String itemName) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String compPrefix = itemName + ".MythicExpansion.Components.";

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.ITEM_COMPONENTS_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Components (MC 26.x): " + itemName, NamedTextColor.AQUA));
        holder.inventory = inv;

        record CompSlot(int slot, Material mat, String key, boolean isBoolean, String defaultVal) {}
        List<CompSlot> comps = List.of(
                new CompSlot(10, Material.PAINTING, "CustomModelData", false, "0"),
                new CompSlot(11, Material.ANVIL, "MaxDamage", false, "0"),
                new CompSlot(12, Material.BEDROCK, "Unbreakable", true, "false"),
                new CompSlot(13, Material.ENCHANTED_BOOK, "EnchantmentGlintOverride", true, "false"),
                new CompSlot(14, Material.GOLDEN_APPLE, "Consumable", true, "false"),
                new CompSlot(15, Material.TRIDENT, "AttackRange", false, "3.0"),
                new CompSlot(16, Material.NOTE_BLOCK, "BreakSound", false, ""),
                new CompSlot(19, Material.SHIELD, "BlocksAttacks", true, "false"),
                new CompSlot(20, Material.TOTEM_OF_UNDYING, "DeathProtection", true, "false"),
                new CompSlot(21, Material.DIAMOND_CHESTPLATE, "Equippable", false, ""),
                new CompSlot(22, Material.DIAMOND_PICKAXE, "Tool", false, ""),
                new CompSlot(23, Material.DIAMOND_SWORD, "Weapon", false, ""),
                new CompSlot(24, Material.GLASS_PANE, "HideTooltip", true, "false"),
                new CompSlot(25, Material.AMETHYST_SHARD, "Rarity", false, "COMMON"),
                new CompSlot(28, Material.CHEST, "MaxStackSize", false, "64"),
                new CompSlot(29, Material.MAGMA_CREAM, "FireResistant", true, "false")
        );

        for (CompSlot c : comps) {
            String cur = String.valueOf(yaml.get(compPrefix + c.key(), c.defaultVal()));
            List<String> lore = c.isBoolean()
                    ? List.of("Current: " + cur, "Click to toggle true/false")
                    : List.of("Current: " + cur, "Click to edit (value or math expr)");
            inv.setItem(c.slot(), icon(c.mat(), c.key(), NamedTextColor.AQUA, lore));
            if (c.isBoolean()) {
                boolean currentBool = yaml.getBoolean(compPrefix + c.key(), Boolean.parseBoolean(c.defaultVal()));
                holder.onClick(c.slot(), () -> runAsyncSave(
                        player,
                        () -> persistence.updateItemProperties(file, itemName, Map.of("MythicExpansion.Components." + c.key(), !currentBool)),
                        () -> openItemComponentsEditor(player, file, itemName)
                ));
            } else {
                holder.onClick(c.slot(), () -> requestChatInput(player, "Enter value for component " + c.key() + " (or 'cancel'):",
                        val -> runAsyncSave(
                                player,
                                () -> persistence.updateItemProperties(file, itemName, Map.of("MythicExpansion.Components." + c.key(), val)),
                                () -> openItemComponentsEditor(player, file, itemName)
                        )));
            }
        }

        inv.setItem(49, icon(Material.ARROW, "Back to Item Editor", NamedTextColor.WHITE, List.of()));
        holder.onClick(49, () -> openItemEditor(player, itemName));

        player.openInventory(inv);
    }

    public void openSpawnerBrowser(Player player, String query, int page) {
        if (!player.hasPermission("mythicexpansion.gui.spawners.browse")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.spawners.browse", NamedTextColor.RED));
            return;
        }
        String normQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<io.lumine.mythic.core.spawning.spawners.MythicSpawner> spawners = MythicBukkit.inst().getSpawnerManager().getSpawners().stream()
                .filter(s -> normQuery.isEmpty()
                        || s.getName().toLowerCase(Locale.ROOT).contains(normQuery)
                        || (s.getTypeName() != null && s.getTypeName().toLowerCase(Locale.ROOT).contains(normQuery))
                        || (s.getGroup() != null && s.getGroup().toLowerCase(Locale.ROOT).contains(normQuery)))
                .sorted(Comparator.comparing(io.lumine.mythic.core.spawning.spawners.MythicSpawner::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int perPage = Math.min(45, Math.max(9, config.getGuiItemsPerPage()));
        int totalPages = Math.max(1, (int) Math.ceil(spawners.size() / (double) perPage));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.SPAWNER_BROWSER);
        String title = "Spawners (" + (clampedPage + 1) + "/" + totalPages + ")" + (normQuery.isEmpty() ? "" : " [" + normQuery + "]");
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text(title, NamedTextColor.LIGHT_PURPLE));
        holder.inventory = inv;

        int start = clampedPage * perPage;
        for (int i = 0; i < perPage && (start + i) < spawners.size(); i++) {
            var spawner = spawners.get(start + i);
            inv.setItem(i, icon(Material.SPAWNER, spawner.getName(), NamedTextColor.LIGHT_PURPLE, List.of(
                    "Mob: " + spawner.getTypeName() + " (Active: " + spawner.getNumberOfMobs() + ")",
                    "World: " + spawner.getWorldName() + " (" + spawner.getBlockX() + ", " + spawner.getBlockY() + ", " + spawner.getBlockZ() + ")",
                    "Group: " + (spawner.getGroup() != null ? spawner.getGroup() : "(none)"),
                    "Left-click: Edit spawner",
                    "Right-click: Teleport to spawner"
            )));
            holder.onClickEvent(i, click -> {
                if (click.getClick().isRightClick()) {
                    if (spawner.getLocation() != null) {
                        player.teleport(BukkitAdapter.adapt(spawner.getLocation()));
                        player.sendMessage(Component.text("Teleported to spawner '" + spawner.getName() + "'.", NamedTextColor.GREEN));
                    }
                } else {
                    openSpawnerEditor(player, spawner.getName());
                }
            });
        }

        addBrowserFooter(inv, holder, player, clampedPage, totalPages,
                () -> openSpawnerBrowser(player, normQuery, clampedPage - 1),
                () -> openSpawnerBrowser(player, normQuery, clampedPage + 1),
                () -> requestChatInput(player, "Enter spawner search filter (name/mob/group, or 'clear' / 'cancel'):",
                        input -> openSpawnerBrowser(player, input.equalsIgnoreCase("clear") ? "" : input, 0))
        );
        player.openInventory(inv);
    }

    public void openSpawnerEditor(Player player, String spawnerName) {
        if (!player.hasPermission("mythicexpansion.gui.spawners.edit")) {
            player.sendMessage(Component.text("You lack permission: mythicexpansion.gui.spawners.edit", NamedTextColor.RED));
            return;
        }
        var spawner = MythicBukkit.inst().getSpawnerManager().getSpawnerByName(spawnerName);
        if (spawner == null) {
            player.sendMessage(Component.text("MythicSpawner not found: " + spawnerName, NamedTextColor.RED));
            return;
        }

        MxInventoryHolder holder = new MxInventoryHolder(ViewType.SPAWNER_EDITOR);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Edit Spawner: " + spawner.getName(), NamedTextColor.LIGHT_PURPLE));
        holder.inventory = inv;

        inv.setItem(10, icon(Material.ZOMBIE_HEAD, "Mob Type", NamedTextColor.GREEN,
                List.of("Current: " + spawner.getTypeName(), "Click to change MythicMob type")));
        holder.onClick(10, () -> requestChatInput(player, "Enter MythicMob type name (or 'cancel'):",
                val -> applySpawnerEdit(player, spawner, "MobType", val, () -> spawner.setType(val.trim()))));

        inv.setItem(11, icon(Material.EXPERIENCE_BOTTLE, "Mob Level", NamedTextColor.AQUA,
                List.of("Current: " + spawner.getMobLevel(), "Click to set integer level (>= 1)")));
        holder.onClick(11, () -> requestChatInput(player, "Enter MobLevel integer (or 'cancel'):",
                val -> parseIntAndRun(player, val, lvl -> applySpawnerEdit(
                        player, spawner, "MobLevel", lvl,
                        () -> spawner.setMobLevel(io.lumine.mythic.api.skills.placeholders.PlaceholderInt.of(String.valueOf(lvl)))
                ))));

        inv.setItem(12, icon(Material.WHITE_BANNER, "Group", NamedTextColor.LIGHT_PURPLE,
                List.of("Current: " + (spawner.getGroup() != null ? spawner.getGroup() : "(none)"), "Click to edit (or 'clear')")));
        holder.onClick(12, () -> requestChatInput(player, "Enter Group name (or 'clear' / 'cancel'):",
                val -> {
                    String next = val.equalsIgnoreCase("clear") ? null : val.trim();
                    applySpawnerEdit(player, spawner, "Group", next, () -> spawner.setGroup(next));
                }));

        inv.setItem(13, icon(Material.CLOCK, "Cooldown (seconds)", NamedTextColor.YELLOW,
                List.of("Current: " + spawner.getCooldownSeconds() + "s", "Click to edit (>= 0)")));
        holder.onClick(13, () -> requestChatInput(player, "Enter Cooldown in seconds (or 'cancel'):",
                val -> parseIntAndRun(player, val, sec -> applySpawnerEdit(
                        player, spawner, "Cooldown", sec, () -> spawner.setCooldownSeconds(sec)
                ))));

        inv.setItem(14, icon(Material.BLAZE_POWDER, "Warmup (seconds)", NamedTextColor.GOLD,
                List.of("Current: " + spawner.getWarmupSeconds() + "s", "Click to edit (>= 0)")));
        holder.onClick(14, () -> requestChatInput(player, "Enter Warmup in seconds (or 'cancel'):",
                val -> parseIntAndRun(player, val, sec -> applySpawnerEdit(
                        player, spawner, "Warmup", sec, () -> spawner.setWarmupSeconds(sec)
                ))));

        inv.setItem(15, icon(Material.RABBIT_FOOT, "Spawn Chance (0..1)", NamedTextColor.GREEN,
                List.of("Current: " + spawner.getChance(), "Click to edit (0.0 to 1.0)")));
        holder.onClick(15, () -> requestChatInput(player, "Enter Spawn Chance between 0.0 and 1.0 (or 'cancel'):",
                val -> parseDoubleAndRun(player, val, ch -> applySpawnerEdit(
                        player, spawner, "Chance", ch, () -> spawner.setChance(ch)
                ))));

        inv.setItem(16, icon(Material.SPAWNER, "Max Mobs / Per Spawn", NamedTextColor.AQUA,
                List.of("MaxMobs: " + spawner.getMaxMobs(), "MobsPerSpawn: " + spawner.getMobsPerSpawn(),
                        "Left-click: Edit MaxMobs", "Right-click: Edit MobsPerSpawn")));
        holder.onClickEvent(16, click -> {
            if (click.getClick().isRightClick()) {
                requestChatInput(player, "Enter MobsPerSpawn integer (1..100):",
                        val -> parseIntAndRun(player, val, mps -> applySpawnerEdit(
                                player, spawner, "MobsPerSpawn", mps, () -> spawner.setMobsPerSpawn(mps)
                        )));
            } else {
                requestChatInput(player, "Enter MaxMobs integer (1..1000):",
                        val -> parseIntAndRun(player, val, max -> applySpawnerEdit(
                                player, spawner, "MaxMobs", max,
                                () -> spawner.setMaxMobs(io.lumine.mythic.api.skills.placeholders.PlaceholderInt.of(String.valueOf(max)))
                        )));
            }
        });

        inv.setItem(19, icon(Material.COMPASS, "Spawn Radius", NamedTextColor.YELLOW,
                List.of("Current: " + spawner.getSpawnRadius(), "Click to edit (0..256)")));
        holder.onClick(19, () -> requestChatInput(player, "Enter SpawnRadius (0..256):",
                val -> parseDoubleAndRun(player, val, r -> applySpawnerEdit(
                        player, spawner, "SpawnRadius", r, () -> spawner.setSpawnRadius(r)
                ))));

        inv.setItem(20, icon(Material.SPYGLASS, "Activation Range", NamedTextColor.YELLOW,
                List.of("Current: " + spawner.getActivationRange(), "Click to edit (0..512)")));
        holder.onClick(20, () -> requestChatInput(player, "Enter ActivationRange (0..512):",
                val -> parseDoubleAndRun(player, val, r -> applySpawnerEdit(
                        player, spawner, "ActivationRange", r, () -> spawner.setActivationRange(r)
                ))));

        inv.setItem(21, icon(Material.LEAD, "Leash Range", NamedTextColor.YELLOW,
                List.of("Current: " + spawner.getLeashRange(), "Click to edit (-1 to disable, or 0..512)")));
        holder.onClick(21, () -> requestChatInput(player, "Enter LeashRange (-1..512):",
                val -> parseDoubleAndRun(player, val, r -> applySpawnerEdit(
                        player, spawner, "LeashRange", r, () -> spawner.setLeashRange(r)
                ))));

        inv.setItem(22, icon(spawner.getUseTimer() ? Material.LIME_DYE : Material.GRAY_DYE, "Use Timer", NamedTextColor.GREEN,
                List.of("Current: " + spawner.getUseTimer(), "Click to toggle")));
        holder.onClick(22, () -> {
            boolean next = !spawner.getUseTimer();
            applySpawnerEdit(player, spawner, "UseTimer", next, () -> spawner.setUseTimer(next));
        });

        inv.setItem(23, icon(spawner.isCheckForPlayers() ? Material.LIME_DYE : Material.GRAY_DYE, "Check For Players", NamedTextColor.GREEN,
                List.of("Current: " + spawner.isCheckForPlayers(), "Click to toggle")));
        holder.onClick(23, () -> {
            boolean next = !spawner.isCheckForPlayers();
            applySpawnerEdit(player, spawner, "CheckForPlayers", next, () -> spawner.setCheckForPlayers(next));
        });

        inv.setItem(24, icon(spawner.isBreakable() ? Material.LIME_DYE : Material.GRAY_DYE, "Breakable", NamedTextColor.GOLD,
                List.of("Current: " + spawner.isBreakable(), "Click to toggle")));
        holder.onClick(24, () -> {
            boolean next = !spawner.isBreakable();
            applySpawnerEdit(player, spawner, "Breakable", next, () -> spawner.setBreakable(next));
        });

        inv.setItem(25, icon(spawner.isHealOnLeash() ? Material.LIME_DYE : Material.GRAY_DYE, "Heal On Leash", NamedTextColor.GOLD,
                List.of("Current: " + spawner.isHealOnLeash(), "Click to toggle")));
        holder.onClick(25, () -> {
            boolean next = !spawner.isHealOnLeash();
            applySpawnerEdit(player, spawner, "HealOnLeash", next, () -> spawner.setHealOnLeash(next));
        });

        inv.setItem(28, icon(spawner.isRandomRotation() ? Material.LIME_DYE : Material.GRAY_DYE, "Random Rotation", NamedTextColor.AQUA,
                List.of("Current: " + spawner.isRandomRotation(), "Click to toggle")));
        holder.onClick(28, () -> {
            boolean next = !spawner.isRandomRotation();
            applySpawnerEdit(player, spawner, "RandomRotation", next, () -> spawner.setRandomRotation(next));
        });

        inv.setItem(29, icon(spawner.isUseWorldScaling() ? Material.LIME_DYE : Material.GRAY_DYE, "Use World Scaling", NamedTextColor.AQUA,
                List.of("Current: " + spawner.isUseWorldScaling(), "Click to toggle")));
        holder.onClick(29, () -> {
            boolean next = !spawner.isUseWorldScaling();
            applySpawnerEdit(player, spawner, "UseWorldScaling", next, () -> spawner.setUseWorldScaling(next));
        });

        inv.setItem(31, icon(Material.ENDER_PEARL, "Move Spawner Here (Confirm)", NamedTextColor.LIGHT_PURPLE,
                List.of("Current: " + spawner.getWorldName() + " (" + spawner.getBlockX() + "," + spawner.getBlockY() + "," + spawner.getBlockZ() + ")",
                        "Relocates spawner to your current coordinates.")));
        holder.onClick(31, () -> openConfirm(player, "Move spawner '" + spawner.getName() + "' to your location?",
                () -> {
                    MythicBukkit.inst().getSpawnerManager().moveSpawner(spawner, BukkitAdapter.adapt(player.getLocation()));
                    spawner.save();
                    player.sendMessage(Component.text("Moved spawner '" + spawner.getName() + "' to your location.", NamedTextColor.GREEN));
                    openSpawnerEditor(player, spawner.getName());
                },
                () -> openSpawnerEditor(player, spawner.getName())));

        inv.setItem(33, icon(Material.EMERALD, "Activate / Reset Timers", NamedTextColor.GREEN,
                List.of("Left-click: Activate spawner now", "Right-click: Reset cooldown/warmup timers")));
        holder.onClickEvent(33, click -> {
            if (click.getClick().isRightClick()) {
                spawner.resetTimers();
                player.sendMessage(Component.text("Reset timers on spawner '" + spawner.getName() + "'.", NamedTextColor.GREEN));
            } else {
                spawner.ActivateSpawner();
                player.sendMessage(Component.text("Activated spawner '" + spawner.getName() + "'.", NamedTextColor.GREEN));
            }
            openSpawnerEditor(player, spawner.getName());
        });

        inv.setItem(49, icon(Material.ARROW, "Back to Spawner Browser", NamedTextColor.WHITE, List.of()));
        holder.onClick(49, () -> openSpawnerBrowser(player, "", 0));

        player.openInventory(inv);
    }

    private void applySpawnerEdit(
            Player player,
            io.lumine.mythic.core.spawning.spawners.MythicSpawner spawner,
            String fieldName,
            Object value,
            Runnable mutator
    ) {
        String validationErr = SpawnerValidator.validateField(fieldName, value);
        if (validationErr != null) {
            player.sendMessage(Component.text("Validation failed: " + validationErr, NamedTextColor.RED));
            openSpawnerEditor(player, spawner.getName());
            return;
        }
        mutator.run();
        spawner.save();
        player.sendMessage(Component.text("Updated spawner '" + spawner.getName() + "' field " + fieldName + " = " + value, NamedTextColor.GREEN));
        openSpawnerEditor(player, spawner.getName());
    }

    private void parseIntAndRun(Player player, String raw, Consumer<Integer> onParsed) {
        try {
            int val = Integer.parseInt(raw.trim());
            onParsed.accept(val);
        } catch (NumberFormatException ex) {
            player.sendMessage(Component.text("Invalid integer: " + raw, NamedTextColor.RED));
        }
    }

    public void openConfirm(Player player, String title, Runnable onConfirm, Runnable onCancel) {
        MxInventoryHolder holder = new MxInventoryHolder(ViewType.CONFIRM);
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("Confirm Action", NamedTextColor.RED));
        holder.inventory = inv;

        inv.setItem(11, icon(Material.LIME_WOOL, "CONFIRM", NamedTextColor.GREEN, List.of(title, "A YAML backup will be created first.")));
        holder.onClick(11, onConfirm);

        inv.setItem(15, icon(Material.RED_WOOL, "CANCEL", NamedTextColor.RED, List.of("Abort and go back.")));
        holder.onClick(15, onCancel);

        player.openInventory(inv);
    }

    private void spawnMobAtPlayer(Player player, MythicMob mob) {
        try {
            mob.spawn(BukkitAdapter.adapt(player.getLocation()), 1.0);
            player.sendMessage(Component.text("Spawned MythicMob '" + mob.getInternalName() + "' at your location.", NamedTextColor.GREEN));
        } catch (Throwable ex) {
            player.sendMessage(Component.text("Failed to spawn '" + mob.getInternalName() + "': " + ex.getMessage(), NamedTextColor.RED));
        }
    }

    private void saveMobField(Player player, File file, String mobName, String key, Object value) {
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(key, value);
        runAsyncSave(player, () -> persistence.updateMobProperties(file, mobName, updates), () -> openMobEditor(player, mobName));
    }

    private void saveItemField(Player player, File file, String itemName, String key, Object value) {
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(key, value);
        runAsyncSave(player, () -> persistence.updateItemProperties(file, itemName, updates), () -> openItemEditor(player, itemName));
    }

    /**
     * Executes YAML backup and atomic write off the main server thread, then notifies and refreshes GUI on main thread.
     */
    private void runAsyncSave(Player player, Supplier<SafeYamlPersistence.SaveResult> saveTask, Runnable reopenGui) {
        schedulerAdapter.runAsync(plugin, () -> {
            SafeYamlPersistence.SaveResult result = saveTask.get();
            schedulerAdapter.runAtEntity(plugin, player, () -> {
                if (!player.isOnline()) return;
                player.sendMessage(Component.text(result.message(), result.success() ? NamedTextColor.GREEN : NamedTextColor.RED));
                if (result.success()) {
                    player.sendMessage(Component.text("Run /mm reload to apply YAML edits live in MythicMobs.", NamedTextColor.GRAY));
                }
                if (reopenGui != null) {
                    reopenGui.run();
                }
            });
        });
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
            holder.onClick(45, prevPage);
        }
        inv.setItem(48, icon(Material.COMPASS, "Search / Filter", NamedTextColor.AQUA, List.of("Click to filter by name")));
        holder.onClick(48, search);

        inv.setItem(49, icon(Material.OAK_DOOR, "Main Menu", NamedTextColor.WHITE, List.of()));
        holder.onClick(49, () -> openMainMenu(player));

        if (page + 1 < totalPages) {
            inv.setItem(53, icon(Material.ARROW, "Next Page", NamedTextColor.YELLOW, List.of()));
            holder.onClick(53, nextPage);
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
        Consumer<InventoryClickEvent> action = holder.clickActions.get(event.getSlot());
        if (action != null) {
            action.accept(event);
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
        schedulerAdapter.runAtEntity(plugin, player, () -> {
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
