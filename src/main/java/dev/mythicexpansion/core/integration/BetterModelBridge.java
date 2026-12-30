package dev.mythicexpansion.core.integration;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import dev.mythicexpansion.core.compat.SafeParticleSpawner;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

/**
 * Optional runtime bridge to BetterModel (2.x / 3.x) using cached reflection.
 * Keeps BetterModel off the compile classpath and degrades gracefully to amethyst/arcane particles
 * when BetterModel is not installed or a requested model ID is missing.
 */
public final class BetterModelBridge {

    public record VfxRequest(
            String modelId,
            String animation,
            Location location,
            Entity followEntity,
            int durationTicks,
            float scale,
            boolean glow,
            int glowColorRgb,
            double offsetY,
            float yawOffset,
            boolean usePitch,
            String fallbackParticle,
            double forwardOffset,
            double sideOffset,
            Player viewer,
            boolean viewerOnly,
            boolean faceViewer
    ) {
        public VfxRequest(
                String modelId,
                String animation,
                Location location,
                Entity followEntity,
                int durationTicks,
                float scale,
                boolean glow,
                int glowColorRgb,
                double offsetY,
                float yawOffset,
                boolean usePitch,
                String fallbackParticle
        ) {
            this(modelId, animation, location, followEntity, durationTicks, scale, glow, glowColorRgb,
                    offsetY, yawOffset, usePitch, fallbackParticle, 0.0, 0.0, null, false, false);
        }
    }

    public interface VfxHandle {
        boolean isUsingBetterModel();
        default void onClose(Runnable listener) {}
        default void move(Location location) {}
        default void animate(String clip) {}
        void close();
    }

    private static final double DEFAULT_VIEW_DISTANCE_SQ = 64.0 * 64.0;

    private final Plugin plugin;
    private final Logger logger;
    private final boolean available;
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    // Cached reflection handles
    private final Method modelOrNullMethod;
    private final Method adaptLocationMethod;
    private final Method adaptPlayerMethod;
    private final Method rendererCreateMethod;
    private final Method scalerEntityMethod;
    private final Method scalerMultiplyMethod;
    private final Method trackerScalerMethod;
    private final Method trackerSpawnPlayerMethod;
    private final Method trackerAnimateMethod;
    private final Method trackerLocationMethod;
    private final Method trackerCloseMethod;
    private final Method trackerUpdateActionMethod;
    private final Method actionGlowMethod;
    private final Method actionGlowColorMethod;

    private record Slot(UUID owner, String name) {}
    private final ConcurrentHashMap<Slot, VfxHandle> slots = new ConcurrentHashMap<>();

    public void playInSlot(UUID owner, String name, VfxRequest request) {
        Slot slot = new Slot(owner, name);
        VfxHandle next = spawnVfx(request);
        VfxHandle previous = next.isUsingBetterModel() ? slots.put(slot, next) : slots.remove(slot);
        if (previous != null) previous.close();
        next.onClose(() -> slots.remove(slot, next));
    }

    public void animateSlot(UUID owner, String name, String animation) {
        VfxHandle handle = slots.get(new Slot(owner, name));
        if (handle != null) handle.animate(animation);
    }

    public void closeSlot(UUID owner, String name) {
        VfxHandle handle = slots.remove(new Slot(owner, name));
        if (handle != null) handle.close();
    }

    public void closeSlots(UUID owner) {
        slots.forEach((slot, handle) -> {
            if (slot.owner().equals(owner) && slots.remove(slot, handle)) handle.close();
        });
    }

    private final Set<ActiveTracker> activeTrackers = ConcurrentHashMap.newKeySet();

    private BetterModelBridge(
            Plugin plugin,
            Logger logger,
            boolean available,
            Method modelOrNullMethod,
            Method adaptLocationMethod,
            Method adaptPlayerMethod,
            Method rendererCreateMethod,
            Method scalerEntityMethod,
            Method scalerMultiplyMethod,
            Method trackerScalerMethod,
            Method trackerSpawnPlayerMethod,
            Method trackerAnimateMethod,
            Method trackerLocationMethod,
            Method trackerCloseMethod,
            Method trackerUpdateActionMethod,
            Method actionGlowMethod,
            Method actionGlowColorMethod
    ) {
        this.plugin = plugin;
        this.logger = logger;
        this.available = available;
        this.modelOrNullMethod = modelOrNullMethod;
        this.adaptLocationMethod = adaptLocationMethod;
        this.adaptPlayerMethod = adaptPlayerMethod;
        this.rendererCreateMethod = rendererCreateMethod;
        this.scalerEntityMethod = scalerEntityMethod;
        this.scalerMultiplyMethod = scalerMultiplyMethod;
        this.trackerScalerMethod = trackerScalerMethod;
        this.trackerSpawnPlayerMethod = trackerSpawnPlayerMethod;
        this.trackerAnimateMethod = trackerAnimateMethod;
        this.trackerLocationMethod = trackerLocationMethod;
        this.trackerCloseMethod = trackerCloseMethod;
        this.trackerUpdateActionMethod = trackerUpdateActionMethod;
        this.actionGlowMethod = actionGlowMethod;
        this.actionGlowColorMethod = actionGlowColorMethod;
    }

