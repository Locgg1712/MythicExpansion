package dev.mythicexpansion.modules.gui;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Safe YAML persistence engine for MythicMobs mob and item files.
 * Guarantees:
 * <ul>
 *     <li>Creates a timestamped backup before every write and prunes older backups.</li>
 *     <li>Updates only explicitly targeted keys, preserving all unknown fields and sibling entries.</li>
 *     <li>Validates field values before writing.</li>
 *     <li>Writes atomically via a temporary file and rename.</li>
 * </ul>
 */
public final class SafeYamlPersistence {

    private static final DateTimeFormatter TS_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    public record SaveResult(boolean success, Path backupFile, String message) {}

    private final Path backupRoot;
    private final int maxBackupsPerFile;
    private final java.util.function.Predicate<String> materialValidator;

    public SafeYamlPersistence(Path backupRoot, int maxBackupsPerFile) {
        this(backupRoot, maxBackupsPerFile, SafeYamlPersistence::defaultMaterialValidator);
    }

    public SafeYamlPersistence(Path backupRoot, int maxBackupsPerFile, java.util.function.Predicate<String> materialValidator) {
        this.backupRoot = backupRoot;
        this.maxBackupsPerFile = Math.max(1, maxBackupsPerFile);
        this.materialValidator = materialValidator != null ? materialValidator : SafeYamlPersistence::defaultMaterialValidator;
    }

    private static boolean defaultMaterialValidator(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String trimmed = raw.trim();
        if (org.bukkit.Bukkit.getServer() != null) {
            Material mat = Material.matchMaterial(trimmed);
            return mat != null && !mat.isAir();
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        return upper.matches("[A-Z0-9_]+") && !upper.equals("AIR");
    }

    public SaveResult updateMobProperties(File sourceFile, String mobInternalName, Map<String, Object> updates) {
        if (sourceFile == null || !sourceFile.isFile()) {
            return new SaveResult(false, null, "Source YAML file does not exist");
        }
        if (mobInternalName == null || mobInternalName.isBlank()) {
            return new SaveResult(false, null, "Mob internal name cannot be blank");
        }
        String validationError = validateMobUpdates(updates);
        if (validationError != null) {
            return new SaveResult(false, null, validationError);
        }
        return applySectionUpdates(sourceFile, mobInternalName, updates);
    }

    public SaveResult updateItemProperties(File sourceFile, String itemInternalName, Map<String, Object> updates) {
        if (sourceFile == null || !sourceFile.isFile()) {
            return new SaveResult(false, null, "Source YAML file does not exist");
        }
        if (itemInternalName == null || itemInternalName.isBlank()) {
            return new SaveResult(false, null, "Item internal name cannot be blank");
        }
        String validationError = validateItemUpdates(updates, materialValidator);
        if (validationError != null) {
            return new SaveResult(false, null, validationError);
        }
        return applySectionUpdates(sourceFile, itemInternalName, updates);
    }

    private SaveResult applySectionUpdates(File sourceFile, String rootKey, Map<String, Object> updates) {
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(sourceFile);
            ConfigurationSection section = yaml.getConfigurationSection(rootKey);
            if (section == null) {
                return new SaveResult(false, null, "Entry '" + rootKey + "' not found in " + sourceFile.getName());
            }

            Path backup = createBackup(sourceFile.toPath());

            for (Map.Entry<String, Object> entry : updates.entrySet()) {
                section.set(entry.getKey(), entry.getValue());
            }

            Path target = sourceFile.toPath();
            Path tmp = target.resolveSibling(sourceFile.getName() + ".mxtmp");
            yaml.save(tmp.toFile());
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);

            pruneBackups(sourceFile.getName());
            return new SaveResult(true, backup, "Saved '" + rootKey + "' safely with backup " + backup.getFileName());
        } catch (IOException ex) {
            return new SaveResult(false, null, "Failed to save YAML: " + ex.getMessage());
        }
    }

    public Path createBackup(Path sourceFile) throws IOException {
        Files.createDirectories(backupRoot);
        String baseName = sourceFile.getFileName().toString();
        String backupName = baseName + "." + TS_FORMAT.format(Instant.now()) + ".bak";
        Path backupPath = backupRoot.resolve(backupName);
        Files.copy(sourceFile, backupPath, StandardCopyOption.REPLACE_EXISTING);
        return backupPath;
    }

    private void pruneBackups(String baseFileName) throws IOException {
        if (!Files.isDirectory(backupRoot)) return;
        List<Path> backups = new ArrayList<>();
        try (Stream<Path> stream = Files.list(backupRoot)) {
            stream.filter(p -> p.getFileName().toString().startsWith(baseFileName + ".")
                            && p.getFileName().toString().endsWith(".bak"))
                    .forEach(backups::add);
        }
        if (backups.size() <= maxBackupsPerFile) return;
        backups.sort(Comparator.comparing(p -> p.getFileName().toString()));
        int toRemove = backups.size() - maxBackupsPerFile;
        for (int i = 0; i < toRemove; i++) {
            Files.deleteIfExists(backups.get(i));
        }
    }

    public static String validateMobUpdates(Map<String, Object> updates) {
        if (updates == null || updates.isEmpty()) {
            return "No changes supplied";
        }
        for (Map.Entry<String, Object> entry : updates.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (key.equalsIgnoreCase("Health") && val != null) {
                if (!(val instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() <= 0.0) {
                    return "Mob Health must be a positive finite number";
                }
            }
            if (key.equalsIgnoreCase("Damage") && val != null) {
                if (!(val instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < 0.0) {
                    return "Mob Damage must be a non-negative finite number";
                }
            }
            if (key.equalsIgnoreCase("Armor") && val != null) {
                if (!(val instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < 0.0) {
                    return "Mob Armor must be a non-negative finite number";
                }
            }
            if (key.equalsIgnoreCase("Type") && val != null) {
                try {
                    EntityType.valueOf(val.toString().trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    return "Invalid EntityType: " + val;
                }
            }
        }
        return null;
    }

    public static String validateItemUpdates(Map<String, Object> updates, java.util.function.Predicate<String> validator) {
        if (updates == null || updates.isEmpty()) {
            return "No changes supplied";
        }
        for (Map.Entry<String, Object> entry : updates.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (key.equalsIgnoreCase("Id") && val != null) {
                if (!validator.test(val.toString().trim())) {
                    return "Invalid item Material Id: " + val;
                }
            }
        }
        return null;
    }
}
