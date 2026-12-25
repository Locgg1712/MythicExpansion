package dev.mythicexpansion.core.integration;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.logging.Logger;

/**
 * Optional abstraction for WorldEdit / FastAsyncWorldEdit operations.
 * Degrades cleanly without loading WorldEdit classes when neither plugin is installed.
 */
public interface WorldEditBridge {

    boolean isAvailable();

    boolean isFawe();

    default void setSchedulerAdapter(dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter) {}

    boolean pasteSchematic(
            File schematicFile,
            Location targetLocation,
            int rotationDegrees,
            boolean ignoreAir,
            int maxBlocks,
            boolean allowAsync
    );

    int replaceBlocks(
            Location center,
            int radius,
            String fromMask,
            String toPattern,
            int maxBlocks,
            boolean allowAsync
    );

    default int replaceBlocksCuboid(
            Location center,
            int dx,
            int dy,
            int dz,
            String fromMask,
            String toPattern,
            int maxBlocks,
            boolean allowAsync
    ) {
        int maxR = Math.max(dx, Math.max(dy, dz));
        return replaceBlocks(center, maxR, fromMask, toPattern, maxBlocks, allowAsync);
    }

    static WorldEditBridge detect(Plugin ownerPlugin, Logger logger) {
        try {
            Plugin fawe = Bukkit.getPluginManager().getPlugin("FastAsyncWorldEdit");
            Plugin we = Bukkit.getPluginManager().getPlugin("WorldEdit");
            boolean hasFawe = fawe != null && fawe.isEnabled();
            boolean hasWe = we != null && we.isEnabled();
            if (hasFawe || hasWe) {
                Class.forName("com.sk89q.worldedit.WorldEdit");
                return new WorldEditApiBridge(ownerPlugin, logger, hasFawe);
            }
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("WorldEdit detected but API initialization failed; falling back to disabled bridge: " + ex.getMessage());
            }
        }
        return new NoOpWorldEditBridge();
    }

    final class NoOpWorldEditBridge implements WorldEditBridge {
        @Override public boolean isAvailable() { return false; }
        @Override public boolean isFawe() { return false; }
        @Override public boolean pasteSchematic(File f, Location l, int r, boolean i, int m, boolean a) { return false; }
        @Override public int replaceBlocks(Location c, int r, String fm, String tp, int m, boolean a) { return 0; }
    }
}
