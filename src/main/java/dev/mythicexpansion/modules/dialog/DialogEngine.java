package dev.mythicexpansion.modules.dialog;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.menu.CustomMenuEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Loads YAML dialog definitions and presents them using Paper/Minecraft 26.3's native Dialog API
 * ({@code mxDialog}, {@code /mx dialog show}), with graceful Adventure chat fallback if unavailable.
 */
public final class DialogEngine {

    private final Plugin plugin;
    private dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter = new dev.mythicexpansion.core.scheduler.SchedulerAdapter();

    public void setSchedulerAdapter(dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }
    private final VariableResolver variableResolver;
    private final MetaSkillParameterService skillService;
    private final Logger logger;
    private final Map<String, DialogDefinition> dialogs = new ConcurrentHashMap<>();

    public DialogEngine(
            Plugin plugin,
            VariableResolver variableResolver,
            MetaSkillParameterService skillService,
            Logger logger
    ) {
        this.plugin = plugin;
        this.variableResolver = variableResolver;
        this.skillService = skillService;
        this.logger = logger;
    }

    public static DialogDefinition parseDialogYaml(String id, YamlConfiguration yaml) {
        String effectiveId = yaml.getString("id", id);
        DialogDefinition.DialogKind kind = DialogDefinition.DialogKind.parse(yaml.getString("type", "NOTICE"));
        String title = yaml.getString("title", effectiveId);
        String externalTitle = yaml.getString("external-title", yaml.getString("externalTitle", ""));
        List<String> bodyLines = new ArrayList<>();
        if (yaml.isList("body")) {
            bodyLines.addAll(yaml.getStringList("body"));
        } else if (yaml.isString("body")) {
            bodyLines.add(yaml.getString("body", ""));
        }
        boolean canClose = yaml.getBoolean("can-close-with-escape", yaml.getBoolean("canCloseWithEscape", true));
        boolean pause = yaml.getBoolean("pause", false);
        int columns = yaml.getInt("columns", 2);

        List<DialogDefinition.DialogInputDef> inputs = new ArrayList<>();
        ConfigurationSection inputsSec = yaml.getConfigurationSection("inputs");
        if (inputsSec != null) {
            for (String key : inputsSec.getKeys(false)) {
                ConfigurationSection s = inputsSec.getConfigurationSection(key);
                if (s == null) continue;
                inputs.add(new DialogDefinition.DialogInputDef(
                        s.getString("key", key),
                        s.getString("type", s.getString("kind", "TEXT")),
                        s.getString("label", key),
                        s.getString("initial", ""),
                        (float) s.getDouble("min", 0.0),
                        (float) s.getDouble("max", 100.0),
                        s.getStringList("options"),
                        s.getInt("min-length", s.getInt("minLength", 0)),
                        s.getInt("max-length", s.getInt("maxLength", 0)),
                        s.getString("regex", s.getString("pattern", ""))
                ));
            }
        }

        List<DialogDefinition.DialogBodyItemDef> bodyItems = new ArrayList<>();
        ConfigurationSection bodyItemsSec = yaml.getConfigurationSection("body-items");
        if (bodyItemsSec == null) bodyItemsSec = yaml.getConfigurationSection("bodyItems");
        if (bodyItemsSec != null) {
            for (String key : bodyItemsSec.getKeys(false)) {
                ConfigurationSection s = bodyItemsSec.getConfigurationSection(key);
                if (s == null) continue;
                bodyItems.add(new DialogDefinition.DialogBodyItemDef(
                        s.getString("material", "STONE"),
                        s.getString("description", ""),
                        s.getBoolean("show-decorations", true),
                        s.getBoolean("show-tooltip", true),
                        s.getInt("width", 16),
                        s.getInt("height", 16)
                ));
            }
        }

        List<String> dialogListIds = yaml.getStringList("dialogs");
        if (dialogListIds.isEmpty()) dialogListIds = yaml.getStringList("dialog-list");

        List<DialogDefinition.DialogButtonDef> buttons = new ArrayList<>();
        ConfigurationSection btnSec = yaml.getConfigurationSection("buttons");
        if (btnSec != null) {
            for (String key : btnSec.getKeys(false)) {
                ConfigurationSection s = btnSec.getConfigurationSection(key);
                if (s == null) continue;
                buttons.add(parseButton(key, s));
            }
        }

        DialogDefinition.DialogButtonDef exitButton = null;
        ConfigurationSection exitSec = yaml.getConfigurationSection("exit-button");
        if (exitSec == null) {
            exitSec = yaml.getConfigurationSection("exitButton");
        }
        if (exitSec != null) {
            exitButton = parseButton("exit", exitSec);
        }

        return new DialogDefinition(effectiveId, kind, title, externalTitle, bodyLines,
                canClose, pause, columns, inputs, buttons, exitButton, bodyItems, dialogListIds);
    }

