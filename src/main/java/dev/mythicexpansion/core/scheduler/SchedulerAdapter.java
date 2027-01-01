package dev.mythicexpansion.core.scheduler;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unified Paper / Folia scheduler abstraction. Automatically detects Folia runtime
 * ({@code io.papermc.paper.threadedregions.RegionizedServer}) and dispatches tasks through
 * {@code GlobalRegionScheduler}, {@code RegionScheduler}, {@code EntityScheduler}, or
 * {@code AsyncScheduler} when running on Folia, falling back cleanly to {@link org.bukkit.scheduler.BukkitScheduler}
 * on standard Paper.
 */
public final class SchedulerAdapter {

    @FunctionalInterface
    public interface CancellableTask {
        void cancel();

        CancellableTask NOOP = () -> {};
    }

    private final boolean folia;

    public SchedulerAdapter() {
        this(detectFolia());
    }

    public SchedulerAdapter(boolean folia) {
        this.folia = folia;
    }

    public static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public boolean isFolia() {
        return folia;
    }

    public void runGlobal(Plugin plugin, Runnable task) {
        if (plugin == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return;
        }
        if (folia) {
            Bukkit.getGlobalRegionScheduler().execute(plugin, task);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    public CancellableTask runGlobalRepeating(Plugin plugin, Runnable task, long delayTicks, long periodTicks) {
        if (plugin == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return CancellableTask.NOOP;
        }
        long delay = Math.max(1L, delayTicks);
        long period = Math.max(1L, periodTicks);
        if (folia) {
            var scheduled = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, st -> task.run(), delay, period);
            return scheduled::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTaskTimer(plugin, task, delay, period);
        return bt::cancel;
    }

    public CancellableTask runAtEntityRepeating(Plugin plugin, Entity entity, Runnable task, long delayTicks, long periodTicks) {
        return runAtEntityRepeating(plugin, entity, task, null, delayTicks, periodTicks);
    }

    public CancellableTask runAtEntityRepeating(Plugin plugin, Entity entity, Runnable task, Runnable onRetired, long delayTicks, long periodTicks) {
        if (plugin == null || entity == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return CancellableTask.NOOP;
        }
        long delay = Math.max(1L, delayTicks);
        long period = Math.max(1L, periodTicks);
        if (folia) {
            var scheduled = entity.getScheduler().runAtFixedRate(plugin, st -> task.run(), onRetired, delay, period);
            if (scheduled == null) {
                if (onRetired != null) {
                    onRetired.run();
                }
                return CancellableTask.NOOP;
            }
            return scheduled::cancel;
        }
        AtomicBoolean cancelled = new AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicReference<BukkitTask> ref = new java.util.concurrent.atomic.AtomicReference<>();
        BukkitTask bt = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (cancelled.get()) {
                BukkitTask cur = ref.get();
                if (cur != null) cur.cancel();
                return;
            }
            if (!entity.isValid() || entity.isDead()) {
                if (cancelled.compareAndSet(false, true)) {
                    BukkitTask cur = ref.get();
                    if (cur != null) cur.cancel();
                    if (onRetired != null) {
                        onRetired.run();
                    }
                }
                return;
            }
            task.run();
        }, delay, period);
        ref.set(bt);
        return () -> {
            cancelled.set(true);
            bt.cancel();
        };
    }

