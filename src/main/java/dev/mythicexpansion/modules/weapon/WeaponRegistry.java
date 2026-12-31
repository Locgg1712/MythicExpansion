package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Loads and indexes MythicExpansion weapon class definitions from YAML files.
 */
public final class WeaponRegistry {

    public static final String WEAPON_PDC_KEY = "weapon_id";

    private final NamespacedKey weaponIdKey;
    private final ItemsAdderBridge itemsAdderBridge;
    private final Logger logger;

    private final Map<String, WeaponDefinition> byId = new LinkedHashMap<>();
    private final Map<String, WeaponDefinition> byMythicItem = new LinkedHashMap<>();
    private final Map<String, WeaponDefinition> byItemsAdderId = new LinkedHashMap<>();

    public WeaponRegistry(Plugin plugin, Logger logger) {
        this(plugin, ItemsAdderBridge.disabled(logger), logger);
    }

    public WeaponRegistry(Plugin plugin, ItemsAdderBridge itemsAdderBridge, Logger logger) {
        this.weaponIdKey = plugin != null ? new NamespacedKey(plugin, WEAPON_PDC_KEY) : null;
        this.itemsAdderBridge = itemsAdderBridge != null ? itemsAdderBridge : ItemsAdderBridge.disabled(logger);
        this.logger = logger;
    }

    public NamespacedKey getWeaponIdKey() {
        return weaponIdKey;
    }

    public record Passive(String id, String skill, int durationTicks, boolean shadowHud, String hudFont, String hudStyle) {
        public Passive(String id, String skill, int durationTicks) { this(id, skill, durationTicks, false, "", ""); }
        public Passive(String id, String skill, int durationTicks, boolean shadowHud) { this(id, skill, durationTicks, shadowHud, shadowHud ? "shadowmancer:skills" : "", shadowHud ? "shadowmancer" : ""); }
        public boolean hasHud() { return shadowHud || (hudFont != null && !hudFont.isBlank()); }
    }
    private final Map<String, Passive> passives = new LinkedHashMap<>();

    public boolean hasPassives() {
        return !passives.isEmpty();
    }

    public Passive passive(WeaponDefinition weapon) {
        return passives.get(weapon.id());
    }

    private String lastLoadError;

    public synchronized Optional<String> lastLoadError() {
        return Optional.ofNullable(lastLoadError);
    }

    public synchronized void clear() {
        byId.clear();
        passives.clear();
        byMythicItem.clear();
        byItemsAdderId.clear();
        lastLoadError = null;
    }

    // Parse the complete directory before publishing any of its three indexes.
    public synchronized int loadFromDirectory(Path directory, long defaultDoubleShiftMs, int defaultHoldShiftTicks) {
        if (directory == null) {
            clear();
            return 0;
        }
        var staged = new WeaponRegistry(null, itemsAdderBridge, logger);
        Path current = directory;
        try {
            Files.createDirectories(directory);
            try (Stream<Path> stream = Files.list(directory)) {
                for (Path file : stream.filter(Files::isRegularFile).sorted().toList()) {
                    String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (!name.endsWith(".yml") && !name.endsWith(".yaml")) continue;
                    current = file;
                    var yaml = new YamlConfiguration();
                    yaml.load(file.toFile());
                    if (!yaml.isConfigurationSection("weapons")) {
                        throw new InvalidConfigurationException("Expected a weapons section");
                    }
                    staged.loadFromConfiguration(yaml, defaultDoubleShiftMs, defaultHoldShiftTicks);
                }
            }
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException ex) {
            lastLoadError = current + ": " + ex.getMessage();
            if (logger != null) logger.warning("Keeping previous weapon definitions. " + lastLoadError);
            return byId.size();
        }
        clear();
        byId.putAll(staged.byId);
        passives.putAll(staged.passives);
        byMythicItem.putAll(staged.byMythicItem);
        byItemsAdderId.putAll(staged.byItemsAdderId);
        return byId.size();
    }

