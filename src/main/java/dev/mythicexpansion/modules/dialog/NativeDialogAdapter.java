package dev.mythicexpansion.modules.dialog;

import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.menu.CustomMenuEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Isolated Paper {@code 26.x} native Dialog API adapter.
 * Kept package-private so {@link DialogEngine} holds zero hard references to
 * {@code io.papermc.paper.dialog.*} and degrades cleanly to chat fallback if unavailable.
 */
final class NativeDialogAdapter {

    private NativeDialogAdapter() {}

    static void show(
            DialogEngine engine,
            Plugin plugin,
            SchedulerAdapter schedulerAdapter,
            DialogDefinition def,
            Player player,
            VariableContext ctx,
            SkillMetadata optionalMeta,
            BiConsumer<DialogDefinition.DialogButtonDef, Map<String, String>> onAction
    ) {
        Dialog dialog = buildNativeDialog(engine, plugin, schedulerAdapter, def, player, ctx, optionalMeta, onAction);
        player.showDialog(dialog);
    }

    private static Dialog buildNativeDialog(
            DialogEngine engine,
            Plugin plugin,
            SchedulerAdapter schedulerAdapter,
            DialogDefinition def,
            Player player,
            VariableContext ctx,
            SkillMetadata optionalMeta,
            BiConsumer<DialogDefinition.DialogButtonDef, Map<String, String>> onAction
    ) {
        Component titleComp = CustomMenuEngine.parseComponent(engine.resolveText(def.title(), ctx, player));
        List<DialogBody> bodies = new ArrayList<>();
        for (String line : def.bodyLines()) {
            bodies.add(DialogBody.plainMessage(CustomMenuEngine.parseComponent(engine.resolveText(line, ctx, player))));
        }
        for (DialogDefinition.DialogBodyItemDef itemDef : def.bodyItems()) {
            Material mat = Material.matchMaterial(itemDef.material());
            if (mat == null) mat = Material.STONE;
            ItemStack stack = new ItemStack(mat);
            var itemBuilder = DialogBody.item(stack)
                    .showDecorations(itemDef.showDecorations())
                    .showTooltip(itemDef.showTooltip())
                    .width(itemDef.width())
                    .height(itemDef.height());
            if (!itemDef.description().isBlank()) {
                itemBuilder.description(DialogBody.plainMessage(
                        CustomMenuEngine.parseComponent(engine.resolveText(itemDef.description(), ctx, player))
                ));
            }
            bodies.add(itemBuilder.build());
        }

        List<DialogInput> inputs = new ArrayList<>();
        for (DialogDefinition.DialogInputDef in : def.inputs()) {
            Component labelComp = CustomMenuEngine.parseComponent(engine.resolveText(in.label(), ctx, player));
            switch (in.kind()) {
                case "BOOLEAN", "BOOL" -> {
                    boolean initBool = Boolean.parseBoolean(in.initial());
                    inputs.add(DialogInput.bool(in.key(), labelComp).initial(initBool).build());
                }
                case "NUMBER_RANGE", "NUMBER", "RANGE", "SLIDER" -> {
                    float initVal = DialogEngine.parseFloat(in.initial(), in.min());
                    inputs.add(DialogInput.numberRange(in.key(), labelComp, in.min(), in.max())
                            .initial(Math.max(in.min(), Math.min(in.max(), initVal)))
                            .build());
                }
                case "SINGLE_OPTION", "OPTION", "DROPDOWN", "SELECT" -> {
                    List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
                    for (int i = 0; i < in.options().size(); i++) {
                        String optVal = in.options().get(i);
                        boolean isInitial = in.initial().isBlank() ? (i == 0) : optVal.equalsIgnoreCase(in.initial());
                        entries.add(SingleOptionDialogInput.OptionEntry.create(
                                optVal, CustomMenuEngine.parseComponent(engine.resolveText(optVal, ctx, player)), isInitial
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
            baseBuilder.externalTitle(CustomMenuEngine.parseComponent(engine.resolveText(def.externalTitle(), ctx, player)));
        }
        DialogBase base = baseBuilder.build();

        List<ActionButton> builtButtons = new ArrayList<>();
        for (DialogDefinition.DialogButtonDef btn : def.buttons()) {
            builtButtons.add(buildActionButton(engine, plugin, schedulerAdapter, btn, def, player, ctx, onAction));
        }

        ActionButton exitAction = def.exitButton() != null
                ? buildActionButton(engine, plugin, schedulerAdapter, def.exitButton(), def, player, ctx, onAction)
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
                    DialogDefinition sub = engine.getDialog(targetId.trim().toLowerCase(Locale.ROOT)).orElse(null);
                    String lbl = sub != null ? sub.title() : targetId;
                    DialogDefinition.DialogButtonDef linkBtn = new DialogDefinition.DialogButtonDef(
                            "open_" + targetId, lbl, "Open " + targetId, 150, "", List.of("mx dialog show " + targetId)
                    );
                    listBtns.add(buildActionButton(engine, plugin, schedulerAdapter, linkBtn, def, player, ctx, onAction));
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

    private static ActionButton buildActionButton(
            DialogEngine engine,
            Plugin plugin,
            SchedulerAdapter schedulerAdapter,
            DialogDefinition.DialogButtonDef btn,
            DialogDefinition def,
            Player player,
            VariableContext ctx,
            BiConsumer<DialogDefinition.DialogButtonDef, Map<String, String>> onAction
    ) {
        Component label = CustomMenuEngine.parseComponent(engine.resolveText(btn.label(), ctx, player));
        ActionButton.Builder builder = ActionButton.builder(label).width(btn.width());
        if (!btn.tooltip().isBlank()) {
            builder.tooltip(CustomMenuEngine.parseComponent(engine.resolveText(btn.tooltip(), ctx, player)));
        }

        boolean hasHandler = !btn.onClickSkill().isBlank() || !btn.commands().isEmpty() || !btn.nextDialog().isBlank() || Bukkit.getServer() != null;
        if (hasHandler) {
            ClickCallback.Options options = ClickCallback.Options.builder()
                    .uses(1)
                    .lifetime(Duration.ofMinutes(5))
                    .build();
            builder.action(DialogAction.customClick((view, audience) -> {
                Map<String, String> params = extractInputs(def, view);
                params.put("dialog_id", def.id());
                params.put("dialog_button", btn.id());
                Runnable task = () -> onAction.accept(btn, params);
                if (plugin != null && plugin.isEnabled() && Bukkit.getServer() != null) {
                    schedulerAdapter.runAtEntity(plugin, player, task);
                } else {
                    task.run();
                }
            }, options));
        }
        return builder.build();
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
}
