package dev.mythicexpansion.modules.command;

import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.SkillMetadataImpl;
import io.lumine.mythic.core.skills.SkillTriggers;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.defaults.BukkitCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Dynamic CommandSkill registry replicating MythicMobs Premium {@code CommandSkillExecutor}
 * using Paper's public {@link CommandMap} API (no NMS, clean unregister on reload/disable).
 */
public final class CommandSkillEngine {

    private final Plugin plugin;
    private final MetaSkillParameterService skillService;
    private final VariableResolver variableResolver;
    private final Logger logger;
    private final LongSupplier clockMillis;

    private final Map<String, CommandSkillDefinition> definitions = new ConcurrentHashMap<>();
    private final Map<String, Map<UUID, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Set<String> registeredKeys = ConcurrentHashMap.newKeySet();

    public CommandSkillEngine(
            Plugin plugin,
            MetaSkillParameterService skillService,
            VariableResolver variableResolver,
            Logger logger
    ) {
        this(plugin, skillService, variableResolver, logger, System::currentTimeMillis);
    }

    public CommandSkillEngine(
            Plugin plugin,
            MetaSkillParameterService skillService,
            VariableResolver variableResolver,
            Logger logger,
            LongSupplier clockMillis
    ) {
        this.plugin = plugin;
        this.skillService = skillService;
        this.variableResolver = variableResolver;
        this.logger = logger;
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
    }

    public static CommandSkillDefinition parseCommandYaml(String id, YamlConfiguration yaml) {
        String cmdName = yaml.getString("command", yaml.getString("name", id));
        List<String> aliases = yaml.getStringList("aliases");
        String description = yaml.getString("description", "MythicExpansion CommandSkill");
        String usage = yaml.getString("usage", "/" + cmdName);
        String permission = yaml.getString("permission", "");
        String skill = yaml.getString("skill", "");
        long cooldownMillis;
        if (yaml.contains("cooldown-ms")) {
            cooldownMillis = Math.max(0L, yaml.getLong("cooldown-ms", 0L));
        } else {
            cooldownMillis = Math.max(0L, Math.round(yaml.getDouble("cooldown", 0.0) * 1000.0));
        }
        boolean playerOnly = yaml.getBoolean("player-only", yaml.getBoolean("playerOnly", true));
        List<String> tab = yaml.getStringList("tab-completions");
        List<String> paramNames = yaml.getStringList("params");
        return new CommandSkillDefinition(id, cmdName, aliases, description, usage,
                permission, skill, cooldownMillis, playerOnly, tab, paramNames);
    }

    /**
     * Pure testable helper mapping raw CLI args into {@code mx.param.*} entries.
     */
    public static Map<String, String> buildParameterMap(CommandSkillDefinition def, String[] args) {
        Map<String, String> params = new LinkedHashMap<>();
        String[] safeArgs = args == null ? new String[0] : args;
        params.put("args", String.join(" ", safeArgs));
        params.put("arg_count", String.valueOf(safeArgs.length));
        for (int i = 0; i < safeArgs.length; i++) {
            params.put("arg" + i, safeArgs[i]);
            if (def != null && i < def.paramNames().size()) {
                String pname = def.paramNames().get(i);
                if (pname != null && !pname.isBlank()) {
                    params.put(pname.trim(), safeArgs[i]);
                }
            }
        }
        return params;
    }

    /**
     * Checks and records cooldown for a command invocation. Returns remaining milliseconds ({@code 0} if allowed).
     */
    public long checkAndRecordCooldown(String commandId, UUID actorId, long cooldownMillis) {
        if (commandId == null || actorId == null || cooldownMillis <= 0L) {
            return 0L;
        }
        long now = clockMillis.getAsLong();
        String key = commandId.trim().toLowerCase(Locale.ROOT);
        Map<UUID, Long> perCmd = cooldowns.computeIfAbsent(key, k -> new ConcurrentHashMap<>());
        Long expires = perCmd.get(actorId);
        if (expires != null && expires > now) {
            return expires - now;
        }
        perCmd.put(actorId, now + cooldownMillis);
        return 0L;
    }

    public int loadFromDirectory(Path dir) {
        return loadFromDirectory(dir, false);
    }