    private static DialogDefinition.DialogButtonDef parseButton(String id, ConfigurationSection s) {
        List<String> cmds = new ArrayList<>(s.getStringList("commands"));
        String single = s.getString("command", "");
        if (!single.isBlank() && cmds.isEmpty()) {
            cmds.add(single);
        }
        return new DialogDefinition.DialogButtonDef(
                id,
                s.getString("label", s.getString("name", id)),
                s.getString("tooltip", ""),
                s.getInt("width", 150),
                s.getString("on-click-skill", s.getString("onClickSkill", s.getString("skill", ""))),
                cmds,
                s.getString("next-dialog", s.getString("nextDialog", ""))
        );
    }

    public int loadFromDirectory(Path dir) {
        return loadFromDirectory(dir, false);
    }

    public int loadFromDirectory(Path dir, boolean createExample) {
        dialogs.clear();
        if (dir == null) {
            return 0;
        }
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                if (createExample) {
                    writeStarterExample(dir.resolve("example_dialog.yml"));
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[Dialog] Could not create dialogs directory " + dir + ": " + ex.getMessage());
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
                    DialogDefinition def = parseDialogYaml(id, yaml);
                    dialogs.put(def.id(), def);
                    loaded++;
                } catch (Exception ex) {
                    if (logger != null) {
                        logger.warning("[Dialog] Failed to load " + file + ": " + ex.getMessage());
                    }
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[Dialog] Failed scanning dialogs directory " + dir + ": " + ex.getMessage());
            }
        }
        return loaded;
    }

    public void registerDialog(DialogDefinition def) {
        if (def != null) {
            dialogs.put(def.id(), def);
        }
    }

    public Optional<DialogDefinition> getDialog(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(dialogs.get(id.trim().toLowerCase(Locale.ROOT)));
    }

    public Set<String> listDialogIds() {
        return Collections.unmodifiableSet(new TreeSet<>(dialogs.keySet()));
    }

    public void clear() {
        dialogs.clear();
    }

    public boolean showDialog(Player player, String dialogId, SkillMetadata optionalMeta) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        Optional<DialogDefinition> opt = getDialog(dialogId);
        if (opt.isEmpty()) {
            return false;
        }
        DialogDefinition def = opt.get();
        if (Bukkit.getServer() != null) {
            MxDialogOpenEvent openEvent = new MxDialogOpenEvent(player, def);
            Bukkit.getPluginManager().callEvent(openEvent);
            if (openEvent.isCancelled()) {
                return false;
            }
        }
        VariableContext ctx = buildContext(player, optionalMeta);

        try {
            Dialog dialog = buildNativeDialog(def, player, ctx, optionalMeta);
            player.showDialog(dialog);
            return true;
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("[Dialog] Native dialog failed for '" + def.id() + "', using chat fallback: " + ex.getMessage());
            }
            sendChatFallback(def, player, ctx);
            return true;
        }
    }

    private Dialog buildNativeDialog(DialogDefinition def, Player player, VariableContext ctx, SkillMetadata optionalMeta) {
        Component titleComp = CustomMenuEngine.parseComponent(resolveText(def.title(), ctx, player));
        List<DialogBody> bodies = new ArrayList<>();
        for (String line : def.bodyLines()) {
            bodies.add(DialogBody.plainMessage(CustomMenuEngine.parseComponent(resolveText(line, ctx, player))));
        }
        for (DialogDefinition.DialogBodyItemDef itemDef : def.bodyItems()) {
            org.bukkit.Material mat = org.bukkit.Material.matchMaterial(itemDef.material());
            if (mat == null) mat = org.bukkit.Material.STONE;
            org.bukkit.inventory.ItemStack stack = new org.bukkit.inventory.ItemStack(mat);
            var itemBuilder = DialogBody.item(stack)
                    .showDecorations(itemDef.showDecorations())
                    .showTooltip(itemDef.showTooltip())
                    .width(itemDef.width())
                    .height(itemDef.height());
            if (!itemDef.description().isBlank()) {
                itemBuilder.description(DialogBody.plainMessage(
                        CustomMenuEngine.parseComponent(resolveText(itemDef.description(), ctx, player))
                ));
            }
            bodies.add(itemBuilder.build());
        }

        List<DialogInput> inputs = new ArrayList<>();
        for (DialogDefinition.DialogInputDef in : def.inputs()) {
            Component labelComp = CustomMenuEngine.parseComponent(resolveText(in.label(), ctx, player));
            switch (in.kind()) {
                case "BOOLEAN", "BOOL" -> {
                    boolean initBool = Boolean.parseBoolean(in.initial());
                    inputs.add(DialogInput.bool(in.key(), labelComp).initial(initBool).build());
                }
                case "NUMBER_RANGE", "NUMBER", "RANGE", "SLIDER" -> {
                    float initVal = parseFloat(in.initial(), in.min());
                    inputs.add(DialogInput.numberRange(in.key(), labelComp, in.min(), in.max())
                            .initial(Math.max(in.min(), Math.min(in.max(), initVal)))
                            .build());
                }
                case "SINGLE_OPTION", "OPTION", "DROPDOWN", "SELECT" -> {
                    List<io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
                    for (int i = 0; i < in.options().size(); i++) {
                        String optVal = in.options().get(i);
                        boolean isInitial = in.initial().isBlank() ? (i == 0) : optVal.equalsIgnoreCase(in.initial());
                        entries.add(io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry.create(
                                optVal, CustomMenuEngine.parseComponent(resolveText(optVal, ctx, player)), isInitial
                        ));
                    }
                    if (!entries.isEmpty()) {
                        inputs.add(DialogInput.singleOption(in.key(), labelComp, entries).build());
                    }
                }
                default -> inputs.add(DialogInput.text(in.key(), labelComp).initial(in.initial()).build());
            }
        }

        DialogBase.Builder baseBuilder = DialogBase.builder(titleComp)
                .canCloseWithEscape(def.canCloseWithEscape())
                .pause(def.pause())
                .body(bodies)
                .inputs(inputs);
        if (!def.externalTitle().isBlank()) {
            baseBuilder.externalTitle(CustomMenuEngine.parseComponent(resolveText(def.externalTitle(), ctx, player)));
        }
        DialogBase base = baseBuilder.build();

        List<ActionButton> builtButtons = new ArrayList<>();
        for (DialogDefinition.DialogButtonDef btn : def.buttons()) {
            builtButtons.add(buildActionButton(btn, def, player, ctx, optionalMeta));
        }

        ActionButton exitAction = def.exitButton() != null
                ? buildActionButton(def.exitButton(), def, player, ctx, optionalMeta)
                : null;

        DialogType type = switch (def.kind()) {
            case CONFIRMATION -> {
                ActionButton yes = !builtButtons.isEmpty()
                        ? builtButtons.get(0)
                        : ActionButton.builder(CustomMenuEngine.parseComponent("<green>OK</green>")).build();
                ActionButton no = builtButtons.size() >= 2
                        ? builtButtons.get(1)
                        : (exitAction != null ? exitAction : ActionButton.builder(CustomMenuEngine.parseComponent("<red>Cancel</red>")).build());
                yield DialogType.confirmation(yes, no);
            }
            case SERVER_LINKS -> DialogType.serverLinks(exitAction, def.columns(), 150);
            case DIALOG_LIST -> {
                List<ActionButton> listBtns = new ArrayList<>(builtButtons);
                for (String targetId : def.dialogListIds()) {
                    DialogDefinition sub = dialogs.get(targetId.trim().toLowerCase(Locale.ROOT));
                    String lbl = sub != null ? sub.title() : targetId;
                    DialogDefinition.DialogButtonDef linkBtn = new DialogDefinition.DialogButtonDef(
                            "open_" + targetId, lbl, "Open " + targetId, 150, "", List.of("mx dialog show " + targetId)
                    );
                    listBtns.add(buildActionButton(linkBtn, def, player, ctx, optionalMeta));
                }
                if (listBtns.isEmpty()) {
                    listBtns.add(ActionButton.builder(CustomMenuEngine.parseComponent("<gray>Close</gray>")).build());
                }
                var multi = DialogType.multiAction(listBtns).columns(def.columns());
                if (exitAction != null) multi.exitAction(exitAction);
                yield multi.build();
            }
            case MULTI_ACTION -> {
                List<ActionButton> actionList = !builtButtons.isEmpty()
                        ? builtButtons
                        : List.of(ActionButton.builder(CustomMenuEngine.parseComponent("<gray>Close</gray>")).build());
                var multiBuilder = DialogType.multiAction(actionList).columns(def.columns());
                if (exitAction != null) {
                    multiBuilder.exitAction(exitAction);
                }
                yield multiBuilder.build();
            }
            case NOTICE -> builtButtons.isEmpty()
                    ? DialogType.notice()
                    : DialogType.notice(builtButtons.get(0));
        };

        return Dialog.create(factory -> factory.empty().base(base).type(type));
    }

    private ActionButton buildActionButton(
            DialogDefinition.DialogButtonDef btn,
            DialogDefinition def,
            Player player,
            VariableContext ctx,
            SkillMetadata optionalMeta
    ) {
        Component label = CustomMenuEngine.parseComponent(resolveText(btn.label(), ctx, player));
        ActionButton.Builder builder = ActionButton.builder(label).width(btn.width());
        if (!btn.tooltip().isBlank()) {
            builder.tooltip(CustomMenuEngine.parseComponent(resolveText(btn.tooltip(), ctx, player)));
        }

        boolean hasHandler = !btn.onClickSkill().isBlank() || !btn.commands().isEmpty() || Bukkit.getServer() != null;
        if (hasHandler) {
            ClickCallback.Options options = ClickCallback.Options.builder()
                    .uses(1)
                    .lifetime(Duration.ofMinutes(5))
                    .build();
            builder.action(DialogAction.customClick((view, audience) -> {
                Map<String, String> params = extractInputs(def, view);
                params.put("dialog_id", def.id());
                params.put("dialog_button", btn.id());
                Runnable task = () -> executeButtonAction(player, def.id(), btn, params, optionalMeta);
                if (plugin != null && plugin.isEnabled() && Bukkit.getServer() != null) {
                    schedulerAdapter.runAtEntity(plugin, player, task);
                } else {
                    task.run();
                }
            }, options));
        }
        return builder.build();
    }

    /**
     * Pure testable validator checking input constraints ({@code minLength}, {@code maxLength}, {@code regex}).
     * Returns an error message when invalid, or {@link Optional#empty()} when valid.
     */
    public static Optional<String> validateInput(DialogDefinition.DialogInputDef def, String value) {
        if (def == null) {
            return Optional.empty();
        }
        String v = value == null ? "" : value;
        if (def.minLength() > 0 && v.length() < def.minLength()) {
            return Optional.of("Field '" + def.label() + "' requires at least " + def.minLength() + " character(s).");
        }
        if (def.maxLength() > 0 && v.length() > def.maxLength()) {
            return Optional.of("Field '" + def.label() + "' must be at most " + def.maxLength() + " character(s).");
        }
        if (!def.regex().isBlank()) {
            try {
                if (!java.util.regex.Pattern.compile(def.regex()).matcher(v).matches()) {
                    return Optional.of("Field '" + def.label() + "' does not match required format.");
                }
            } catch (java.util.regex.PatternSyntaxException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private void executeButtonAction(
            Player player,
            String dialogId,
            DialogDefinition.DialogButtonDef btn,
            Map<String, String> params,
            SkillMetadata optionalMeta
    ) {
        if (!player.isOnline()) {
            return;
        }
        DialogDefinition def = getDialog(dialogId).orElse(null);
        if (def != null) {
            for (DialogDefinition.DialogInputDef inputDef : def.inputs()) {
                Optional<String> err = validateInput(inputDef, params.get(inputDef.key()));
                if (err.isPresent()) {
                    player.sendMessage(net.kyori.adventure.text.Component.text(
                            err.get(), net.kyori.adventure.text.format.NamedTextColor.RED
                    ));
                    return;
                }
            }
        }
        if (Bukkit.getServer() != null) {
            Bukkit.getPluginManager().callEvent(new MxDialogClickEvent(player, dialogId, btn.id(), params));
        }
        if (!btn.onClickSkill().isBlank() && skillService != null && optionalMeta != null) {
            AbstractEntity absPlayer = safeAdapt(player);
            skillService.invokeSkill(
                    btn.onClickSkill(),
                    optionalMeta,
                    absPlayer,
                    absPlayer != null ? absPlayer.getLocation() : null,
                    params,
                    true,
                    null
            );
        }
        VariableContext ctx = buildContext(player, optionalMeta);
        for (String rawCmd : btn.commands()) {
            String cmd = resolveText(rawCmd, ctx, player);
            for (Map.Entry<String, String> entry : params.entrySet()) {
                cmd = cmd.replace("<" + entry.getKey() + ">", entry.getValue());
            }
            if (cmd.toLowerCase(Locale.ROOT).startsWith("console:")) {
                String c = cmd.substring("console:".length()).trim();
                if (!c.isEmpty()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c);
            } else {
                String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
                if (!c.isEmpty()) player.performCommand(c);
            }
        }
        if (!btn.nextDialog().isBlank()) {
            showDialog(player, btn.nextDialog(), optionalMeta);
        }
    }

    private static Map<String, String> extractInputs(DialogDefinition def, DialogResponseView view) {
        Map<String, String> out = new LinkedHashMap<>();
        if (view == null) {
            return out;
        }
        for (DialogDefinition.DialogInputDef in : def.inputs()) {
            String paramKey = "dialog_" + in.key();
            switch (in.kind()) {
                case "BOOLEAN", "BOOL" -> {
                    Boolean b = view.getBoolean(in.key());
                    if (b != null) out.put(paramKey, String.valueOf(b));
                }
                case "NUMBER_RANGE", "NUMBER", "RANGE", "SLIDER" -> {
                    Float f = view.getFloat(in.key());
                    if (f != null) out.put(paramKey, String.valueOf(f));
                }
                default -> {
                    String s = view.getText(in.key());
                    if (s != null) out.put(paramKey, s);
                }
            }
        }
        return out;
    }

    private void sendChatFallback(DialogDefinition def, Player player, VariableContext ctx) {
        player.sendMessage(CustomMenuEngine.parseComponent(resolveText(def.title(), ctx, player)));
        for (String line : def.bodyLines()) {
            player.sendMessage(CustomMenuEngine.parseComponent(resolveText(line, ctx, player)));
        }
        if (!def.buttons().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (DialogDefinition.DialogButtonDef btn : def.buttons()) {
                if (!sb.isEmpty()) sb.append(" | ");
                sb.append('[').append(resolveText(btn.label(), ctx, player)).append(']');
            }
            player.sendMessage(CustomMenuEngine.parseComponent(sb.toString()));
        }
    }

    private VariableContext buildContext(Player player, SkillMetadata meta) {
        return MythicMobsContextBuilder.fromSkillMetadata(meta, safeAdapt(player));
    }

    private String resolveText(String raw, VariableContext ctx, Player player) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = raw.replace("<player>", player.getName())
                .replace("<player.name>", player.getName())
                .replace("<player.uuid>", player.getUniqueId().toString());
        return variableResolver != null ? variableResolver.resolveString(text, ctx) : text;
    }

    private static float parseFloat(String raw, float fallback) {
        try {
            return Float.parseFloat(raw.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static AbstractEntity safeAdapt(Player player) {
        try {
            return BukkitAdapter.adapt(player);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeStarterExample(Path file) throws IOException {
        String sample = """
                id: example_dialog
                type: CONFIRMATION
                title: "<gold>MythicExpansion Dialog</gold>"
                body:
                  - "<gray>Welcome, <player>! This is a native Minecraft 26.3 dialog.</gray>"
                  - "<gray>Edit files under plugins/MythicExpansion/dialogs/ and run /mx reload.</gray>"
                can-close-with-escape: true
                pause: false
                buttons:
                  confirm:
                    label: "<green>Accept</green>"
                    tooltip: "Accept this dialog"
                    width: 140
                    commands:
                      - "console:say <player> accepted example_dialog!"
                  cancel:
                    label: "<red>Decline</red>"
                    width: 140
                """;
        Files.writeString(file, sample, StandardCharsets.UTF_8);
    }
}
