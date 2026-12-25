package dev.mythicexpansion.core.integration;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.mask.BlockTypeMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockType;
import com.sk89q.worldedit.world.block.BlockTypes;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

/**
 * Isolated WorldEdit 7.x / FastAsyncWorldEdit API adapter.
 * This class is only loaded when WorldEdit or FAWE is installed on the server.
 */
final class WorldEditApiBridge implements WorldEditBridge {

    private final Plugin ownerPlugin;
    private final Logger logger;
    private final boolean fawe;
    private dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter = new dev.mythicexpansion.core.scheduler.SchedulerAdapter();

    WorldEditApiBridge(Plugin ownerPlugin, Logger logger, boolean fawe) {
        this.ownerPlugin = ownerPlugin;
        this.logger = logger;
        this.fawe = fawe;
    }

    @Override
    public void setSchedulerAdapter(dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean isFawe() {
        return fawe;
    }

    @Override
    public boolean pasteSchematic(
            File schematicFile,
            Location targetLocation,
            int rotationDegrees,
            boolean ignoreAir,
            int maxBlocks,
            boolean allowAsync
    ) {
        if (schematicFile == null || !schematicFile.isFile() || targetLocation == null || targetLocation.getWorld() == null) {
            return false;
        }
        ClipboardFormat format = ClipboardFormats.findByFile(schematicFile);
        if (format == null) {
            logger.warning("[WorldEdit] Unsupported schematic format: " + schematicFile.getName());
            return false;
        }

        Runnable loadAndPaste = () -> {
            Clipboard clipboard;
            try (ClipboardReader reader = format.getReader(new FileInputStream(schematicFile))) {
                clipboard = reader.read();
            } catch (Exception ex) {
                logger.warning("[WorldEdit] Failed to read schematic '" + schematicFile.getName() + "': " + ex.getMessage());
                return;
            }
            if (clipboard.getRegion().getVolume() > maxBlocks) {
                logger.warning("[WorldEdit] Schematic '" + schematicFile.getName()
                        + "' volume " + clipboard.getRegion().getVolume() + " exceeds maxBlocks=" + maxBlocks);
                return;
            }

            Runnable applyEdit = () -> {
                World weWorld = BukkitAdapter.adapt(targetLocation.getWorld());
                try (EditSession editSession = WorldEdit.getInstance().newEditSessionBuilder()
                        .world(weWorld)
                        .maxBlocks(maxBlocks)
                        .build()) {
                    ClipboardHolder holder = new ClipboardHolder(clipboard);
                    if (rotationDegrees != 0) {
                        holder.setTransform(new AffineTransform().rotateY(rotationDegrees));
                    }
                    Operation op = holder.createPaste(editSession)
                            .to(BlockVector3.at(
                                    targetLocation.getBlockX(),
                                    targetLocation.getBlockY(),
                                    targetLocation.getBlockZ()
                            ))
                            .ignoreAirBlocks(ignoreAir)
                            .build();
                    Operations.complete(op);
                } catch (Exception ex) {
                    logger.warning("[WorldEdit] Failed to paste schematic '" + schematicFile.getName() + "': " + ex.getMessage());
                }
            };

            if (fawe && allowAsync) {
                applyEdit.run();
            } else if (ownerPlugin != null) {
                schedulerAdapter.runAtLocation(ownerPlugin, targetLocation, applyEdit);
            } else {
                applyEdit.run();
            }
        };

        // Never read schematic files synchronously on the main server thread when plugin scheduler is available
        if (ownerPlugin != null) {
            schedulerAdapter.runAsync(ownerPlugin, loadAndPaste);
        } else {
            loadAndPaste.run();
        }
        return true;
    }

    @Override
    public int replaceBlocks(
            Location center,
            int radius,
            String fromMask,
            String toPattern,
            int maxBlocks,
            boolean allowAsync
    ) {
        return replaceBlocksCuboid(center, radius, radius, radius, fromMask, toPattern, maxBlocks, allowAsync);
    }

    @Override
    public int replaceBlocksCuboid(
            Location center,
            int dx,
            int dy,
            int dz,
            String fromMask,
            String toPattern,
            int maxBlocks,
            boolean allowAsync
    ) {
        if (center == null || center.getWorld() == null || toPattern == null || toPattern.isBlank()) {
            return 0;
        }
        BlockType targetType = parseBlockType(toPattern);
        if (targetType == null) {
            logger.warning("[WorldEdit] Unknown target block type: " + toPattern);
            return 0;
        }
        BlockState targetState = targetType.getDefaultState();

        BlockVector3 min = BlockVector3.at(
                center.getBlockX() - dx,
                Math.max(center.getWorld().getMinHeight(), center.getBlockY() - dy),
                center.getBlockZ() - dz
        );
        BlockVector3 max = BlockVector3.at(
                center.getBlockX() + dx,
                Math.min(center.getWorld().getMaxHeight() - 1, center.getBlockY() + dy),
                center.getBlockZ() + dz
        );
        World weWorld = BukkitAdapter.adapt(center.getWorld());
        CuboidRegion region = new CuboidRegion(weWorld, min, max);

        Runnable job = () -> {
            try (EditSession editSession = WorldEdit.getInstance().newEditSessionBuilder()
                    .world(weWorld)
                    .maxBlocks(maxBlocks)
                    .build()) {
                Mask mask = buildMask(editSession, fromMask);
                if (mask != null) {
                    editSession.replaceBlocks(region, mask, targetState);
                } else {
                    editSession.setBlocks(region, targetState);
                }
            } catch (Exception ex) {
                logger.warning("[WorldEdit] Block replace failed: " + ex.getMessage());
            }
        };

        if (fawe && allowAsync && ownerPlugin != null) {
            schedulerAdapter.runAsync(ownerPlugin, job);
        } else {
            job.run();
        }
        return (int) Math.min(Integer.MAX_VALUE, region.getVolume());
    }

    private static Mask buildMask(EditSession session, String fromMask) {
        if (fromMask == null || fromMask.isBlank() || fromMask.equals("*")) {
            return null;
        }
        String trimmed = fromMask.trim();
        boolean negate = trimmed.startsWith("!");
        if (negate) {
            trimmed = trimmed.substring(1).trim();
        }
        List<BlockType> types = new ArrayList<>();
        for (String token : trimmed.split(",")) {
            BlockType bt = parseBlockType(token);
            if (bt != null) {
                types.add(bt);
            }
        }
        if (types.isEmpty()) {
            return null;
        }
        Mask baseMask = new BlockTypeMask(session, types);
        return negate ? com.sk89q.worldedit.function.mask.Masks.negate(baseMask) : baseMask;
    }

    private static BlockType parseBlockType(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        if (!clean.contains(":")) {
            clean = "minecraft:" + clean;
        }
        return BlockTypes.get(clean);
    }
}