    public synchronized int loadFromFile(Path file, long defaultDoubleShiftMs, int defaultHoldShiftTicks) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
        return loadFromConfiguration(yaml, defaultDoubleShiftMs, defaultHoldShiftTicks);
    }

    public synchronized int loadFromConfiguration(
            ConfigurationSection root,
            long defaultDoubleShiftMs,
            int defaultHoldShiftTicks
    ) {
        if (root == null) {
            return 0;
        }
        ConfigurationSection weaponsSec = root.getConfigurationSection("weapons");
        if (weaponsSec == null) {
            return 0;
        }
        int loaded = 0;
        for (String id : weaponsSec.getKeys(false)) {
            ConfigurationSection sec = weaponsSec.getConfigurationSection(id);
            if (sec == null) {
                continue;
            }
            WeaponDefinition def = parseDefinition(id, sec, defaultDoubleShiftMs, defaultHoldShiftTicks);
            register(def);
            String passive = sec.getString("passive.skill", "").trim();
            String key = sec.getString("passive.id", "").trim();
            if (!passive.isEmpty() && !key.isEmpty()) {
                boolean sh = sec.getBoolean("shadowHud", false);
                String hudFont = sec.getString("hudFont", "").trim();
                String hudStyle = sec.getString("hudStyle", "").trim();
                if (sh && hudFont.isEmpty()) {
                    hudFont = "shadowmancer:skills";
                    if (hudStyle.isEmpty()) hudStyle = "shadowmancer";
                }
                passives.put(id, new Passive(key, passive, Math.max(10, sec.getInt("passive.durationTicks", 200)), sh, hudFont, hudStyle));
            }
            loaded++;
        }
        return loaded;
    }

    public synchronized void register(WeaponDefinition definition) {
        passives.remove(definition.id());
        byId.put(definition.id().toLowerCase(Locale.ROOT), definition);
        for (String itemId : definition.mythicItemIds()) {
            byMythicItem.put(itemId.toLowerCase(Locale.ROOT), definition);
        }
        for (String iaId : definition.itemsAdderIds()) {
            byItemsAdderId.put(iaId.toLowerCase(Locale.ROOT), definition);
        }
        for (String iaFormId : definition.formItemsAdderIds().values()) {
            if (iaFormId != null && !iaFormId.isBlank()) {
                // Shared form visuals must never shadow an explicitly registered item ID.
                byItemsAdderId.putIfAbsent(iaFormId.toLowerCase(Locale.ROOT), definition);
            }
        }
    }

    public synchronized Optional<WeaponDefinition> getById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byId.get(id.trim().toLowerCase(Locale.ROOT)));
    }

    public synchronized Optional<WeaponDefinition> resolveByMythicType(String mythicType) {
        if (mythicType == null || mythicType.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byMythicItem.get(mythicType.trim().toLowerCase(Locale.ROOT)));
    }

    public synchronized Optional<WeaponDefinition> resolveByItemsAdderId(String namespacedId) {
        if (namespacedId == null || namespacedId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byItemsAdderId.get(namespacedId.trim().toLowerCase(Locale.ROOT)));
    }

    public Optional<WeaponDefinition> resolveItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return Optional.empty();
        }
        // 1. Direct MythicExpansion PDC tag (works even without MythicItem or ItemsAdder template)
        if (weaponIdKey != null) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                String taggedId = meta.getPersistentDataContainer().get(weaponIdKey, PersistentDataType.STRING);
                if (taggedId != null && !taggedId.isBlank()) {
                    Optional<WeaponDefinition> found = getById(taggedId);
                    if (found.isPresent()) {
                        return found;
                    }
                }
            }
        }
        // 2. Optional ItemsAdder CustomStack namespaced ID lookup
        if (itemsAdderBridge.isAvailable()) {
            Optional<String> iaId = itemsAdderBridge.getNamespacedId(item);
            if (iaId.isPresent()) {
                Optional<WeaponDefinition> found = resolveByItemsAdderId(iaId.get());
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        // 3. Official MythicMobs 5.14.0 ItemExecutor lookup
        try {
            if (MythicBukkit.inst() != null && MythicBukkit.inst().getItemManager() != null) {
                String mythicType = MythicBukkit.inst().getItemManager().getMythicTypeFromItem(item);
                if (mythicType != null && !mythicType.isBlank()) {
                    return resolveByMythicType(mythicType);
                }
            }
        } catch (Throwable ignored) {
            // Safe fallback when MythicMobs isn't active in tests
        }
        return Optional.empty();
    }

    public synchronized Collection<WeaponDefinition> listAll() {
        return Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    private static WeaponDefinition parseDefinition(
            String id,
            ConfigurationSection sec,
            long defaultDoubleShiftMs,
            int defaultHoldShiftTicks
    ) {
        Set<String> mythicItemIds = new LinkedHashSet<>();
        if (sec.isList("mythicItems")) {
            mythicItemIds.addAll(sec.getStringList("mythicItems"));
        } else if (sec.isString("mythicItem")) {
            mythicItemIds.add(sec.getString("mythicItem", id));
        } else {
            mythicItemIds.add(id);
        }

        Set<String> itemsAdderIds = new LinkedHashSet<>();
        if (sec.isList("itemsAdderItems")) {
            itemsAdderIds.addAll(sec.getStringList("itemsAdderItems"));
        } else if (sec.isString("itemsAdderItem")) {
            itemsAdderIds.add(sec.getString("itemsAdderItem", ""));
        }

        String displayName = sec.getString("displayName", id);
        String fallbackMaterial = sec.getString("fallbackMaterial", "NETHERITE_SWORD");
        List<String> forms = sec.getStringList("forms");
        if (forms.stream().allMatch(String::isBlank)) {
            forms = List.of("DEFAULT");
        }
        String defaultForm = sec.getString("defaultForm", forms.get(0));
        String formVar = sec.getString("formVariable", "weapon_form");

        Map<String, String> formItemModels = new LinkedHashMap<>();
        ConfigurationSection modelSec = sec.getConfigurationSection("formItemModels");
        if (modelSec != null) {
            for (String k : modelSec.getKeys(false)) {
                formItemModels.put(k, modelSec.getString(k, ""));
            }
        }

        Map<String, String> formItemsAdderIds = new LinkedHashMap<>();
        ConfigurationSection iaModelSec = sec.getConfigurationSection("formItemsAdderIds");
        if (iaModelSec != null) {
            for (String k : iaModelSec.getKeys(false)) {
                formItemsAdderIds.put(k, iaModelSec.getString(k, ""));
            }
        }

        long doubleShiftMs = sec.getLong("doubleShiftWindowMillis", defaultDoubleShiftMs);
        int holdShiftTicks = sec.getInt("holdShiftTicks", defaultHoldShiftTicks);
        boolean noCooldown = sec.getBoolean("noCooldown", false);
        boolean actionBar = sec.getBoolean("actionBar", true);

        Map<WeaponTriggerType, WeaponSkillBinding> bindings = new EnumMap<>(WeaponTriggerType.class);
        ConfigurationSection trigSec = sec.getConfigurationSection("triggers");
        if (trigSec != null) {
            for (String key : trigSec.getKeys(false)) {
                Optional<WeaponTriggerType> trigOpt = WeaponTriggerType.parse(key);
                if (trigOpt.isEmpty()) {
                    continue;
                }
                ConfigurationSection t = trigSec.getConfigurationSection(key);
                if (t == null) {
                    continue;
                }
                String defaultSkill = t.getString("skill", "");
                double baseCooldown = t.getDouble("cooldown", 0.0);
                String tDisplay = t.getString("displayName", defaultSkill);
                boolean cancelInteract = t.getBoolean("cancelInteract", true);
                String releaseSkill = t.getString("releaseSkill", "").trim();
                String releaseAura = t.getString("releaseAura", "").trim();

                Map<String, String> formSkills = new LinkedHashMap<>();
                Map<String, Double> formCooldowns = new LinkedHashMap<>();
                Map<String, String> groups = new LinkedHashMap<>();
                Map<String, String> labels = new LinkedHashMap<>();
                ConfigurationSection formsSec = t.getConfigurationSection("forms");
                if (formsSec != null) {
                    for (String fKey : formsSec.getKeys(false)) {
                        if (formsSec.isString(fKey)) {
                            formSkills.put(fKey, formsSec.getString(fKey, ""));
                        } else {
                            ConfigurationSection fs = formsSec.getConfigurationSection(fKey);
                            if (fs != null) {
                                String sk = fs.getString("skill", "");
                                if (!sk.isBlank()) {
                                    formSkills.put(fKey, sk);
                                }
                                String normalized = fKey.trim().toUpperCase(Locale.ROOT);
                                String group = fs.getString("cooldownGroup", "").trim();
                                String label = fs.getString("displayName", "").trim();
                                if (!group.isEmpty()) groups.put(normalized, group);
                                if (!label.isEmpty()) labels.put(normalized, label);
                                if (fs.contains("cooldown")) {
                                    formCooldowns.put(fKey, fs.getDouble("cooldown", baseCooldown));
                                }
                            }
                        }
                    }
                }
                bindings.put(trigOpt.get(), new WeaponSkillBinding(
                        defaultSkill, formSkills, baseCooldown, formCooldowns, tDisplay, cancelInteract, groups, labels,
                        releaseSkill, releaseAura
                ));
            }
        }

        return new WeaponDefinition(
                id,
                mythicItemIds,
                itemsAdderIds,
                displayName,
                fallbackMaterial,
                defaultForm,
                forms,
                formVar,
                formItemModels,
                formItemsAdderIds,
                doubleShiftMs,
                holdShiftTicks,
                noCooldown,
                actionBar,
                bindings
        );
    }
}
