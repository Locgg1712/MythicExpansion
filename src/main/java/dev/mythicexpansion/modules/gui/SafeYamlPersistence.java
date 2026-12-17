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

    public SaveResult updateLoreLine(File sourceFile, String itemInternalName, int index, String newLine) {
        if (sourceFile == null || !sourceFile.isFile()) {
            return new SaveResult(false, null, "Source YAML file does not exist");
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(sourceFile);
        List<String> lore = new ArrayList<>(yaml.getStringList(itemInternalName + ".Lore"));
        if (index < 0 || index >= lore.size()) {
            return new SaveResult(false, null, "Lore line index out of bounds: " + index);
        }
        lore.set(index, newLine == null ? "" : newLine);
        return updateItemProperties(sourceFile, itemInternalName, Map.of("Lore", lore));
    }

    public SaveResult removeLoreLine(File sourceFile, String itemInternalName, int index) {
        if (sourceFile == null || !sourceFile.isFile()) {
            return new SaveResult(false, null, "Source YAML file does not exist");
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(sourceFile);
        List<String> lore = new ArrayList<>(yaml.getStringList(itemInternalName + ".Lore"));
        if (index < 0 || index >= lore.size()) {
            return new SaveResult(false, null, "Lore line index out of bounds: " + index);
        }
        lore.remove(index);
        return updateItemProperties(sourceFile, itemInternalName, Map.of("Lore", lore));
    }

    public SaveResult upsertEnchantment(File sourceFile, String itemInternalName, String enchantSpec) {
        if (sourceFile == null || !sourceFile.isFile()) {
            return new SaveResult(false, null, "Source YAML file does not exist");
        }
        String err = validateEnchantmentSpec(enchantSpec);
        if (err != null) {
            return new SaveResult(false, null, err);
        }
        String normalized = enchantSpec.trim().toUpperCase(Locale.ROOT);
        String key = normalized.substring(0, normalized.indexOf(':'));
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(sourceFile);
        List<String> enchants = new ArrayList<>(yaml.getStringList(itemInternalName + ".Enchantments"));
        boolean replaced = false;
        for (int i = 0; i < enchants.size(); i++) {
            String existing = enchants.get(i).trim().toUpperCase(Locale.ROOT);
            int colon = existing.indexOf(':');
            String existingKey = colon > 0 ? existing.substring(0, colon) : existing;
            if (existingKey.equals(key)) {
                enchants.set(i, normalized);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            enchants.add(normalized);
        }
        return updateItemProperties(sourceFile, itemInternalName, Map.of("Enchantments", enchants));
    }

    public SaveResult removeEnchantment(File sourceFile, String itemInternalName, String enchantName) {
        if (sourceFile == null || !sourceFile.isFile()) {
            return new SaveResult(false, null, "Source YAML file does not exist");
        }
        if (enchantName == null || enchantName.isBlank()) {
            return new SaveResult(false, null, "Enchantment name cannot be blank");
        }
        String targetKey = enchantName.trim().toUpperCase(Locale.ROOT);
        int colon = targetKey.indexOf(':');
        if (colon > 0) targetKey = targetKey.substring(0, colon);
        final String keyToRemove = targetKey;

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(sourceFile);
        List<String> enchants = new ArrayList<>(yaml.getStringList(itemInternalName + ".Enchantments"));
        boolean removed = enchants.removeIf(entry -> {
            String upper = entry.trim().toUpperCase(Locale.ROOT);
            int c = upper.indexOf(':');
            return (c > 0 ? upper.substring(0, c) : upper).equals(keyToRemove);
        });
        if (!removed) {
            return new SaveResult(false, null, "Enchantment not found: " + keyToRemove);
        }
        return updateItemProperties(sourceFile, itemInternalName, Map.of("Enchantments", enchants));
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
            if (key.equalsIgnoreCase("Options.MovementSpeed") && val != null) {
                if (!(val instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() <= 0.0 || n.doubleValue() > 5.0) {
                    return "Mob MovementSpeed must be a finite number in (0, 5]";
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

    public static String validateEnchantmentSpec(String raw) {
        if (raw == null || raw.isBlank()) {
            return "Enchantment cannot be blank (expected NAME:LEVEL)";
        }
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        int colon = trimmed.indexOf(':');
        if (colon <= 0 || colon == trimmed.length() - 1) {
            return "Invalid enchantment format '" + raw + "' (expected NAME:LEVEL, e.g. SHARPNESS:5)";
        }
        String name = trimmed.substring(0, colon).trim();
        if (!name.matches("[A-Z0-9_]+")) {
            return "Invalid enchantment name: " + name;
        }
        try {
            int level = Integer.parseInt(trimmed.substring(colon + 1).trim());
            if (level <= 0 || level > 255) {
                return "Enchantment level must be between 1 and 255";
            }
        } catch (NumberFormatException ex) {
            return "Invalid enchantment level in '" + raw + "'";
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
            if (key.equalsIgnoreCase("Enchantments") && val instanceof List<?> list) {
                for (Object item : list) {
                    String err = validateEnchantmentSpec(item == null ? null : item.toString());
                    if (err != null) return err;
                }
            }
            if (key.startsWith("Attributes.") && val != null) {
                if (!(val instanceof Number n) || !Double.isFinite(n.doubleValue())) {
                    return "Attribute '" + key + "' must be a finite number";
                }
            }
        }
        return null;
    }
}
