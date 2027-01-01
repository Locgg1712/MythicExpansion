package dev.mythicexpansion.modules.dialog;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Custom Bukkit event fired when a player clicks a button in a MythicExpansion dialog.
 */
public final class MxDialogClickEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String dialogId;
    private final String buttonId;
    private final Map<String, String> inputs;

    public MxDialogClickEvent(Player player, String dialogId, String buttonId, Map<String, String> inputs) {
        this.player = player;
        this.dialogId = dialogId == null ? "" : dialogId;
        this.buttonId = buttonId == null ? "" : buttonId;
        this.inputs = inputs == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
    }

    public Player getPlayer() { return player; }
    public String getDialogId() { return dialogId; }
    public String getButtonId() { return buttonId; }
    public Map<String, String> getInputs() { return inputs; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
