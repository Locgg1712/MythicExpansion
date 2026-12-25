package dev.mythicexpansion.modules.dialog;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Custom Bukkit event fired before MythicExpansion opens a native Paper 26.3 dialog for a player.
 */
public final class MxDialogOpenEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final DialogDefinition dialog;
    private boolean cancelled;

    public MxDialogOpenEvent(Player player, DialogDefinition dialog) {
        this.player = player;
        this.dialog = dialog;
    }

    public Player getPlayer() { return player; }
    public DialogDefinition getDialog() { return dialog; }
    public String getDialogId() { return dialog != null ? dialog.id() : ""; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
