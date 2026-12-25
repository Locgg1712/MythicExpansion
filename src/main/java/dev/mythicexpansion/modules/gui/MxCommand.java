package dev.mythicexpansion.modules.gui;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import io.lumine.mythic.bukkit.MythicBukkit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Handles all {@code /mx} subcommands without conflicting with official MythicMobs commands:
 * {@code /mx}, {@code /mx menu}, {@code /mx mobs browse|edit}, {@code /mx items browse|edit},
 * {@code /mx reload}, {@code /mx debug}, {@code /mx version}.
 */
public final class MxCommand implements CommandExecutor, TabCompleter {

    private final MythicExpansionPlugin plugin;
    private final GuiManager guiManager;

    public MxCommand(MythicExpansionPlugin plugin, GuiManager guiManager) {
        this.plugin = plugin;
        this.guiManager = guiManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("GUI menu can only be opened in-game.", NamedTextColor.RED));
                return true;
            }
            guiManager.openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu" -> handleMenu(sender, args);
            case "dialog", "dialogs" -> handleDialog(sender, args);
            case "cmdskill", "cmdskills", "commands" -> handleCmdSkill(sender, args);
            case "mobs" -> handleMobs(sender, args);
            case "items" -> handleItems(sender, args);
            case "spawners" -> handleSpawners(sender, args);
            case "weapon", "weapons" -> handleWeapon(sender, args);
            case "reload" -> handleReload(sender);
            case "convert" -> handleConvert(sender, args);
            case "debug" -> handleDebug(sender, args);
            case "version" -> handleVersion(sender);
            default -> sendUsage(sender);
        }
        return true;
    }

    private void handleMenu(CommandSender sender, String[] args) {
        if (args.length < 2) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("GUI menu can only be opened in-game.", NamedTextColor.RED));
                return;
            }
            guiManager.openMainMenu(player);
            return;
        }
        if (args[1].equalsIgnoreCase("list")) {
            var ids = plugin.getCustomMenuEngine().listMenuIds();
            sender.sendMessage(Component.text("=== Custom YAML Menus (" + ids.size() + ") ===", NamedTextColor.GOLD));
            sender.sendMessage(Component.text(ids.isEmpty() ? "(none)" : String.join(", ", ids), NamedTextColor.GRAY));
            return;
        }
        if (!sender.hasPermission("mythicexpansion.gui.custommenu") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.gui.custommenu", NamedTextColor.RED));
            return;
        }
        String menuId = args[1];
        Player target;
        if (args.length >= 3) {
            target = org.bukkit.Bukkit.getPlayerExact(args[2]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not found: " + args[2], NamedTextColor.RED));
                return;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            sender.sendMessage(Component.text("Console must specify a player: /mx menu <menuId> <player>", NamedTextColor.YELLOW));
            return;
        }
        if (!plugin.getCustomMenuEngine().openMenu(target, menuId, null)) {
            sender.sendMessage(Component.text("Unknown custom menu: " + menuId + " (use /mx menu list)", NamedTextColor.RED));
        }
    }

    private void handleDialog(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.dialog") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.dialog", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            var ids = plugin.getDialogEngine().listDialogIds();
            sender.sendMessage(Component.text("=== Registered Dialogs (" + ids.size() + ") ===", NamedTextColor.AQUA));
            sender.sendMessage(Component.text(ids.isEmpty() ? "(none)" : String.join(", ", ids), NamedTextColor.GRAY));
            return;
        }
        if (args[1].equalsIgnoreCase("show") && args.length >= 3) {
            String dialogId = args[2];
            Player target;
            if (args.length >= 4) {
                target = org.bukkit.Bukkit.getPlayerExact(args[3]);
                if (target == null) {
                    sender.sendMessage(Component.text("Player not found: " + args[3], NamedTextColor.RED));
                    return;
                }
            } else if (sender instanceof Player p) {
                target = p;
            } else {
                sender.sendMessage(Component.text("Console must specify a player: /mx dialog show <dialogId> <player>", NamedTextColor.YELLOW));
                return;
            }
            if (!plugin.getDialogEngine().showDialog(target, dialogId, null)) {
                sender.sendMessage(Component.text("Unknown dialog: " + dialogId + " (use /mx dialog list)", NamedTextColor.RED));
            }
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx dialog <list | show <dialogId> [player]>", NamedTextColor.YELLOW));
    }

    private void handleCmdSkill(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.cmdskill") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.cmdskill", NamedTextColor.RED));
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("reload")) {
            int loaded = plugin.loadCommandSkills(false);
            sender.sendMessage(Component.text("[MythicExpansion] Reloaded " + loaded + " CommandSkill(s).", NamedTextColor.GREEN));
            return;
        }
        var ids = plugin.getCommandSkillEngine().listIds();
        sender.sendMessage(Component.text("=== Registered CommandSkills (" + ids.size() + ") ===", NamedTextColor.LIGHT_PURPLE));
        for (String id : ids) {
            plugin.getCommandSkillEngine().getDefinition(id).ifPresent(def ->
                    sender.sendMessage(Component.text("- /" + def.commandName() + " -> " + def.skill()
                            + " (cd=" + (def.cooldownMillis() / 1000.0) + "s)", NamedTextColor.GRAY)));
        }
    }

    private void handleConvert(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.convert") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.convert", NamedTextColor.RED));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mx convert <packPath>", NamedTextColor.YELLOW));
            return;
        }
        java.nio.file.Path source = java.nio.file.Path.of(args[1]);
        if (!source.isAbsolute()) {
            source = plugin.getDataFolder().toPath().resolve(source).normalize();
        }
        java.nio.file.Path output = source.resolveSibling(source.getFileName().toString() + "_mx_converted");
        try {
            var summary = plugin.getPackConverterEngine().convertDirectory(source, output);
            sender.sendMessage(Component.text(
                    "[MythicExpansion] Converted " + summary.filesWritten() + "/" + summary.filesScanned()
                            + " YAML files (" + summary.linesConverted() + " lines updated, "
                            + summary.manualReviewCount() + " manual review items) -> " + summary.outputDir(),
                    NamedTextColor.GREEN
            ));
            sender.sendMessage(Component.text("Report: " + summary.reportPath(), NamedTextColor.GRAY));
        } catch (java.io.IOException ex) {
            sender.sendMessage(Component.text("[MythicExpansion] Convert failed: " + ex.getMessage(), NamedTextColor.RED));
        }
    }

    private void handleWeapon(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.weapon.give")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.weapon.give", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            var all = plugin.getWeaponRegistry().listAll();
            sender.sendMessage(Component.text("=== Registered Class Weapons (" + all.size() + ") ===", NamedTextColor.LIGHT_PURPLE));
            for (var def : all) {
                sender.sendMessage(Component.text(
                        "- " + def.id() + " forms=" + def.forms() + " noCooldown=" + def.noCooldown(),
                        NamedTextColor.GRAY
                ));
            }
            return;
        }
        if (args[1].equalsIgnoreCase("give") && args.length >= 3) {
            String weaponId = args[2];
            Player target;
            if (args.length >= 4) {
                target = org.bukkit.Bukkit.getPlayerExact(args[3]);
                if (target == null) {
                    sender.sendMessage(Component.text("Player not found: " + args[3], NamedTextColor.RED));
                    return;
                }
            } else if (sender instanceof Player p) {
                target = p;
            } else {
                sender.sendMessage(Component.text("Console must specify a player: /mx weapon give <weaponId> <player>", NamedTextColor.YELLOW));
                return;
            }
            var stackOpt = plugin.getWeaponSkillEngine().createWeaponStack(weaponId);
            if (stackOpt.isEmpty()) {
                sender.sendMessage(Component.text("Unknown weapon ID: " + weaponId + " (use /mx weapon list)", NamedTextColor.RED));
                return;
            }
            var leftovers = target.getInventory().addItem(stackOpt.get());
            for (var drop : leftovers.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), drop);
            }
            sender.sendMessage(Component.text(
                    "[MythicExpansion] Gave weapon '" + weaponId + "' to " + target.getName() + ".",
                    NamedTextColor.GREEN
            ));
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx weapon <list | give <weaponId> [player]>", NamedTextColor.YELLOW));
    }

    private void handleMobs(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Mob browser/editor requires an in-game player.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("browse")) {
            String query = args.length >= 3 ? args[2] : "";
            guiManager.openMobBrowser(player, query, 0);
            return;
        }
        if (args[1].equalsIgnoreCase("edit") && args.length >= 3) {
            guiManager.openMobEditor(player, args[2]);
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx mobs <browse [query] | edit <mob>>", NamedTextColor.YELLOW));
    }

    private void handleItems(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Item browser/editor requires an in-game player.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("browse")) {
            String query = args.length >= 3 ? args[2] : "";
            guiManager.openItemBrowser(player, query, 0);
            return;
        }
        if (args[1].equalsIgnoreCase("edit") && args.length >= 3) {
            guiManager.openItemEditor(player, args[2]);
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx items <browse [query] | edit <item>>", NamedTextColor.YELLOW));
    }

    private void handleSpawners(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Spawner browser/editor requires an in-game player.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("browse")) {
            String query = args.length >= 3 ? args[2] : "";
            guiManager.openSpawnerBrowser(player, query, 0);
            return;
        }
        if (args[1].equalsIgnoreCase("edit") && args.length >= 3) {
            guiManager.openSpawnerEditor(player, args[2]);
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx spawners <browse [query] | edit <spawner>>", NamedTextColor.YELLOW));
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("mythicexpansion.reload")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.reload", NamedTextColor.RED));
            return;
        }
        plugin.reloadPluginConfig();
        sender.sendMessage(Component.text("[MythicExpansion] Configuration reloaded and validated.", NamedTextColor.GREEN));
    }

    private void handleDebug(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.debug")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.debug", NamedTextColor.RED));
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("registry")) {
            sender.sendMessage(Component.text("=== Compatibility Registry (Baseline: MythicMobs 5.14.0) ===", NamedTextColor.AQUA));
            for (ComponentDescriptor d : plugin.getComponentRegistry().listAll()) {
                sender.sendMessage(Component.text(
                        "- " + d.canonicalName() + " [" + d.type() + "] status=" + d.status()
                                + " compat=" + d.compatibilityLevel() + " premium=" + d.requiresPremium(),
                        NamedTextColor.GRAY
                ));
            }
            return;
        }
        sender.sendMessage(Component.text("=== MythicExpansion Diagnostics ===", NamedTextColor.AQUA));
        sender.sendMessage(Component.text("PlaceholderAPI: " + plugin.getPapiBridge().isAvailable(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("WorldEdit: " + plugin.getWorldEditBridge().isAvailable()
                + " (FAWE=" + plugin.getWorldEditBridge().isFawe() + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("BetterModel: " + plugin.getBetterModelBridge().isAvailable()
                + " (activeVfx=" + plugin.getBetterModelBridge().getActiveTrackerCount() + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("ItemsAdder: " + plugin.getItemsAdderBridge().isAvailable(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Registered Weapons: " + plugin.getWeaponRegistry().listAll().size(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Custom Menus: " + plugin.getCustomMenuEngine().listMenuIds().size(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Dialogs: " + plugin.getDialogEngine().listDialogIds().size(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("CommandSkills: " + plugin.getCommandSkillEngine().count(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Math AST Cache Entries: " + plugin.getExpressionEngine().cacheSize(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Projectiles: " + plugin.getProjectileEngine().activeCount(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Damage Auras: " + plugin.getDamageEngine().totalActiveAuraCount(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Terminable Auras: " + plugin.getAuraEngine().getActiveCount(), NamedTextColor.GRAY));
        Map<ComponentDescriptor.ComponentType, Integer> counts = plugin.getComponentRegistry().countsByType();
        sender.sendMessage(Component.text("Registered Components: " + counts + " (use '/mx debug registry' for details)", NamedTextColor.GRAY));
    }

    private void handleVersion(CommandSender sender) {
        sender.sendMessage(Component.text("MythicExpansion v" + plugin.getPluginMeta().getVersion()
                + " (Paper 26.3 / MythicMobs 5.14.0)", NamedTextColor.AQUA));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /mx <menu [list|<id>] | dialog <list|show <id>> | cmdskill <list|reload> | mobs browse|edit | items browse|edit | spawners browse|edit | weapon list|give | convert <packPath> | reload | debug [registry] | version>",
                NamedTextColor.YELLOW
        ));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filterPrefix(List.of("menu", "dialog", "cmdskill", "mobs", "items", "spawners", "weapon", "convert", "reload", "debug", "version"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("menu")) {
            List<String> opts = new ArrayList<>();
            opts.add("list");
            opts.addAll(plugin.getCustomMenuEngine().listMenuIds());
            return filterPrefix(opts, args[1]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("dialog") || args[0].equalsIgnoreCase("dialogs"))) {
            return filterPrefix(List.of("list", "show"), args[1]);
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("dialog") || args[0].equalsIgnoreCase("dialogs")) && args[1].equalsIgnoreCase("show")) {
            return filterPrefix(new ArrayList<>(plugin.getDialogEngine().listDialogIds()), args[2]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("cmdskill") || args[0].equalsIgnoreCase("cmdskills"))) {
            return filterPrefix(List.of("list", "reload"), args[1]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("mobs") || args[0].equalsIgnoreCase("items") || args[0].equalsIgnoreCase("spawners"))) {
            return filterPrefix(List.of("browse", "edit"), args[1]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("weapon") || args[0].equalsIgnoreCase("weapons"))) {
            return filterPrefix(List.of("list", "give"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("debug")) {
            return filterPrefix(List.of("registry"), args[1]);
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("weapon") || args[0].equalsIgnoreCase("weapons")) && args[1].equalsIgnoreCase("give")) {
            List<String> weaponIds = plugin.getWeaponRegistry().listAll().stream()
                    .map(d -> d.id())
                    .toList();
            return filterPrefix(weaponIds, args[2]);
        }
        if (args.length == 4 && (args[0].equalsIgnoreCase("weapon") || args[0].equalsIgnoreCase("weapons")) && args[1].equalsIgnoreCase("give")) {
            List<String> players = org.bukkit.Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .toList();
            return filterPrefix(players, args[3]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("edit")) {
            if (args[0].equalsIgnoreCase("mobs")) {
                return filterPrefix(new ArrayList<>(MythicBukkit.inst().getMobManager().getMobNames()), args[2]);
            }
            if (args[0].equalsIgnoreCase("items")) {
                return filterPrefix(new ArrayList<>(MythicBukkit.inst().getItemManager().getItemNames()), args[2]);
            }
            if (args[0].equalsIgnoreCase("spawners")) {
                List<String> names = MythicBukkit.inst().getSpawnerManager().getSpawners().stream()
                        .map(s -> s.getName())
                        .toList();
                return filterPrefix(names, args[2]);
            }
        }
        return List.of();
    }

    private static List<String> filterPrefix(List<String> candidates, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        return candidates.stream()
                .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lower))
                .limit(32)
                .toList();
    }
}