    public int loadFromDirectory(Path dir, boolean createExample) {
        definitions.clear();
        if (dir == null) {
            return 0;
        }
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                if (createExample) {
                    writeStarterExample(dir.resolve("example_command.yml"));
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[CommandSkill] Could not create commands directory " + dir + ": " + ex.getMessage());
            }
            return 0;
        }

        int loaded = 0;
        try (Stream<Path> stream = Files.walk(dir)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".yml") || n.endsWith(".yaml");
                    })
                    .sorted()
                    .toList();
            for (Path file : files) {
                String base = file.getFileName().toString();
                int dot = base.lastIndexOf('.');
                String id = (dot > 0 ? base.substring(0, dot) : base).toLowerCase(Locale.ROOT);
                try {
                    YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
                    CommandSkillDefinition def = parseCommandYaml(id, yaml);
                    if (!def.skill().isBlank()) {
                        definitions.put(def.id(), def);
                        loaded++;
                    }
                } catch (Exception ex) {
                    if (logger != null) {
                        logger.warning("[CommandSkill] Failed to load " + file + ": " + ex.getMessage());
                    }
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[CommandSkill] Failed scanning commands directory " + dir + ": " + ex.getMessage());
            }
        }
        return loaded;
    }

    public void registerDefinition(CommandSkillDefinition def) {
        if (def != null) {
            definitions.put(def.id(), def);
        }
    }

    public int registerAllOnServer() {
        unregisterAll();
        if (plugin == null || plugin.getServer() == null) {
            return 0;
        }
        CommandMap map = Bukkit.getCommandMap();
        if (map == null) {
            return 0;
        }
        int count = 0;
        for (CommandSkillDefinition def : definitions.values()) {
            BukkitCommand cmd = new DynamicSkillCommand(def);
            String label = def.commandName();
            map.register("mythicexpansion", cmd);
            registeredKeys.add(label.toLowerCase(Locale.ROOT));
            registeredKeys.add("mythicexpansion:" + label.toLowerCase(Locale.ROOT));
            for (String alias : def.aliases()) {
                String lower = alias.trim().toLowerCase(Locale.ROOT);
                if (!lower.isEmpty()) {
                    registeredKeys.add(lower);
                    registeredKeys.add("mythicexpansion:" + lower);
                }
            }
            count++;
        }
        return count;
    }

    public void unregisterAll() {
        if (registeredKeys.isEmpty() || plugin == null || plugin.getServer() == null) {
            registeredKeys.clear();
            return;
        }
        try {
            CommandMap map = Bukkit.getCommandMap();
            Map<String, Command> known = map.getKnownCommands();
            Set<String> toRemove = new HashSet<>(registeredKeys);
            for (String key : toRemove) {
                Command existing = known.get(key);
                if (existing instanceof DynamicSkillCommand) {
                    existing.unregister(map);
                    known.remove(key);
                }
            }
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("[CommandSkill] Cleanup warning while unregistering commands: " + ex.getMessage());
            }
        } finally {
            registeredKeys.clear();
        }
    }

    public void clearAll() {
        unregisterAll();
        definitions.clear();
        cooldowns.clear();
    }

    public Optional<CommandSkillDefinition> getDefinition(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(definitions.get(id.trim().toLowerCase(Locale.ROOT)));
    }

    public Set<String> listIds() {
        return Collections.unmodifiableSet(new TreeSet<>(definitions.keySet()));
    }

    public int count() {
        return definitions.size();
    }

    public enum SenderMode {
        PLAYER,
        CONSOLE_ALLOWED,
        REJECTED_CONSOLE
    }

    /**
     * Pure testable helper determining how a command sender should be handled for a {@link CommandSkillDefinition}.
     */
    public static SenderMode resolveSenderMode(boolean isPlayer, boolean playerOnly) {
        if (isPlayer) {
            return SenderMode.PLAYER;
        }
        return playerOnly ? SenderMode.REJECTED_CONSOLE : SenderMode.CONSOLE_ALLOWED;
    }

    private final class DynamicSkillCommand extends BukkitCommand {
        private final CommandSkillDefinition def;

        DynamicSkillCommand(CommandSkillDefinition def) {
            super(def.commandName(), def.description(), def.usage(), new ArrayList<>(def.aliases()));
            this.def = def;
            if (!def.permission().isBlank()) {
                setPermission(def.permission());
            }
        }

        @Override
        public boolean execute(CommandSender sender, String commandLabel, String[] args) {
            if (!def.permission().isBlank() && !sender.hasPermission(def.permission())) {
                sender.sendMessage(Component.text("You lack permission: " + def.permission(), NamedTextColor.RED));
                return true;
            }
            SenderMode mode = resolveSenderMode(sender instanceof Player, def.playerOnly());
            if (mode == SenderMode.REJECTED_CONSOLE) {
                sender.sendMessage(Component.text("This command can only be executed by a player.", NamedTextColor.RED));
                return true;
            }
            if (sender instanceof Player player && def.cooldownMillis() > 0L) {
                long remaining = checkAndRecordCooldown(def.id(), player.getUniqueId(), def.cooldownMillis());
                if (remaining > 0L) {
                    double sec = remaining / 1000.0;
                    sender.sendMessage(Component.text(
                            String.format(Locale.ROOT, "Please wait %.1fs before using /%s again.", sec, def.commandName()),
                            NamedTextColor.YELLOW
                    ));
                    return true;
                }
            }
            if (skillService == null) {
                return true;
            }
            Map<String, String> params = buildParameterMap(def, args);
            params.put("command_name", def.commandName());

            org.bukkit.entity.Entity targetEntity = null;
            if (mode == SenderMode.PLAYER) {
                targetEntity = (Player) sender;
                params.put("sender_type", "PLAYER");
            } else {
                params.put("sender_type", "CONSOLE");
                if (args.length > 0 && !args[0].isBlank()) {
                    if ("@p".equalsIgnoreCase(args[0])) {
                        var it = Bukkit.getOnlinePlayers().iterator();
                        if (it.hasNext()) {
                            targetEntity = it.next();
                        }
                    } else {
                        targetEntity = Bukkit.getPlayerExact(args[0]);
                    }
                }
                if (targetEntity == null && sender instanceof org.bukkit.command.BlockCommandSender bcs) {
                    org.bukkit.Location blockLoc = bcs.getBlock().getLocation();
                    double bestDist = Double.MAX_VALUE;
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        if (online.getWorld().equals(blockLoc.getWorld())) {
                            double d = online.getLocation().distanceSquared(blockLoc);
                            if (d < bestDist) {
                                bestDist = d;
                                targetEntity = online;
                            }
                        }
                    }
                }
                if (targetEntity == null) {
                    sender.sendMessage(Component.text("Console execution requires an online player target in arg[0] (or @p).", NamedTextColor.RED));
                    return true;
                }
            }

            AbstractEntity absTarget = BukkitAdapter.adapt(targetEntity);
            try {
                var caster = MythicBukkit.inst().getSkillManager().getCaster(absTarget);
                SkillMetadata meta = new SkillMetadataImpl(
                        SkillTriggers.API,
                        caster,
                        absTarget,
                        absTarget.getLocation(),
                        List.of(absTarget),
                        List.of(absTarget.getLocation()),
                        1.0f
                );
                skillService.invokeSkill(def.skill(), meta, absTarget, absTarget.getLocation(), params, true, null);
            } catch (Throwable ex) {
                if (logger != null) {
                    logger.warning("[CommandSkill] Error invoking skill '" + def.skill() + "' for /" + def.commandName() + ": " + ex.getMessage());
                }
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
            if (args.length == 1 && !def.tabCompletions().isEmpty()) {
                String prefix = args[0].toLowerCase(Locale.ROOT);
                return def.tabCompletions().stream()
                        .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix))
                        .toList();
            }
            return List.of();
        }
    }

    private static void writeStarterExample(Path file) throws IOException {
        String sample = """
                # Example CommandSkill — binds /mxping to a MythicMobs skill.
                # Replace 'skill' with any valid MythicMobs skill name and run /mx cmdskill reload.
                command: mxping
                aliases: []
                description: "Sample MythicExpansion CommandSkill"
                usage: "/mxping [target]"
                permission: "mythicexpansion.use"
                skill: "MxExamplePingSkill"
                cooldown: 2.0
                player-only: true
                params:
                  - target
                tab-completions:
                  - self
                  - nearby
                """;
        Files.writeString(file, sample, StandardCharsets.UTF_8);
    }
}