    public static BetterModelBridge disabled(Logger logger) {
        return new BetterModelBridge(
                null, logger, false,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null
        );
    }

    public static BetterModelBridge detect(Plugin ownerPlugin, Logger logger) {
        try {
            Plugin bm = Bukkit.getPluginManager().getPlugin("BetterModel");
            if (bm == null || !bm.isEnabled()) {
                return disabled(logger);
            }
            Class<?> betterModelClass = Class.forName("kr.toxicity.model.api.BetterModel");
            Class<?> adapterClass = Class.forName("kr.toxicity.model.api.bukkit.platform.BukkitAdapter");
            Class<?> platformLocClass = Class.forName("kr.toxicity.model.api.platform.PlatformLocation");
            Class<?> platformPlayerClass = Class.forName("kr.toxicity.model.api.platform.PlatformPlayer");
            Class<?> rendererClass = Class.forName("kr.toxicity.model.api.data.renderer.ModelRenderer");
            Class<?> trackerClass = Class.forName("kr.toxicity.model.api.tracker.Tracker");
            Class<?> dummyTrackerClass = Class.forName("kr.toxicity.model.api.tracker.DummyTracker");
            Class<?> scalerClass = Class.forName("kr.toxicity.model.api.tracker.ModelScaler");
            Class<?> actionClass = Class.forName("kr.toxicity.model.api.tracker.TrackerUpdateAction");

            Method modelOrNull = betterModelClass.getMethod("modelOrNull", String.class);
            Method adaptLoc = adapterClass.getMethod("adapt", Location.class);
            Method adaptPlayer = adapterClass.getMethod("adapt", Player.class);
            Method create = rendererClass.getMethod("create", platformLocClass);
            Method scalerEntity = scalerClass.getMethod("entity");
            Method scalerMultiply = scalerClass.getMethod("multiply", float.class);
            Method trackerScaler = trackerClass.getMethod("scaler", scalerClass);
            Method trackerSpawn = dummyTrackerClass.getMethod("spawn", platformPlayerClass);
            Method trackerAnimate = trackerClass.getMethod("animate", String.class);
            Method trackerLocation = dummyTrackerClass.getMethod("location", platformLocClass);
            Method trackerClose = trackerClass.getMethod("close");
            Method trackerUpdate = findOptionalMethod(trackerClass, "update", actionClass);
            Method actionGlow = findOptionalMethod(actionClass, "glow", boolean.class);
            Method actionGlowColor = findOptionalMethod(actionClass, "glowColor", int.class);

            if (logger != null) {
                logger.info("Detected BetterModel runtime API; 3D DummyTracker VFX enabled.");
            }
            return new BetterModelBridge(
                    ownerPlugin, logger, true,
                    modelOrNull, adaptLoc, adaptPlayer, create,
                    scalerEntity, scalerMultiply, trackerScaler,
                    trackerSpawn, trackerAnimate, trackerLocation, trackerClose,
                    trackerUpdate, actionGlow, actionGlowColor
            );
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("BetterModel plugin detected but API reflection failed; using particle fallback: " + ex.getMessage());
            }
            return disabled(logger);
        }
    }

    private static Method findOptionalMethod(Class<?> type, String name, Class<?>... params) {
        try {
            return type.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public int getActiveTrackerCount() {
        return activeTrackers.size();
    }

    public VfxHandle spawnVfx(VfxRequest request) {
        Objects.requireNonNull(request, "request");
        Location baseLoc = resolveBaseLocation(request);
        if (baseLoc == null || baseLoc.getWorld() == null) {
            return new NoOpHandle();
        }

        if (!available || request.modelId() == null || request.modelId().isBlank()) {
            spawnFallbackParticles(baseLoc, request);
            return new NoOpHandle();
        }

        try {
            Object renderer = modelOrNullMethod.invoke(null, request.modelId());
            if (renderer == null) {
                spawnFallbackParticles(baseLoc, request);
                return new NoOpHandle();
            }

            Object platformLoc = adaptLocationMethod.invoke(null, baseLoc);
            Object tracker = rendererCreateMethod.invoke(renderer, platformLoc);

            // Apply scale
            if (Math.abs(request.scale() - 1.0f) > 1e-3f) {
                Object baseScaler = scalerEntityMethod.invoke(null);
                Object scaled = scalerMultiplyMethod.invoke(baseScaler, request.scale());
                trackerScalerMethod.invoke(tracker, scaled);
            }

            // Apply optional glow / glow color
            if (trackerUpdateActionMethod != null && request.glow()) {
                if (actionGlowMethod != null) {
                    Object glowAction = actionGlowMethod.invoke(null, true);
                    trackerUpdateActionMethod.invoke(tracker, glowAction);
                }
                if (actionGlowColorMethod != null && request.glowColorRgb() >= 0) {
                    Object colorAction = actionGlowColorMethod.invoke(null, request.glowColorRgb());
                    trackerUpdateActionMethod.invoke(tracker, colorAction);
                }
            }

            // Spawn for viewer only (caster-private VFX) or nearby players
            World world = baseLoc.getWorld();
            if (request.viewerOnly()) {
                Player viewer = request.viewer();
                if (viewer != null && viewer.isOnline()
                        && world.equals(viewer.getWorld())
                        && viewer.getLocation().distanceSquared(baseLoc) <= DEFAULT_VIEW_DISTANCE_SQ) {
                    Object pPlayer = adaptPlayerMethod.invoke(null, viewer);
                    trackerSpawnPlayerMethod.invoke(tracker, pPlayer);
                }
            } else {
                for (Player player : world.getPlayers()) {
                    if (player.getLocation().distanceSquared(baseLoc) <= DEFAULT_VIEW_DISTANCE_SQ) {
                        Object pPlayer = adaptPlayerMethod.invoke(null, player);
                        trackerSpawnPlayerMethod.invoke(tracker, pPlayer);
                    }
                }
            }

            // Play animation clip if provided
            if (request.animation() != null && !request.animation().isBlank()) {
                trackerAnimateMethod.invoke(tracker, request.animation());
            }

            ActiveTracker handle = new ActiveTracker(tracker, request);
            activeTrackers.add(handle);

            if (plugin != null && plugin.isEnabled()) {
                if (request.followEntity() != null) {
                    SchedulerAdapter.CancellableTask followTask = schedulerAdapter.runAtEntityRepeating(plugin, request.followEntity(), () -> {
                        if (handle.closed) {
                            return;
                        }
                        Entity e = request.followEntity();
                        if (e == null || !e.isValid() || e.isDead()) {
                            handle.close();
                            return;
                        }
                        Location next = resolveBaseLocation(request);
                        handle.move(next);
                    }, handle::close, 1L, 1L);
                    handle.followTask = followTask;
                }

                int duration = Math.max(1, request.durationTicks());
                handle.expireTask = schedulerAdapter.runGlobalDelayed(plugin, handle::close, duration);
            }
            return handle;
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("BetterModel VFX spawn failed for '" + request.modelId() + "': " + ex.getMessage());
            }
            spawnFallbackParticles(baseLoc, request);
            return new NoOpHandle();
        }
    }

    public void shutdown() {
        for (ActiveTracker tracker : activeTrackers.toArray(new ActiveTracker[0])) {
            tracker.close();
        }
        activeTrackers.clear();
    }

    public static Location resolveBaseLocation(VfxRequest request) {
        Location loc = request.followEntity() != null ? request.followEntity().getLocation() : request.location();
        if (loc == null) {
            return null;
        }
        Location copy = loc.clone();
        if (Math.abs(request.forwardOffset()) > 1e-6 || Math.abs(request.sideOffset()) > 1e-6) {
            org.bukkit.util.Vector delta = dev.mythicexpansion.modules.weapon.MxDashMechanic.computeVelocity(
                    copy.getYaw(), 0.0, request.forwardOffset(), 0.0, request.sideOffset(), 64.0, false
            );
            copy.add(delta);
        }
        copy.add(0.0, request.offsetY(), 0.0);
        if (request.faceViewer() && request.viewer() != null && request.viewer().isValid()) {
            Location vLoc = request.viewer().getLocation();
            if (vLoc != null && (copy.getWorld() == null || vLoc.getWorld() == null || copy.getWorld().equals(vLoc.getWorld()))) {
                double dx = vLoc.getX() - copy.getX();
                double dz = vLoc.getZ() - copy.getZ();
                if (dx * dx + dz * dz > 1e-6) {
                    float yawToViewer = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    copy.setYaw(yawToViewer + request.yawOffset());
                } else {
                    copy.setYaw(copy.getYaw() + request.yawOffset());
                }
            } else {
                copy.setYaw(copy.getYaw() + request.yawOffset());
            }
        } else {
            copy.setYaw(copy.getYaw() + request.yawOffset());
        }
        if (!request.usePitch()) {
            copy.setPitch(0.0f);
        }
        return copy;
    }

    public static void spawnFallbackParticles(Location loc, VfxRequest request) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        int count = Math.max(6, Math.min(48, (int) (10 * request.scale())));
        double spread = Math.max(0.25, 0.55 * request.scale());
        try {
            Particle particle = Particle.valueOf(
                    (request.fallbackParticle() == null || request.fallbackParticle().isBlank())
                            ? "DRAGON_BREATH"
                            : request.fallbackParticle().trim().toUpperCase()
            );
            SafeParticleSpawner.spawn(world, particle, loc, count, spread, spread * 0.6, spread, 0.02);
        } catch (Throwable ignored) {
            try {
                Color c = request.glowColorRgb() >= 0
                        ? Color.fromRGB(request.glowColorRgb() & 0xFFFFFF)
                        : Color.fromRGB(0xB967FF);
                SafeParticleSpawner.spawn(world, Particle.DUST, loc, count, spread, spread * 0.6, spread, 0.0,
                        new Particle.DustOptions(c, Math.max(0.8f, Math.min(2.5f, request.scale()))));
            } catch (Throwable ignoredAgain) {
                // Safe no-op in mocked or headless environments
            }
        }
    }

    public static int parseHexRgb(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        try {
            return Integer.parseInt(s, 16) & 0xFFFFFF;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public Optional<Location> resolveBoneLocation(VfxHandle handle, String boneName) {
        if (!(handle instanceof ActiveTracker active) || active.closed || boneName == null || boneName.isBlank()) {
            return Optional.empty();
        }
        try {
            Method boneMethod = findOptionalMethod(active.tracker.getClass(), "bone", String.class);
            if (boneMethod == null) {
                return Optional.empty();
            }
            Object bone = boneMethod.invoke(active.tracker, boneName.trim());
            if (bone == null) {
                return Optional.empty();
            }
            Method hitBoxPos = findOptionalMethod(bone.getClass(), "hitBoxPosition");
            if (hitBoxPos != null) {
                Object pos = hitBoxPos.invoke(bone);
                if (pos instanceof Location loc) {
                    return Optional.of(loc.clone());
                }
            }
            Method worldPos = findOptionalMethod(bone.getClass(), "worldPosition");
            if (worldPos != null) {
                Object pos = worldPos.invoke(bone);
                if (pos instanceof Location loc) {
                    return Optional.of(loc.clone());
                }
            }
        } catch (Throwable ignored) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private final class ActiveTracker implements VfxHandle {
        private final Object tracker;
        private final List<Runnable> closeListeners = new CopyOnWriteArrayList<>();
        private volatile boolean closed;
        private SchedulerAdapter.CancellableTask followTask;
        private SchedulerAdapter.CancellableTask expireTask;

        private ActiveTracker(Object tracker, VfxRequest request) {
            this.tracker = tracker;
        }

        @Override
        public boolean isUsingBetterModel() {
            return true;
        }

        @Override
        public void move(Location location) {
            if (closed || location == null) return;
            try {
                trackerLocationMethod.invoke(tracker, adaptLocationMethod.invoke(null, location));
            } catch (ReflectiveOperationException ex) {
                close();
            }
        }

        @Override
        public void animate(String clip) {
            if (closed || clip == null || clip.isBlank()) return;
            try {
                trackerAnimateMethod.invoke(tracker, clip);
            } catch (ReflectiveOperationException ex) {
                if (logger != null) logger.fine("Animation failed: " + clip + " " + ex.getMessage());
            }
        }

        @Override
        public void onClose(Runnable listener) {
            if (listener == null) {
                return;
            }
            if (closed) {
                try {
                    listener.run();
                } catch (Throwable ignored) {}
                return;
            }
            closeListeners.add(listener);
            if (closed && closeListeners.remove(listener)) {
                try {
                    listener.run();
                } catch (Throwable ignored) {}
            }
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            activeTrackers.remove(this);
            if (followTask != null) {
                followTask.cancel();
                followTask = null;
            }
            if (expireTask != null) {
                expireTask.cancel();
                expireTask = null;
            }
            for (Runnable listener : List.copyOf(closeListeners)) {
                try {
                    listener.run();
                } catch (Throwable ignored) {}
            }
            closeListeners.clear();
            try {
                trackerCloseMethod.invoke(tracker);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class NoOpHandle implements VfxHandle {
        @Override
        public boolean isUsingBetterModel() {
            return false;
        }

        @Override
        public void close() {}
    }
}
