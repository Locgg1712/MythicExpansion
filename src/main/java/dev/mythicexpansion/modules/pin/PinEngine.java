package dev.mythicexpansion.modules.pin;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

/**
 * Persistent registry for global pinned locations/regions backed by {@code pins.yml},
 * plus transient owner-scoped, TTL-aware PINs for player combat skills.
 */
public final class PinEngine {

    private record ScopedPinKey(UUID ownerId, String pinId) {}

    private final Logger logger;
    private final LongSupplier clockMillis;
    private Path storageFile;
    private final Map<String, PinDefinition.PinLocation> locations = new ConcurrentHashMap<>();
    private final Map<ScopedPinKey, PinDefinition.PinLocation> scopedLocations = new ConcurrentHashMap<>();
    private final Map<String, PinDefinition.PinRegion> regions = new ConcurrentHashMap<>();

    public PinEngine(Logger logger) {
        this(logger, System::currentTimeMillis);
    }

    public PinEngine(Logger logger, LongSupplier clockMillis) {
        this.logger = logger;
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
    }

    public int load(Path file) {
        this.storageFile = file;
        locations.clear();
        regions.clear();
        if (file == null || !Files.isRegularFile(file)) {
            return 0;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
        int count = 0;

        ConfigurationSection locSec = yaml.getConfigurationSection("locations");
        if (locSec != null) {
            for (String key : locSec.getKeys(false)) {
                ConfigurationSection s = locSec.getConfigurationSection(key);
                if (s == null) continue;
                PinDefinition.PinLocation pin = new PinDefinition.PinLocation(
                        key,
                        s.getString("world", "world"),
                        s.getDouble("x", 0.0),
                        s.getDouble("y", 64.0),
                        s.getDouble("z", 0.0)
                );
                locations.put(pin.id(), pin);
                count++;
            }
        }

        ConfigurationSection regSec = yaml.getConfigurationSection("regions");
        if (regSec != null) {
            for (String key : regSec.getKeys(false)) {
                ConfigurationSection s = regSec.getConfigurationSection(key);
                if (s == null) continue;
                PinDefinition.PinRegion region = new PinDefinition.PinRegion(
                        key,
                        s.getString("world", "world"),
                        s.getDouble("minX", 0.0),
                        s.getDouble("minY", 0.0),
                        s.getDouble("minZ", 0.0),
                        s.getDouble("maxX", 0.0),
                        s.getDouble("maxY", 0.0),
                        s.getDouble("maxZ", 0.0),
                        PinDefinition.PinShape.parse(s.getString("shape", "CUBOID"))
                );
                regions.put(region.id(), region);
                count++;
            }
        }
        return count;
    }

    public void save() {
        if (storageFile == null) {
            return;
        }
        try {
            if (storageFile.getParent() != null) {
                Files.createDirectories(storageFile.getParent());
            }
            YamlConfiguration yaml = new YamlConfiguration();
            for (PinDefinition.PinLocation loc : locations.values()) {
                String p = "locations." + loc.id() + ".";
                yaml.set(p + "world", loc.worldName());
                yaml.set(p + "x", loc.x());
                yaml.set(p + "y", loc.y());
                yaml.set(p + "z", loc.z());
            }
            for (PinDefinition.PinRegion reg : regions.values()) {
                String p = "regions." + reg.id() + ".";
                yaml.set(p + "world", reg.worldName());
                yaml.set(p + "shape", reg.shape().name());
                yaml.set(p + "minX", reg.minX());
                yaml.set(p + "minY", reg.minY());
                yaml.set(p + "minZ", reg.minZ());
                yaml.set(p + "maxX", reg.maxX());
                yaml.set(p + "maxY", reg.maxY());
                yaml.set(p + "maxZ", reg.maxZ());
            }
            yaml.save(storageFile.toFile());
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("[PinEngine] Failed saving pins to " + storageFile + ": " + ex.getMessage());
            }
        }
    }