    public void runAtEntity(Plugin plugin, Entity entity, Runnable task) {
        if (plugin == null || entity == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return;
        }
        if (folia) {
            entity.getScheduler().execute(plugin, task, null, 1L);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    public void runAtLocation(Plugin plugin, Location location, Runnable task) {
        if (plugin == null || location == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return;
        }
        if (folia) {
            Bukkit.getRegionScheduler().execute(plugin, location, task);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    public void runAsync(Plugin plugin, Runnable task) {
        if (plugin == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return;
        }
        if (folia) {
            Bukkit.getAsyncScheduler().runNow(plugin, st -> task.run());
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
        }
    }

    public CancellableTask runAsyncDelayed(Plugin plugin, Runnable task, long delayMillis) {
        if (plugin == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return CancellableTask.NOOP;
        }
        long delay = Math.max(0L, delayMillis);
        if (folia) {
            var scheduled = Bukkit.getAsyncScheduler().runDelayed(plugin, st -> task.run(), delay, TimeUnit.MILLISECONDS);
            return scheduled::cancel;
        }
        long ticks = Math.max(1L, Math.round(delay / 50.0));
        BukkitTask bt = Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, task, ticks);
        return bt::cancel;
    }

    public CancellableTask runGlobalDelayed(Plugin plugin, Runnable task, long delayTicks) {
        if (plugin == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return CancellableTask.NOOP;
        }
        long delay = Math.max(1L, delayTicks);
        if (folia) {
            var scheduled = Bukkit.getGlobalRegionScheduler().runDelayed(plugin, st -> task.run(), delay);
            return scheduled::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTaskLater(plugin, task, delay);
        return bt::cancel;
    }

    public CancellableTask runAtEntityDelayed(Plugin plugin, Entity entity, Runnable task, long delayTicks) {
        if (plugin == null || entity == null || task == null || !plugin.isEnabled() || Bukkit.getServer() == null) {
            return CancellableTask.NOOP;
        }
        long delay = Math.max(1L, delayTicks);
        if (folia) {
            var scheduled = entity.getScheduler().runDelayed(plugin, st -> task.run(), null, delay);
            return scheduled != null ? scheduled::cancel : CancellableTask.NOOP;
        }
        AtomicBoolean cancelled = new AtomicBoolean(false);
        BukkitTask bt = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!cancelled.get() && entity.isValid() && !entity.isDead()) {
                task.run();
            }
        }, delay);
        return () -> {
            cancelled.set(true);
            bt.cancel();
        };
    }

    /**
     * Returns {@code true} when currently executing on the thread permitted to read/mutate world state
     * at {@code location} (always {@code true} in headless unit tests where {@link Bukkit#getServer()} is {@code null}).
     */
    public boolean isOnLocationThread(Location location) {
        if (Bukkit.getServer() == null) {
            return true;
        }
        try {
            if (folia) {
                if (location != null && location.getWorld() != null) {
                    return Bukkit.isOwnedByCurrentRegion(location);
                }
                return Bukkit.isGlobalTickThread();
            }
            return Bukkit.isPrimaryThread();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Returns {@code true} when currently executing on the thread permitted to read/mutate {@code entity}
     * (always {@code true} in headless unit tests where {@link Bukkit#getServer()} is {@code null}).
     */
    public boolean isOnEntityThread(Entity entity) {
        if (Bukkit.getServer() == null) {
            return true;
        }
        try {
            if (folia) {
                if (entity != null) {
                    return Bukkit.isOwnedByCurrentRegion(entity);
                }
                return Bukkit.isGlobalTickThread();
            }
            return Bukkit.isPrimaryThread();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Executes {@code task} synchronously on the owning thread for {@code location}. When already on
     * that thread, invokes {@code task} inline with zero scheduling overhead. When invoked from an
     * async thread (e.g. MythicMobs delayed skill scheduler), dispatches to the region/main thread
     * and awaits completion up to {@code 500ms}, returning {@code fallback} on timeout or error.
     */
    public <T> T callAtLocationSync(Plugin plugin, Location location, Callable<T> task, T fallback) {
        return callAtLocationSync(plugin, location, task, 500L, fallback);
    }

    public <T> T callAtLocationSync(Plugin plugin, Location location, Callable<T> task, long timeoutMillis, T fallback) {
        if (task == null) {
            return fallback;
        }
        if (isOnLocationThread(location)) {
            try {
                return task.call();
            } catch (Throwable ignored) {
                return fallback;
            }
        }
        Plugin effectivePlugin = plugin;
        if (effectivePlugin == null && Bukkit.getServer() != null) {
            try {
                effectivePlugin = Bukkit.getPluginManager().getPlugin("MythicExpansion");
            } catch (Throwable ignored) {
                effectivePlugin = null;
            }
        }
        if (effectivePlugin == null || !effectivePlugin.isEnabled() || Bukkit.getServer() == null) {
            return fallback;
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        Runnable runner = () -> {
            try {
                future.complete(task.call());
            } catch (Throwable ex) {
                future.completeExceptionally(ex);
            }
        };
        try {
            if (folia) {
                if (location != null && location.getWorld() != null) {
                    Bukkit.getRegionScheduler().execute(effectivePlugin, location, runner);
                } else {
                    Bukkit.getGlobalRegionScheduler().execute(effectivePlugin, runner);
                }
            } else {
                Bukkit.getScheduler().runTask(effectivePlugin, runner);
            }
            return future.get(Math.max(10L, timeoutMillis), TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    /**
     * Pure testable helper describing the scheduler mode label for diagnostics.
     */
    public String modeName() {
        return folia ? "FOLIA_REGIONIZED" : "PAPER_SINGLE_MAIN";
    }
}
