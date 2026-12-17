package dev.mythicexpansion.core.integration;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/**
 * Optional PlaceholderAPI bridge that degrades gracefully when PlaceholderAPI is not installed.
 */
public final class PlaceholderApiBridge {

    private final boolean available;

    public PlaceholderApiBridge() {
        boolean found = false;
        try {
            Plugin papi = Bukkit.getPluginManager() != null
                    ? Bukkit.getPluginManager().getPlugin("PlaceholderAPI")
                    : null;
            if (papi != null && papi.isEnabled()) {
                Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                found = true;
            }
        } catch (Throwable ignored) {
            found = false;
        }
        this.available = found;
    }

    public PlaceholderApiBridge(boolean available) {
        this.available = available;
    }

    public boolean isAvailable() {
        return available;
    }

    public String parse(OfflinePlayer player, String input) {
        if (!available || input == null || input.indexOf('%') < 0) {
            return input;
        }
        try {
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, input);
        } catch (Throwable ignored) {
            return input;
        }
    }
}