    public void setLocation(PinDefinition.PinLocation location) {
        if (location != null) {
            locations.put(location.id(), location);
        }
    }

    public void setLocation(String id, String world, double x, double y, double z) {
        setLocation(new PinDefinition.PinLocation(id, world, x, y, z));
    }

    public void setLocationForOwner(UUID ownerId, String id, String world, double x, double y, double z, long ttlMillis) {
        if (id == null || id.isBlank()) {
            return;
        }
        String normalized = PinDefinition.normalize(id);
        long expiresAt = ttlMillis > 0L ? clockMillis.getAsLong() + ttlMillis : 0L;
        PinDefinition.PinLocation pin = new PinDefinition.PinLocation(normalized, world, x, y, z, ownerId, expiresAt);
        if (ownerId == null) {
            locations.put(normalized, pin);
        } else {
            scopedLocations.put(new ScopedPinKey(ownerId, normalized), pin);
        }
    }

    public Optional<PinDefinition.PinLocation> getLocation(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String key = PinDefinition.normalize(id);
        PinDefinition.PinLocation pin = locations.get(key);
        if (pin == null) {
            return Optional.empty();
        }
        if (pin.isExpired(clockMillis.getAsLong())) {
            locations.remove(key, pin);
            return Optional.empty();
        }
        return Optional.of(pin);
    }

    public Optional<PinDefinition.PinLocation> getLocationForOwner(UUID ownerId, String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String normalized = PinDefinition.normalize(id);
        if (ownerId != null) {
            ScopedPinKey scopedKey = new ScopedPinKey(ownerId, normalized);
            PinDefinition.PinLocation scoped = scopedLocations.get(scopedKey);
            if (scoped != null) {
                if (scoped.isExpired(clockMillis.getAsLong())) {
                    scopedLocations.remove(scopedKey, scoped);
                    return getLocation(normalized);
                }
                return Optional.of(scoped);
            }
        }
        return getLocation(normalized);
    }

    public void setRegion(PinDefinition.PinRegion region) {
        if (region != null) {
            regions.put(region.id(), region);
        }
    }

    public Optional<PinDefinition.PinRegion> getRegion(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(regions.get(PinDefinition.normalize(id)));
    }

    public boolean remove(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String key = PinDefinition.normalize(id);
        boolean removedLoc = locations.remove(key) != null;
        boolean removedReg = regions.remove(key) != null;
        return removedLoc || removedReg;
    }

    public boolean removeForOwner(UUID ownerId, String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        if (ownerId == null) {
            return remove(id);
        }
        return scopedLocations.remove(new ScopedPinKey(ownerId, PinDefinition.normalize(id))) != null;
    }

    public int clearOwner(UUID ownerId) {
        if (ownerId == null) {
            return 0;
        }
        int[] removed = {0};
        scopedLocations.entrySet().removeIf(e -> {
            if (ownerId.equals(e.getKey().ownerId())) {
                removed[0]++;
                return true;
            }
            return false;
        });
        return removed[0];
    }

    public int pruneExpired() {
        long now = clockMillis.getAsLong();
        int[] removed = {0};
        locations.entrySet().removeIf(e -> {
            if (e.getValue().isExpired(now)) {
                removed[0]++;
                return true;
            }
            return false;
        });
        scopedLocations.entrySet().removeIf(e -> {
            if (e.getValue().isExpired(now)) {
                removed[0]++;
                return true;
            }
            return false;
        });
        return removed[0];
    }

    public int scopedCount() {
        return scopedLocations.size();
    }

    public Set<String> listLocationIds() {
        return Collections.unmodifiableSet(new TreeSet<>(locations.keySet()));
    }

    public Set<String> listRegionIds() {
        return Collections.unmodifiableSet(new TreeSet<>(regions.keySet()));
    }

    public int count() {
        return locations.size() + regions.size();
    }
}
