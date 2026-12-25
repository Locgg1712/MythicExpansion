package dev.mythicexpansion.modules.cinematic;

import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Clean-room camera cinematic playback engine using Paper {@code SPECTATOR} mode interpolation
 * with guaranteed {@link GameMode} and {@link Location} restoration on completion, cancel, quit, death, or shutdown.
 */
public final class CinematicEngine implements Listener {

    private record ActivePlayback(
            UUID playerId,
            CameraPath path,
            Location returnLocation,
            GameMode returnGameMode,
            SchedulerAdapter.CancellableTask task
    ) {}

    private final Plugin plugin;
    private final Logger logger;
    private SchedulerAdapter schedulerAdapter;
    private dev.mythicexpansion.modules.skill.MetaSkillParameterService skillService;
    private final Map<String, CameraPath> paths = new ConcurrentHashMap<>();
    private final Map<UUID, ActivePlayback> activePlaybacks = new ConcurrentHashMap<>();

    public CinematicEngine(Plugin plugin, Logger logger) {
        this.plugin = plugin;
        this.logger = logger;
        this.schedulerAdapter = new SchedulerAdapter();
    }

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) {
            this.schedulerAdapter = schedulerAdapter;
        }
    }

    public void setSkillService(dev.mythicexpansion.modules.skill.MetaSkillParameterService skillService) {
        this.skillService = skillService;
    }

    /**
     * Parses a {@link CameraPath} from YAML configuration.
     */
    public static CameraPath parsePathYaml(String id, YamlConfiguration yaml) {
        String effectiveId = yaml.getString("id", id);
        String worldName = yaml.getString("world", "");
        boolean restoreLoc = yaml.getBoolean("restore-location", true);
        boolean restoreGm = yaml.getBoolean("restore-gamemode", true);

        List<CameraPoint> points = new ArrayList<>();
        List<Map<?, ?>> rawPoints = yaml.getMapList("points");
        for (Map<?, ?> map : rawPoints) {
            double x = toDouble(map.get("x"), 0.0);
            double y = toDouble(map.get("y"), 64.0);
            double z = toDouble(map.get("z"), 0.0);
            float yaw = (float) toDouble(map.get("yaw"), 0.0);
            float pitch = (float) toDouble(map.get("pitch"), 0.0);
            int duration = Math.max(1, (int) Math.round(toDouble(map.get("duration"), 40.0)));
            Easing easing = Easing.parse(map.get("easing") != null ? String.valueOf(map.get("easing")) : "LINEAR");
            String lookAt = map.get("look-at") != null ? String.valueOf(map.get("look-at"))
                    : (map.get("lookAt") != null ? String.valueOf(map.get("lookAt")) : "");
            String sound = map.get("sound") != null ? String.valueOf(map.get("sound")) : "";
            String title = map.get("title") != null ? String.valueOf(map.get("title")) : "";
            String subtitle = map.get("subtitle") != null ? String.valueOf(map.get("subtitle")) : "";
            String skill = map.get("skill") != null ? String.valueOf(map.get("skill")) : "";
            points.add(new CameraPoint(x, y, z, yaw, pitch, duration, easing, lookAt, sound, title, subtitle, skill));
        }

        ConfigurationSection sec = yaml.getConfigurationSection("points");
        if (points.isEmpty() && sec != null) {
            for (String key : sec.getKeys(false)) {
                ConfigurationSection p = sec.getConfigurationSection(key);
                if (p == null) continue;
                points.add(new CameraPoint(
                        p.getDouble("x", 0.0),
                        p.getDouble("y", 64.0),
                        p.getDouble("z", 0.0),
                        (float) p.getDouble("yaw", 0.0),
                        (float) p.getDouble("pitch", 0.0),
                        p.getInt("duration", p.getInt("ticks", 40)),
                        Easing.parse(p.getString("easing", "LINEAR")),
                        p.getString("look-at", p.getString("lookAt", "")),
                        p.getString("sound", ""),
                        p.getString("title", ""),
                        p.getString("subtitle", ""),
                        p.getString("skill", "")
                ));
            }
        }
        return new CameraPath(effectiveId, worldName, points, restoreLoc, restoreGm);
    }

    public int loadFromDirectory(Path dir, boolean createExample) {
        paths.clear();
        if (dir == null) {
            return 0;
        }
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                if (createExample) {
                    writeExample(dir.resolve("example_cinematic.yml"));
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[Cinematic] Could not create directory " + dir + ": " + ex.getMessage());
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
                    CameraPath path = parsePathYaml(id, YamlConfiguration.loadConfiguration(file.toFile()));
                    paths.put(path.id(), path);
                    loaded++;
                } catch (Exception ex) {
                    if (logger != null) {
                        logger.warning("[Cinematic] Failed to load " + file + ": " + ex.getMessage());
                    }
                }
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[Cinematic] Failed scanning " + dir + ": " + ex.getMessage());
            }
        }
        return loaded;
    }

    public void registerPath(CameraPath path) {
        if (path != null) {
            paths.put(path.id(), path);
        }
    }

    public Optional<CameraPath> getPath(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(paths.get(id.trim().toLowerCase(Locale.ROOT)));
    }

    public Set<String> listPathIds() {
        return Collections.unmodifiableSet(new TreeSet<>(paths.keySet()));
    }

    public boolean isPlaying(UUID playerId) {
        return playerId != null && activePlaybacks.containsKey(playerId);
    }

    public boolean play(Player player, String pathId) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        Optional<CameraPath> opt = getPath(pathId);
        if (opt.isEmpty() || opt.get().points().isEmpty()) {
            return false;
        }
        CameraPath path = opt.get();
        stop(player, true);

        World world = !path.worldName().isBlank() ? Bukkit.getWorld(path.worldName()) : player.getWorld();
        if (world == null) {
            return false;
        }

        Location returnLoc = player.getLocation().clone();
        GameMode returnGm = player.getGameMode();
        int totalTicks = Math.max(1, path.totalDurationTicks());
        int[] elapsed = {0};
        int[] lastSeg = {-1};

        player.setGameMode(GameMode.SPECTATOR);
        CameraPoint start = path.sampleAtTick(0);
        player.teleport(new Location(world, start.x(), start.y(), start.z(), start.yaw(), start.pitch()));
        triggerKeyframe(player, path.points().get(0));
        lastSeg[0] = 0;

        SchedulerAdapter.CancellableTask task = schedulerAdapter.runAtEntityRepeating(plugin, player, () -> {
            if (!player.isOnline()) {
                stop(player, false);
                return;
            }
            elapsed[0]++;
            if (elapsed[0] > totalTicks) {
                stop(player, true);
                return;
            }
            int segIdx = path.segmentIndexAtTick(elapsed[0]);
            if (segIdx != lastSeg[0] && segIdx < path.points().size()) {
                lastSeg[0] = segIdx;
                triggerKeyframe(player, path.points().get(segIdx));
            }
            CameraPoint pt = path.sampleAtTick(elapsed[0]);
            player.teleport(new Location(world, pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch()));
        }, 1L, 1L);

        activePlaybacks.put(player.getUniqueId(), new ActivePlayback(
                player.getUniqueId(), path, returnLoc, returnGm, task
        ));
        return true;
    }

    private void triggerKeyframe(Player player, CameraPoint point) {
        if (player == null || point == null) {
            return;
        }
        if (!point.sound().isBlank()) {
            try {
                String normalized = point.sound().toLowerCase(Locale.ROOT).replace('_', '.');
                player.playSound(player.getLocation(), normalized, 1.0f, 1.0f);
            } catch (Throwable ignored) {}
        }
        if (!point.title().isBlank() || !point.subtitle().isBlank()) {
            var titleComp = dev.mythicexpansion.modules.menu.CustomMenuEngine.parseComponent(point.title());
            var subComp = dev.mythicexpansion.modules.menu.CustomMenuEngine.parseComponent(point.subtitle());
            player.showTitle(net.kyori.adventure.title.Title.title(titleComp, subComp));
        }
        if (!point.skill().isBlank() && skillService != null) {
            try {
                var absPlayer = io.lumine.mythic.bukkit.BukkitAdapter.adapt(player);
                var caster = io.lumine.mythic.bukkit.MythicBukkit.inst().getSkillManager().getCaster(absPlayer);
                var meta = new io.lumine.mythic.core.skills.SkillMetadataImpl(
                        io.lumine.mythic.core.skills.SkillTriggers.API,
                        caster, absPlayer, absPlayer.getLocation(),
                        List.of(absPlayer), List.of(absPlayer.getLocation()), 1.0f
                );
                skillService.invokeSkill(point.skill(), meta, absPlayer, absPlayer.getLocation(), Map.of(), true, null);
            } catch (Throwable ignored) {}
        }
    }

    public boolean stop(Player player, boolean restore) {
        if (player == null) {
            return false;
        }
        ActivePlayback pb = activePlaybacks.remove(player.getUniqueId());
        if (pb == null) {
            return false;
        }
        pb.task().cancel();
        if (restore && player.isOnline()) {
            if (pb.path().restoreGameMode() && pb.returnGameMode() != null) {
                player.setGameMode(pb.returnGameMode());
            }
            if (pb.path().restoreLocation() && pb.returnLocation() != null && pb.returnLocation().getWorld() != null) {
                player.teleport(pb.returnLocation());
            }
        }
        return true;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        stop(event.getPlayer(), true);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        stop(event.getEntity(), true);
    }

    public int getActiveCount() {
        return activePlaybacks.size();
    }

    public void shutdown() {
        for (ActivePlayback pb : new ArrayList<>(activePlaybacks.values())) {
            pb.task().cancel();
            Player p = Bukkit.getServer() != null ? Bukkit.getPlayer(pb.playerId()) : null;
            if (p != null && p.isOnline()) {
                if (pb.path().restoreGameMode() && pb.returnGameMode() != null) {
                    p.setGameMode(pb.returnGameMode());
                }
                if (pb.path().restoreLocation() && pb.returnLocation() != null && pb.returnLocation().getWorld() != null) {
                    p.teleport(pb.returnLocation());
                }
            }
        }
        activePlaybacks.clear();
    }

    private static double toDouble(Object raw, double fallback) {
        if (raw instanceof Number n) {
            return n.doubleValue();
        }
        if (raw != null) {
            try {
                return Double.parseDouble(String.valueOf(raw).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static void writeExample(Path file) throws IOException {
        String sample = """
                id: example_cinematic
                world: world
                restore-location: true
                restore-gamemode: true
                points:
                  - x: 0.5
                    y: 72.0
                    z: -10.5
                    yaw: 0.0
                    pitch: 15.0
                    duration: 40
                    easing: EASE_IN_OUT
                  - x: 10.5
                    y: 76.0
                    z: 0.5
                    yaw: 90.0
                    pitch: 20.0
                    duration: 40
                    easing: EASE_OUT
                  - x: 0.5
                    y: 70.0
                    z: 10.5
                    yaw: 180.0
                    pitch: 10.0
                    duration: 20
                    easing: LINEAR
                """;
        Files.writeString(file, sample, StandardCharsets.UTF_8);
    }
}
