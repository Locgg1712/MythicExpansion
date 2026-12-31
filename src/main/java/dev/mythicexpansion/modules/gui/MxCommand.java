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
            case "camera", "cinematic", "cinematics" -> handleCamera(sender, args);
            case "pin", "pins" -> handlePin(sender, args);
            case "mobs" -> handleMobs(sender, args);
            case "items" -> handleItems(sender, args);
            case "spawners" -> handleSpawners(sender, args);
            case "weapon", "weapons" -> handleWeapon(sender, args);
            case "reload" -> handleReload(sender);
            case "convert" -> handleConvert(sender, args);
            case "validate" -> handleValidate(sender, args);
            case "scaling" -> handleScaling(sender, args);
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

    private void handleCamera(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.camera") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.camera", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            var ids = plugin.getCinematicEngine().listPathIds();
            sender.sendMessage(Component.text("=== Registered Cinematics (" + ids.size() + ") ===", NamedTextColor.AQUA));
            sender.sendMessage(Component.text(ids.isEmpty() ? "(none)" : String.join(", ", ids), NamedTextColor.GRAY));
            return;
        }
        if (args[1].equalsIgnoreCase("play") && args.length >= 3) {
            String pathId = args[2];
            Player target = args.length >= 4 ? org.bukkit.Bukkit.getPlayerExact(args[3])
                    : (sender instanceof Player p ? p : null);
            if (target == null) {
                sender.sendMessage(Component.text("Specify an online player: /mx camera play <id> [player]", NamedTextColor.RED));
                return;
            }
            if (plugin.getCinematicEngine().play(target, pathId)) {
                sender.sendMessage(Component.text("[MythicExpansion] Playing cinematic '" + pathId + "' for " + target.getName() + ".", NamedTextColor.GREEN));
            } else {
                sender.sendMessage(Component.text("Unknown or empty cinematic: " + pathId, NamedTextColor.RED));
            }
            return;
        }
        if (args[1].equalsIgnoreCase("stop")) {
            Player target = args.length >= 3 ? org.bukkit.Bukkit.getPlayerExact(args[2])
                    : (sender instanceof Player p ? p : null);
            if (target == null) {
                sender.sendMessage(Component.text("Specify an online player: /mx camera stop [player]", NamedTextColor.RED));
                return;
            }
            boolean stopped = plugin.getCinematicEngine().stop(target, true);
            sender.sendMessage(Component.text(
                    stopped ? "[MythicExpansion] Stopped cinematic for " + target.getName() + "." : "No active cinematic for " + target.getName() + ".",
                    stopped ? NamedTextColor.GREEN : NamedTextColor.YELLOW
            ));
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx camera <list | play <id> [player] | stop [player]>", NamedTextColor.YELLOW));
    }

    private void handlePin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.pin") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.pin", NamedTextColor.RED));
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            var locs = plugin.getPinEngine().listLocationIds();
            var regs = plugin.getPinEngine().listRegionIds();
            sender.sendMessage(Component.text("=== Pins (locations=" + locs.size() + ", regions=" + regs.size() + ") ===", NamedTextColor.GOLD));
            sender.sendMessage(Component.text("Locations: " + (locs.isEmpty() ? "(none)" : String.join(", ", locs)), NamedTextColor.GRAY));
            sender.sendMessage(Component.text("Regions: " + (regs.isEmpty() ? "(none)" : String.join(", ", regs)), NamedTextColor.GRAY));
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("remove") && args.length >= 3) {
            boolean removed = plugin.getPinEngine().remove(args[2]);
            plugin.getPinEngine().save();
            sender.sendMessage(Component.text(
                    removed ? "[MythicExpansion] Removed pin '" + args[2] + "'." : "Pin not found: " + args[2],
                    removed ? NamedTextColor.GREEN : NamedTextColor.RED
            ));
            return;
        }
        if (action.equals("info") && args.length >= 3) {
            var locOpt = plugin.getPinEngine().getLocation(args[2]);
            var regOpt = plugin.getPinEngine().getRegion(args[2]);
            if (locOpt.isEmpty() && regOpt.isEmpty()) {
                sender.sendMessage(Component.text("Pin not found: " + args[2], NamedTextColor.RED));
                return;
            }
            locOpt.ifPresent(p -> sender.sendMessage(Component.text(
                    "Pin Location '" + p.id() + "': " + p.worldName() + String.format(Locale.ROOT, " (%.2f, %.2f, %.2f)", p.x(), p.y(), p.z()),
                    NamedTextColor.AQUA
            )));
            regOpt.ifPresent(r -> sender.sendMessage(Component.text(
                    "Pin Region '" + r.id() + "' [" + r.shape() + "]: " + r.worldName()
                            + String.format(Locale.ROOT, " [%.1f,%.1f,%.1f -> %.1f,%.1f,%.1f]", r.minX(), r.minY(), r.minZ(), r.maxX(), r.maxY(), r.maxZ()),
                    NamedTextColor.GOLD
            )));
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Adding/moving/teleporting to pins requires an in-game player.", NamedTextColor.RED));
            return;
        }
        if (action.equals("tp") && args.length >= 3) {
            var locOpt = plugin.getPinEngine().getLocation(args[2]);
            if (locOpt.isEmpty()) {
                sender.sendMessage(Component.text("Pin location not found: " + args[2], NamedTextColor.RED));
                return;
            }
            var pin = locOpt.get();
            org.bukkit.World w = org.bukkit.Bukkit.getWorld(pin.worldName());
            if (w == null) {
                sender.sendMessage(Component.text("World not loaded: " + pin.worldName(), NamedTextColor.RED));
                return;
            }
            player.teleport(new org.bukkit.Location(w, pin.x(), pin.y(), pin.z()));
            sender.sendMessage(Component.text("[MythicExpansion] Teleported to pin '" + pin.id() + "'.", NamedTextColor.GREEN));
            return;
        }
        org.bukkit.Location loc = player.getLocation();
        if ((action.equals("add") || action.equals("move")) && args.length >= 3) {
            plugin.getPinEngine().setLocation(args[2], loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ());
            plugin.getPinEngine().save();
            sender.sendMessage(Component.text("[MythicExpansion] " + (action.equals("move") ? "Moved" : "Pinned")
                    + " location '" + args[2] + "' to your position.", NamedTextColor.GREEN));
            return;
        }
        if (action.equals("region") && args.length >= 4) {
            double radius;
            try {
                radius = Math.max(0.5, Double.parseDouble(args[3]));
            } catch (NumberFormatException ex) {
                sender.sendMessage(Component.text("Invalid radius: " + args[3], NamedTextColor.RED));
                return;
            }
            var shape = args.length >= 5
                    ? dev.mythicexpansion.modules.pin.PinDefinition.PinShape.parse(args[4])
                    : dev.mythicexpansion.modules.pin.PinDefinition.PinShape.CUBOID;
            var reg = switch (shape) {
                case SPHERE -> dev.mythicexpansion.modules.pin.PinDefinition.PinRegion.fromSphere(
                        args[2], loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), radius);
                case CYLINDER -> dev.mythicexpansion.modules.pin.PinDefinition.PinRegion.fromCylinder(
                        args[2], loc.getWorld().getName(), loc.getX(), loc.getY() - radius, loc.getZ(), radius, radius * 2.0);
                default -> dev.mythicexpansion.modules.pin.PinDefinition.PinRegion.fromCenter(
                        args[2], loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), radius);
            };
            plugin.getPinEngine().setRegion(reg);
            plugin.getPinEngine().save();
            sender.sendMessage(Component.text("[MythicExpansion] Pinned region '" + args[2] + "' [" + shape + "] (radius=" + radius + ").", NamedTextColor.GREEN));
            return;
        }
        sender.sendMessage(Component.text("Usage: /mx pin <list | add <id> | move <id> | tp <id> | info <id> | remove <id> | region <id> <radius> [cuboid|sphere|cylinder]>", NamedTextColor.YELLOW));
    }

    private void handleConvert(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.convert") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.convert", NamedTextColor.RED));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mx convert <packPath | preview <packPath> | compile [packName]>", NamedTextColor.YELLOW));
            return;
        }
        if (args[1].equalsIgnoreCase("preview")) {
            if (args.length < 3) {
                sender.sendMessage(Component.text("Usage: /mx convert preview <packPath>", NamedTextColor.YELLOW));
                return;
            }
            java.nio.file.Path source = java.nio.file.Path.of(args[2]);
            if (!source.isAbsolute()) {
                source = plugin.getDataFolder().toPath().resolve(source).normalize();
            }
            try {
                var preview = plugin.getPackConverterEngine().previewDirectory(source);
                sender.sendMessage(Component.text(
                        "[Preview] Scanned " + preview.filesScanned() + " file(s): "
                                + preview.filesWithChanges() + " would change, "
                                + preview.totalLinesChanged() + " line(s), "
                                + preview.manualReviews() + " manual review item(s). (No files written)",
                        NamedTextColor.AQUA
                ));
                for (var diff : preview.fileDiffs().stream().limit(5).toList()) {
                    sender.sendMessage(Component.text("- " + diff.relativePath() + " (" + diff.linesChanged() + " changes)", NamedTextColor.YELLOW));
                    for (String line : diff.sampleDiffs().stream().limit(4).toList()) {
                        sender.sendMessage(Component.text("    " + line, NamedTextColor.GRAY));
                    }
                }
            } catch (java.io.IOException ex) {
                sender.sendMessage(Component.text("[MythicExpansion] Preview failed: " + ex.getMessage(), NamedTextColor.RED));
            }
            return;
        }
        java.nio.file.Path source;
        java.nio.file.Path output;
        if (args[1].equalsIgnoreCase("compile")) {
            java.nio.file.Path sourceRoot = plugin.getDataFolder().toPath().resolve(plugin.getPluginConfig().getSourcePacksDirectory());
            String packName = args.length >= 3 ? args[2] : "";
            source = packName.isBlank() ? sourceRoot : sourceRoot.resolve(packName).normalize();
            org.bukkit.plugin.Plugin mm = org.bukkit.Bukkit.getPluginManager().getPlugin("MythicMobs");
            java.nio.file.Path outRoot = (mm != null && mm.getDataFolder() != null)
                    ? mm.getDataFolder().toPath().resolve("Packs")
                    : plugin.getDataFolder().toPath().resolve("compiled-packs");
            String outName = packName.isBlank() ? "compiled_mx" : packName + "_mx";
            output = outRoot.resolve(outName).normalize();
        } else {
            source = java.nio.file.Path.of(args[1]);
            if (!source.isAbsolute()) {
                source = plugin.getDataFolder().toPath().resolve(source).normalize();
            }
            output = source.resolveSibling(source.getFileName().toString() + "_mx_converted");
        }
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
        if (args.length >= 4 && args[1].equalsIgnoreCase("edit")) {
            handleItemCliEdit(sender, args);
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Item browser/editor requires an in-game player (or use /mx items edit <item> <lore|enchants|stats|components> ...).", NamedTextColor.RED));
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
        sender.sendMessage(Component.text("Usage: /mx items <browse [query] | edit <item> [lore|enchants|stats|components ...]>", NamedTextColor.YELLOW));
    }

    private void handleItemCliEdit(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.gui.items.edit") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.gui.items.edit", NamedTextColor.RED));
            return;
        }
        String itemName = args[2];
        var opt = MythicBukkit.inst().getItemManager().getItem(itemName);
        if (opt.isEmpty() || opt.get().getFile() == null || !opt.get().getFile().isFile()) {
            sender.sendMessage(Component.text("MythicItem or backing YAML file not found: " + itemName, NamedTextColor.RED));
            return;
        }
        var item = opt.get();
        java.io.File file = item.getFile();
        String section = args[3].toLowerCase(Locale.ROOT);
        try {
            var persistence = guiManager.getPersistence();
            switch (section) {
                case "stats" -> {
                    if (args.length < 6) {
                        sender.sendMessage(Component.text("Usage: /mx items edit <item> stats <key> <value>", NamedTextColor.YELLOW));
                        return;
                    }
                    String key = args[4].toUpperCase(Locale.ROOT);
                    String val = args[5];
                    persistence.updateItemProperties(file, item.getInternalName(), Map.of("MythicExpansion.Stats." + key, val));
                    sender.sendMessage(Component.text("[MythicExpansion] Set stat " + key + "=" + val + " on " + item.getInternalName() + ".", NamedTextColor.GREEN));
                }
                case "components" -> {
                    if (args.length < 6) {
                        sender.sendMessage(Component.text("Usage: /mx items edit <item> components <key> <value>", NamedTextColor.YELLOW));
                        return;
                    }
                    String key = args[4];
                    String rawVal = args[5];
                    Object val = (rawVal.equalsIgnoreCase("true") || rawVal.equalsIgnoreCase("false"))
                            ? Boolean.parseBoolean(rawVal) : rawVal;
                    persistence.updateItemProperties(file, item.getInternalName(), Map.of("MythicExpansion.Components." + key, val));
                    sender.sendMessage(Component.text("[MythicExpansion] Set component " + key + "=" + rawVal + " on " + item.getInternalName() + ".", NamedTextColor.GREEN));
                }
                case "lore" -> {
                    if (args.length >= 5 && args[4].equalsIgnoreCase("clear")) {
                        persistence.updateItemProperties(file, item.getInternalName(), Map.of("Lore", List.of()));
                        sender.sendMessage(Component.text("[MythicExpansion] Cleared lore on " + item.getInternalName() + ".", NamedTextColor.GREEN));
                    } else if (args.length >= 6 && args[4].equalsIgnoreCase("add")) {
                        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
                        List<String> lore = new ArrayList<>(yaml.getStringList(item.getInternalName() + ".Lore"));
                        String line = String.join(" ", java.util.Arrays.copyOfRange(args, 5, args.length));
                        lore.add(line);
                        persistence.updateItemProperties(file, item.getInternalName(), Map.of("Lore", lore));
                        sender.sendMessage(Component.text("[MythicExpansion] Added lore line to " + item.getInternalName() + ".", NamedTextColor.GREEN));
                    } else {
                        sender.sendMessage(Component.text("Usage: /mx items edit <item> lore <add <text...> | clear>", NamedTextColor.YELLOW));
                    }
                }
                case "enchants" -> {
                    if (args.length >= 5 && args[4].equalsIgnoreCase("clear")) {
                        persistence.updateItemProperties(file, item.getInternalName(), Map.of("Enchantments", List.of()));
                        sender.sendMessage(Component.text("[MythicExpansion] Cleared enchantments on " + item.getInternalName() + ".", NamedTextColor.GREEN));
                    } else if (args.length >= 7 && args[4].equalsIgnoreCase("add")) {
                        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
                        List<String> enchants = new ArrayList<>(yaml.getStringList(item.getInternalName() + ".Enchantments"));
                        String entry = args[5].toUpperCase(Locale.ROOT) + ":" + args[6];
                        enchants.add(entry);
                        persistence.updateItemProperties(file, item.getInternalName(), Map.of("Enchantments", enchants));
                        sender.sendMessage(Component.text("[MythicExpansion] Added enchantment " + entry + " to " + item.getInternalName() + ".", NamedTextColor.GREEN));
                    } else {
                        sender.sendMessage(Component.text("Usage: /mx items edit <item> enchants <add <enchant> <level> | clear>", NamedTextColor.YELLOW));
                    }
                }
                default -> sender.sendMessage(Component.text("Unknown edit section: " + section + " (use lore|enchants|stats|components)", NamedTextColor.YELLOW));
            }
        } catch (Exception ex) {
            sender.sendMessage(Component.text("[MythicExpansion] Failed to save item YAML: " + ex.getMessage(), NamedTextColor.RED));
        }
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
        plugin.getWeaponRegistry().lastLoadError().ifPresentOrElse(
                error -> sender.sendMessage(Component.text(
                        "[MythicExpansion] Previous weapons retained. " + error, NamedTextColor.RED)),
                () -> sender.sendMessage(Component.text("[MythicExpansion] Configuration reloaded.", NamedTextColor.GREEN)));
    }

    private void handleValidate(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.admin") && !sender.hasPermission("mythicexpansion.reload")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.admin", NamedTextColor.RED));
            return;
        }
        boolean migrateMode = args.length >= 2 && args[1].equalsIgnoreCase("migrate");
        int pathArgIdx = migrateMode ? 2 : 1;
        java.nio.file.Path targetDir = args.length > pathArgIdx
                ? plugin.getDataFolder().toPath().resolve(args[pathArgIdx]).normalize()
                : plugin.getDataFolder().toPath();
        java.util.Set<String> externalSkills = new java.util.LinkedHashSet<>();
        try {
            if (MythicBukkit.inst() != null && MythicBukkit.inst().getSkillManager() != null) {
                externalSkills.addAll(MythicBukkit.inst().getSkillManager().getSkillNames());
            }
        } catch (Throwable ignored) {}
        if (migrateMode) {
            var migReport = plugin.getPackValidatorEngine().validateForMigration(targetDir, externalSkills);
            var report = migReport.validationReport();
            sender.sendMessage(Component.text("[MythicExpansion] " + migReport.formatSummary(),
                    report.hasErrors() ? NamedTextColor.RED : NamedTextColor.GREEN));
            int shown = 0;
            for (var issue : report.issues()) {
                if (shown++ >= 10) {
                    sender.sendMessage(Component.text("... and " + (report.issues().size() - 10) + " more issue(s).", NamedTextColor.GRAY));
                    break;
                }
                sender.sendMessage(Component.text(issue.format(),
                        issue.severity() == dev.mythicexpansion.modules.converter.PackValidatorEngine.Severity.ERROR
                                ? NamedTextColor.RED : NamedTextColor.YELLOW));
            }
            int shownHints = 0;
            for (var hint : migReport.hints()) {
                if (shownHints++ >= 20) {
                    sender.sendMessage(Component.text("... and " + (migReport.hints().size() - 20) + " more migration hint(s).", NamedTextColor.GRAY));
                    break;
                }
                sender.sendMessage(Component.text(hint.format(), NamedTextColor.AQUA));
            }
            return;
        }
        var report = plugin.getPackValidatorEngine().validateDirectory(targetDir, externalSkills);
        sender.sendMessage(Component.text("[MythicExpansion] " + report.formatSummary(),
                report.hasErrors() ? NamedTextColor.RED : NamedTextColor.GREEN));
        int shown = 0;
        for (var issue : report.issues()) {
            if (shown++ >= 20) {
                sender.sendMessage(Component.text("... and " + (report.issues().size() - 20) + " more issue(s).", NamedTextColor.GRAY));
                break;
            }
            sender.sendMessage(Component.text(issue.format(),
                    issue.severity() == dev.mythicexpansion.modules.converter.PackValidatorEngine.Severity.ERROR
                            ? NamedTextColor.RED : NamedTextColor.YELLOW));
        }
    }

    private void handleScaling(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.debug") && !sender.hasPermission("mythicexpansion.admin")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.debug", NamedTextColor.RED));
            return;
        }
        if (args.length < 4 || !args[1].equalsIgnoreCase("preview")) {
            sender.sendMessage(Component.text("Usage: /mx scaling preview <mobType> <level> [world]", NamedTextColor.YELLOW));
            return;
        }
        String mobType = args[2];
        double level;
        try {
            level = Double.parseDouble(args[3]);
        } catch (NumberFormatException ex) {
            sender.sendMessage(Component.text("Invalid level: " + args[3], NamedTextColor.RED));
            return;
        }
        String world = args.length >= 5 ? args[4] : "world";
        var scaled = plugin.getScalingEngine().preview(world, mobType, 100.0, 10.0, 0.0, 0.25, level, 1.0);
        var sources = plugin.getScalingEngine().resolveEffectiveRuleSource(world, mobType);
        sender.sendMessage(Component.text(String.format(Locale.ROOT,
                "Scaling preview [%s @ %s lvl=%.1f] HP=%.1f(%s) DMG=%.1f(%s) ARM=%.1f(%s) SPD=%.3f(%s)",
                mobType, world, level,
                scaled.health(), sources.health(),
                scaled.damage(), sources.damage(),
                scaled.armor(), sources.armor(),
                scaled.speed(), sources.speed()), NamedTextColor.AQUA));
    }

    private void handleDebug(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythicexpansion.debug")) {
            sender.sendMessage(Component.text("You lack permission: mythicexpansion.debug", NamedTextColor.RED));
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("perf")) {
            var profiler = plugin.getEngineProfiler();
            if (args.length >= 3) {
                switch (args[2].toLowerCase(Locale.ROOT)) {
                    case "on" -> {
                        profiler.setEnabled(true);
                        sender.sendMessage(Component.text("Engine profiling enabled.", NamedTextColor.GREEN));
                        return;
                    }
                    case "off" -> {
                        profiler.setEnabled(false);
                        sender.sendMessage(Component.text("Engine profiling disabled.", NamedTextColor.YELLOW));
                        return;
                    }
                    case "reset" -> {
                        profiler.reset();
                        sender.sendMessage(Component.text("Engine profiler metrics reset.", NamedTextColor.GREEN));
                        return;
                    }
                    case "skills" -> {
                        var skills = profiler.snapshotSkills();
                        sender.sendMessage(Component.text(
                                "=== MythicExpansion Skill Performance (enabled=" + profiler.isEnabled() + ") ===",
                                NamedTextColor.AQUA));
                        if (skills.isEmpty()) {
                            sender.sendMessage(Component.text("No skill samples recorded yet.", NamedTextColor.GRAY));
                        } else {
                            for (var m : skills.values()) {
                                sender.sendMessage(Component.text(String.format(Locale.ROOT,
                                        "- %s: n=%d avg=%.1fus p50=%.1fus p95=%.1fus p99=%.1fus max=%.1fus targets=%s",
                                        m.engine(), m.totalSamples(), m.avgMicros(), m.p50Micros(),
                                        m.p95Micros(), m.p99Micros(), m.maxMicros(),
                                        m.targetsScanned() > 0L ? String.valueOf(m.targetsScanned()) : "n/a"),
                                        NamedTextColor.GRAY));
                            }
                        }
                        return;
                    }
                    default -> {
                        sender.sendMessage(Component.text("Usage: /mx debug perf [on|off|reset|skills]", NamedTextColor.YELLOW));
                        return;
                    }
                }
            }
            double tps = 20.0;
            try {
                double[] tpsArr = org.bukkit.Bukkit.getTPS();
                if (tpsArr != null && tpsArr.length > 0 && Double.isFinite(tpsArr[0])) {
                    tps = tpsArr[0];
                }
            } catch (Throwable ignored) {}
            int mult = dev.mythicexpansion.core.perf.EngineProfiler.computeThrottleMultiplier(tps, 18.0, 15.0);
            sender.sendMessage(Component.text(String.format(Locale.ROOT,
                    "=== MythicExpansion Performance (TPS=%.2f, Throttle=%dx, Profiling=%s) ===",
                    tps, mult, profiler.isEnabled() ? "ON" : "OFF"), NamedTextColor.AQUA));
            var mspt = profiler.snapshotMspt();
            if (mspt.samples() > 0L) {
                sender.sendMessage(Component.text(String.format(Locale.ROOT,
                        "MSPT: n=%d avg=%.2fms p50=%.2fms p95=%.2fms p99=%.2fms max=%.2fms",
                        mspt.samples(), mspt.avgMspt(), mspt.p50Mspt(), mspt.p95Mspt(), mspt.p99Mspt(), mspt.maxMspt()),
                        NamedTextColor.GRAY));
            }
            var res = profiler.snapshotResources();
            sender.sendMessage(Component.text(String.format(Locale.ROOT,
                    "Resources: projectiles=%d bullets=%d tasks=%d models=%d hitboxes=%d",
                    res.activeProjectiles(), res.activeBullets(), res.activeTasks(),
                    res.activeModels(), res.activeHitboxSessions()),
                    NamedTextColor.GRAY));
            var all = profiler.snapshotAll();
            if (all.isEmpty()) {
                sender.sendMessage(Component.text("No engine tick samples recorded yet.", NamedTextColor.GRAY));
            } else {
                for (var m : all.values()) {
                    sender.sendMessage(Component.text(String.format(Locale.ROOT,
                            "- %s: n=%d avg=%.1fus p50=%.1fus p95=%.1fus p99=%.1fus max=%.1fus targets=%s alloc=%s",
                            m.engine(), m.totalSamples(), m.avgMicros(), m.p50Micros(), m.p95Micros(),
                            m.p99Micros(), m.maxMicros(),
                            m.targetsScanned() > 0L ? String.valueOf(m.targetsScanned()) : "n/a",
                            m.allocatedBytes() > 0L ? m.allocatedBytes() + "B" : "n/a"),
                            NamedTextColor.GRAY));
                }
            }
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("compat")) {
            sender.sendMessage(Component.text("=== MythicExpansion Compatibility Profile ===", NamedTextColor.AQUA));
            for (String line : plugin.getPlatformProfile().diagnosticLines()) {
                sender.sendMessage(Component.text(line, NamedTextColor.GRAY));
            }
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
        if (args.length >= 2 && (args[1].equalsIgnoreCase("last") || args[1].equalsIgnoreCase("trace"))) {
            if (!sender.hasPermission("mythicexpansion.admin")) {
                sender.sendMessage(Component.text("You lack permission: mythicexpansion.admin", NamedTextColor.RED));
                return;
            }
            var traceEngine = plugin.getSkillTraceEngine();
            if (args[1].equalsIgnoreCase("last")) {
                Player target = args.length >= 3 ? org.bukkit.Bukkit.getPlayerExact(args[2])
                        : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(Component.text("Usage: /mx debug last <player>", NamedTextColor.YELLOW));
                    return;
                }
                var opt = traceEngine.getLastTrace(target.getUniqueId());
                if (opt.isEmpty()) {
                    sender.sendMessage(Component.text("No recent cast trace for " + target.getName() + ".", NamedTextColor.GRAY));
                } else {
                    sender.sendMessage(Component.text(traceEngine.formatSummary(opt.get()), NamedTextColor.AQUA));
                }
                return;
            }
            if (args.length >= 3 && (args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("off"))) {
                Player target = args.length >= 4 ? org.bukkit.Bukkit.getPlayerExact(args[3])
                        : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(Component.text("Usage: /mx debug trace <on|off> <player>", NamedTextColor.YELLOW));
                    return;
                }
                boolean enable = args[2].equalsIgnoreCase("on");
                traceEngine.setTracingEnabled(target.getUniqueId(), enable);
                sender.sendMessage(Component.text(
                        "Skill tracing " + (enable ? "enabled" : "disabled") + " for " + target.getName() + ".",
                        enable ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
                return;
            }
            if (args.length >= 3) {
                var opt = traceEngine.getTraceById(args[2]);
                if (opt.isEmpty()) {
                    sender.sendMessage(Component.text("Trace not found or expired: " + args[2], NamedTextColor.RED));
                    return;
                }
                for (String line : traceEngine.formatDetailed(opt.get())) {
                    sender.sendMessage(Component.text(line,
                            line.contains("[FIRST FAILURE]") ? NamedTextColor.RED : NamedTextColor.GRAY));
                }
                return;
            }
            sender.sendMessage(Component.text("Usage: /mx debug trace <<castId> | on|off [player]>", NamedTextColor.YELLOW));
            return;
        }
        sender.sendMessage(Component.text("=== MythicExpansion Diagnostics ===", NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Platform: " + plugin.getPlatformProfile().shortSummary(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("DataComponents: " + plugin.getPlatformProfile().supportedDataComponentCount()
                + "/" + plugin.getPlatformProfile().dataComponents().size(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Scheduler Mode: " + plugin.getSchedulerAdapter().modeName(), NamedTextColor.GRAY));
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
        sender.sendMessage(Component.text("Cinematics: " + plugin.getCinematicEngine().listPathIds().size()
                + " (active=" + plugin.getCinematicEngine().getActiveCount() + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Pins: " + plugin.getPinEngine().count()
                + " (loc=" + plugin.getPinEngine().listLocationIds().size()
                + ", reg=" + plugin.getPinEngine().listRegionIds().size() + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Math AST Cache Entries: " + plugin.getExpressionEngine().cacheSize(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Encounters: " + plugin.getEncounterManager().activeEncounterCount(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Projectiles: " + plugin.getProjectileEngine().activeCount(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Bullets: " + plugin.getBulletEngine().getActiveCount(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Damage Auras: " + plugin.getDamageEngine().totalActiveAuraCount(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Active Terminable Auras: " + plugin.getAuraEngine().getActiveCount(), NamedTextColor.GRAY));
        Map<ComponentDescriptor.ComponentType, Integer> counts = plugin.getComponentRegistry().countsByType();
        sender.sendMessage(Component.text("Registered Components: " + counts + " (use '/mx debug registry|perf|compat|last|trace')", NamedTextColor.GRAY));
    }

    private void handleVersion(CommandSender sender) {
        String commit = readManifestCommit();
        String commitSuffix = commit.isEmpty() ? "" : " @" + commit;
        sender.sendMessage(Component.text("MythicExpansion v" + plugin.getPluginMeta().getVersion()
                + commitSuffix
                + " (" + plugin.getPlatformProfile().shortSummary() + ")", NamedTextColor.AQUA));
    }

    private String readManifestCommit() {
        try {
            java.util.Enumeration<java.net.URL> manifests =
                    plugin.getClass().getClassLoader().getResources("META-INF/MANIFEST.MF");
            while (manifests.hasMoreElements()) {
                java.net.URL url = manifests.nextElement();
                try (java.io.InputStream in = url.openStream()) {
                    java.util.jar.Manifest mf = new java.util.jar.Manifest(in);
                    String title = mf.getMainAttributes().getValue("Implementation-Title");
                    if (!"MythicExpansion".equals(title)) continue;
                    String commit = mf.getMainAttributes().getValue("Git-Commit");
                    if (commit == null || commit.isBlank() || "unknown".equalsIgnoreCase(commit)) continue;
                    return commit.length() > 12 ? commit.substring(0, 12) : commit;
                }
            }
            return "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /mx <menu [list|<id>] | dialog <list|show <id>> | cmdskill <list|reload> | camera <list|play|stop> | pin <list|add|move|tp|info|remove|region> | mobs browse|edit | items browse|edit | spawners browse|edit | weapon list|give | convert <packPath|preview <path>|compile [pack]> | validate [path] | scaling preview <mob> <level> [world] | reload | debug [registry|perf|compat] | version>",
                NamedTextColor.YELLOW
        ));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filterPrefix(List.of("menu", "dialog", "cmdskill", "camera", "pin", "mobs", "items", "spawners", "weapon", "convert", "validate", "scaling", "reload", "debug", "version"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("validate")) {
            return filterPrefix(List.of("migrate"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("scaling")) {
            return filterPrefix(List.of("preview"), args[1]);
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
        if (args.length == 2 && (args[0].equalsIgnoreCase("camera") || args[0].equalsIgnoreCase("cinematic"))) {
            return filterPrefix(List.of("list", "play", "stop"), args[1]);
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("camera") || args[0].equalsIgnoreCase("cinematic")) && args[1].equalsIgnoreCase("play")) {
            return filterPrefix(new ArrayList<>(plugin.getCinematicEngine().listPathIds()), args[2]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("pin") || args[0].equalsIgnoreCase("pins"))) {
            return filterPrefix(List.of("list", "add", "move", "tp", "info", "remove", "region"), args[1]);
        }
        if (args.length == 5 && (args[0].equalsIgnoreCase("pin") || args[0].equalsIgnoreCase("pins")) && args[1].equalsIgnoreCase("region")) {
            return filterPrefix(List.of("cuboid", "sphere", "cylinder"), args[4]);
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("pin") || args[0].equalsIgnoreCase("pins"))
                && (args[1].equalsIgnoreCase("remove") || args[1].equalsIgnoreCase("tp") || args[1].equalsIgnoreCase("info") || args[1].equalsIgnoreCase("move"))) {
            List<String> ids = new ArrayList<>(plugin.getPinEngine().listLocationIds());
            ids.addAll(plugin.getPinEngine().listRegionIds());
            return filterPrefix(ids, args[2]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("convert")) {
            return filterPrefix(List.of("compile", "preview"), args[1]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("mobs") || args[0].equalsIgnoreCase("items") || args[0].equalsIgnoreCase("spawners"))) {
            return filterPrefix(List.of("browse", "edit"), args[1]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("items") && args[1].equalsIgnoreCase("edit")) {
            return filterPrefix(List.of("lore", "enchants", "stats", "components"), args[3]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("weapon") || args[0].equalsIgnoreCase("weapons"))) {
            return filterPrefix(List.of("list", "give"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("debug")) {
            return filterPrefix(List.of("registry", "perf", "compat", "last", "trace"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("debug") && args[1].equalsIgnoreCase("perf")) {
            return filterPrefix(List.of("on", "off", "reset", "skills"), args[2]);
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
