package dev.mythicexpansion.core.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Validated, immutable snapshot of MythicExpansion's config.yml.
 */
public final class PluginConfig {

    private final boolean debug;
    private final boolean enableFallbackAliases;

    // Math
    private final int mathCacheMaxSize;
    private final int maxExpressionLength;
    private final int maxAstDepth;
    private final double divisionByZeroFallback;

    // Damage
    private final String defaultElement;
    private final double criticalDefaultMultiplier;
    private final boolean preventRecursiveDamageEvents;
    private final Set<String> registeredElements;
    private final Map<String, Double> defaultResistances;
    private final Map<String, MobDamageProfileConfig> mobDamageProfiles;

    // Scaling
    private final boolean scalingEnabled;
    private final String defaultHealthEquation;
    private final String defaultDamageEquation;
    private final double minHealth;
    private final double maxHealth;
    private final double minDamage;
    private final double maxDamage;
    private final Map<String, MobScalingConfig> mobScalingOverrides;
    private final Map<String, MobScalingConfig> worldScalingOverrides;

    // Projectiles
    private final int maxActiveProjectiles;
    private final int maxBouncesLimit;
    private final int maxProjectileLifetimeTicks;
    private final double maxProjectileRangeLimit;
    private final int maxChainTargetsLimit;
    private final int projectileTickInterval;

    // Raytrace
    private final double maxRaytraceRangeLimit;
    private final int maxRaytraceTargetsLimit;
    private final double defaultRaytraceStepSize;

    // WorldEdit
    private final boolean worldEditEnabled;
    private final int maxBlocksPerOperation;
    private final int maxWorldEditRadius;
    private final long minWorldEditCooldownMillis;
    private final String schematicsDirectory;
    private final boolean allowFaweAsync;

    // AI
    private final int aiGoalTickInterval;
    private final double maxAiDetectionRange;

    // GUI
    private final String backupDirectory;
    private final int maxBackupsPerFile;
    private final int guiItemsPerPage;

    // Weapons
    private final boolean weaponsEnabled;
    private final String weaponsDirectory;
    private final boolean weaponActionBarHud;
    private final long doubleShiftWindowMillis;
    private final int holdShiftTicks;

    // v2.0.0 content directories
    private final String menusDirectory;
    private final String dialogsDirectory;
    private final String commandsDirectory;

    // v3.0.0 adaptive AI throttling & content directories
    private final boolean aiAdaptiveThrottlingEnabled;
    private final double aiNearRadius;
    private final double aiFarRadius;
    private final int aiMaxTickInterval;
    private final int aiAsyncWorkerThreads;
    private final String cinematicsDirectory;
    private final String sourcePacksDirectory;

    public record MobDamageProfileConfig(
            Map<String, Double> resistances,
            Set<String> immunities,
            Map<String, Double> absorption
    ) {}

    public record MobScalingConfig(
            String healthEquation,
            String damageEquation,
            String armorEquation,
            String speedEquation
    ) {
        public MobScalingConfig(String healthEquation, String damageEquation) {
            this(healthEquation, damageEquation, null, null);
        }
    }

    private PluginConfig(
            boolean debug,
            boolean enableFallbackAliases,
            int mathCacheMaxSize,
            int maxExpressionLength,
            int maxAstDepth,
            double divisionByZeroFallback,
            String defaultElement,
            double criticalDefaultMultiplier,
            boolean preventRecursiveDamageEvents,
            Set<String> registeredElements,
            Map<String, Double> defaultResistances,
            Map<String, MobDamageProfileConfig> mobDamageProfiles,
            boolean scalingEnabled,
            String defaultHealthEquation,
            String defaultDamageEquation,
            double minHealth,
            double maxHealth,
            double minDamage,
            double maxDamage,
            Map<String, MobScalingConfig> mobScalingOverrides,
            Map<String, MobScalingConfig> worldScalingOverrides,
            int maxActiveProjectiles,
            int maxBouncesLimit,
            int maxProjectileLifetimeTicks,
            double maxProjectileRangeLimit,
            int maxChainTargetsLimit,
            int projectileTickInterval,
            double maxRaytraceRangeLimit,
            int maxRaytraceTargetsLimit,
            double defaultRaytraceStepSize,
            boolean worldEditEnabled,
            int maxBlocksPerOperation,
            int maxWorldEditRadius,
            long minWorldEditCooldownMillis,
            String schematicsDirectory,
            boolean allowFaweAsync,
            int aiGoalTickInterval,
            double maxAiDetectionRange,
            String backupDirectory,
            int maxBackupsPerFile,
            int guiItemsPerPage,
            boolean weaponsEnabled,
            String weaponsDirectory,
            boolean weaponActionBarHud,
            long doubleShiftWindowMillis,
            int holdShiftTicks,
            String menusDirectory,
            String dialogsDirectory,
            String commandsDirectory,
            boolean aiAdaptiveThrottlingEnabled,
            double aiNearRadius,
            double aiFarRadius,
            int aiMaxTickInterval,
            int aiAsyncWorkerThreads,
            String cinematicsDirectory,
            String sourcePacksDirectory
    ) {
        this.debug = debug;
        this.enableFallbackAliases = enableFallbackAliases;
        this.mathCacheMaxSize = mathCacheMaxSize;
        this.maxExpressionLength = maxExpressionLength;
        this.maxAstDepth = maxAstDepth;
        this.divisionByZeroFallback = divisionByZeroFallback;
        this.defaultElement = defaultElement;
        this.criticalDefaultMultiplier = criticalDefaultMultiplier;
        this.preventRecursiveDamageEvents = preventRecursiveDamageEvents;
        this.registeredElements = Collections.unmodifiableSet(registeredElements);
        this.defaultResistances = Collections.unmodifiableMap(defaultResistances);
        this.mobDamageProfiles = Collections.unmodifiableMap(mobDamageProfiles);
        this.scalingEnabled = scalingEnabled;
        this.defaultHealthEquation = defaultHealthEquation;
        this.defaultDamageEquation = defaultDamageEquation;
        this.minHealth = minHealth;
        this.maxHealth = maxHealth;
        this.minDamage = minDamage;
        this.maxDamage = maxDamage;
        this.mobScalingOverrides = Collections.unmodifiableMap(mobScalingOverrides);
        this.worldScalingOverrides = Collections.unmodifiableMap(worldScalingOverrides);
        this.maxActiveProjectiles = maxActiveProjectiles;
        this.maxBouncesLimit = maxBouncesLimit;
        this.maxProjectileLifetimeTicks = maxProjectileLifetimeTicks;
        this.maxProjectileRangeLimit = maxProjectileRangeLimit;
        this.maxChainTargetsLimit = maxChainTargetsLimit;
        this.projectileTickInterval = projectileTickInterval;
        this.maxRaytraceRangeLimit = maxRaytraceRangeLimit;
        this.maxRaytraceTargetsLimit = maxRaytraceTargetsLimit;
        this.defaultRaytraceStepSize = defaultRaytraceStepSize;
        this.worldEditEnabled = worldEditEnabled;
        this.maxBlocksPerOperation = maxBlocksPerOperation;
        this.maxWorldEditRadius = maxWorldEditRadius;
        this.minWorldEditCooldownMillis = minWorldEditCooldownMillis;
        this.schematicsDirectory = schematicsDirectory;
        this.allowFaweAsync = allowFaweAsync;
        this.aiGoalTickInterval = aiGoalTickInterval;
        this.maxAiDetectionRange = maxAiDetectionRange;
        this.backupDirectory = backupDirectory;
        this.maxBackupsPerFile = maxBackupsPerFile;
        this.guiItemsPerPage = guiItemsPerPage;
        this.weaponsEnabled = weaponsEnabled;
        this.weaponsDirectory = weaponsDirectory;
        this.weaponActionBarHud = weaponActionBarHud;
        this.doubleShiftWindowMillis = doubleShiftWindowMillis;
        this.holdShiftTicks = holdShiftTicks;
        this.menusDirectory = menusDirectory;
        this.dialogsDirectory = dialogsDirectory;
        this.commandsDirectory = commandsDirectory;
        this.aiAdaptiveThrottlingEnabled = aiAdaptiveThrottlingEnabled;
        this.aiNearRadius = aiNearRadius;
        this.aiFarRadius = aiFarRadius;
        this.aiMaxTickInterval = aiMaxTickInterval;
        this.aiAsyncWorkerThreads = aiAsyncWorkerThreads;
        this.cinematicsDirectory = cinematicsDirectory;
        this.sourcePacksDirectory = sourcePacksDirectory;
    }

    public static PluginConfig defaults() {
        Set<String> elems = new LinkedHashSet<>(List.of(
                "FIRE", "ICE", "WATER", "LIGHTNING", "EARTH", "WIND", "VOID", "PHYSICAL", "AMETHYST"
        ));
        return new PluginConfig(
                false, true,
                2048, 512, 64, 0.0,
                "PHYSICAL", 1.5, true, elems, Map.of(), Map.of(),
                true, "base * (1 + (level - 1) * 0.15)", "base * (1 + (level - 1) * 0.10)",
                1.0, 1_000_000.0, 0.0, 100_000.0, Map.of(), Map.of(),
                256, 20, 400, 128.0, 32, 1,
                128.0, 64, 0.25,
                true, 50_000, 32, 1000L, "plugins/WorldEdit/schematics", true,
                2, 64.0,
                "backups", 10, 45,
                true, "weapons", true, 350L, 20,
                "menus", "dialogs", "commands",
                true, 16.0, 48.0, 10, 2,
                "cinematics", "source-packs"
        );
    }

    public static PluginConfig load(FileConfiguration cfg, Logger logger) {
        List<String> warnings = new ArrayList<>();

        boolean debug = cfg.getBoolean("general.debug", false);
        boolean enableFallbackAliases = cfg.getBoolean("general.enable-fallback-aliases", true);

        int mathCacheMaxSize = clampInt(cfg.getInt("math.cache-max-size", 2048), 16, 100_000, "math.cache-max-size", warnings);
        int maxExpressionLength = clampInt(cfg.getInt("math.max-expression-length", 512), 16, 4096, "math.max-expression-length", warnings);
        int maxAstDepth = clampInt(cfg.getInt("math.max-ast-depth", 64), 4, 256, "math.max-ast-depth", warnings);
        double divZero = cfg.getDouble("math.division-by-zero-fallback", 0.0);
        if (!Double.isFinite(divZero)) {
            divZero = 0.0;
            warnings.add("math.division-by-zero-fallback must be finite; reset to 0.0");
        }

        String defaultElement = normalizeUpper(cfg.getString("damage.default-element", "PHYSICAL"), "PHYSICAL");
        double critMult = clampDouble(cfg.getDouble("damage.critical-default-multiplier", 1.5), 1.0, 100.0, "damage.critical-default-multiplier", warnings);
        boolean preventRecursive = cfg.getBoolean("damage.prevent-recursive-events", true);

        Set<String> elements = new LinkedHashSet<>(List.of("FIRE", "ICE", "WATER", "LIGHTNING", "EARTH", "WIND", "VOID", "PHYSICAL"));
        for (String elem : cfg.getStringList("damage.custom-elements")) {
            if (elem != null && !elem.isBlank()) {
                elements.add(elem.trim().toUpperCase(Locale.ROOT));
            }
        }
        elements.add(defaultElement);

        Map<String, Double> defaultResistances = readDoubleMap(cfg.getConfigurationSection("damage.default-resistances"));
        Map<String, MobDamageProfileConfig> mobProfiles = new HashMap<>();
        ConfigurationSection profilesSection = cfg.getConfigurationSection("damage.mob-profiles");
        if (profilesSection != null) {
            for (String mobName : profilesSection.getKeys(false)) {
                ConfigurationSection ms = profilesSection.getConfigurationSection(mobName);
                if (ms == null) continue;
                Map<String, Double> res = readDoubleMap(ms.getConfigurationSection("resistances"));
                Set<String> imm = new LinkedHashSet<>();
                for (String s : ms.getStringList("immunities")) {
                    if (s != null && !s.isBlank()) imm.add(s.trim().toUpperCase(Locale.ROOT));
                }
                Map<String, Double> abs = readDoubleMap(ms.getConfigurationSection("absorption"));
                mobProfiles.put(mobName, new MobDamageProfileConfig(
                        Collections.unmodifiableMap(res),
                        Collections.unmodifiableSet(imm),
                        Collections.unmodifiableMap(abs)
                ));
            }
        }

        boolean scalingEnabled = cfg.getBoolean("scaling.enabled", true);
        String defaultHealthEq = nonBlank(cfg.getString("scaling.default-health-equation"), "base * (1 + (level - 1) * 0.15)");
        String defaultDamageEq = nonBlank(cfg.getString("scaling.default-damage-equation"), "base * (1 + (level - 1) * 0.10)");
        double minHealth = clampDouble(cfg.getDouble("scaling.min-health", 1.0), 0.5, 1_000_000.0, "scaling.min-health", warnings);
        double maxHealth = clampDouble(cfg.getDouble("scaling.max-health", 1_000_000.0), minHealth, 100_000_000.0, "scaling.max-health", warnings);
        double minDamage = clampDouble(cfg.getDouble("scaling.min-damage", 0.0), 0.0, 100_000.0, "scaling.min-damage", warnings);
        double maxDamage = clampDouble(cfg.getDouble("scaling.max-damage", 100_000.0), minDamage, 10_000_000.0, "scaling.max-damage", warnings);

        Map<String, MobScalingConfig> mobScaling = new HashMap<>();
        ConfigurationSection scalingMobs = cfg.getConfigurationSection("scaling.mobs");
        if (scalingMobs != null) {
            for (String mobName : scalingMobs.getKeys(false)) {
                ConfigurationSection ms = scalingMobs.getConfigurationSection(mobName);
                if (ms == null) continue;
                mobScaling.put(mobName, readScalingConfig(ms));
            }
        }

        Map<String, MobScalingConfig> worldScaling = new HashMap<>();
        ConfigurationSection scalingWorlds = cfg.getConfigurationSection("scaling.worlds");
        if (scalingWorlds != null) {
            for (String worldName : scalingWorlds.getKeys(false)) {
                ConfigurationSection ws = scalingWorlds.getConfigurationSection(worldName);
                if (ws == null) continue;
                worldScaling.put(worldName, readScalingConfig(ws));
            }
        }

        int maxActiveProj = clampInt(cfg.getInt("projectiles.max-active-projectiles", 256), 1, 4096, "projectiles.max-active-projectiles", warnings);
        int maxBounces = clampInt(cfg.getInt("projectiles.max-bounces-limit", 20), 0, 100, "projectiles.max-bounces-limit", warnings);
        int maxLifetime = clampInt(cfg.getInt("projectiles.max-lifetime-ticks", 400), 1, 6000, "projectiles.max-lifetime-ticks", warnings);
        double maxProjRange = clampDouble(cfg.getDouble("projectiles.max-range-limit", 128.0), 1.0, 512.0, "projectiles.max-range-limit", warnings);
        int maxChain = clampInt(cfg.getInt("projectiles.max-chain-targets-limit", 32), 1, 128, "projectiles.max-chain-targets-limit", warnings);
        int projTick = clampInt(cfg.getInt("projectiles.tick-interval", 1), 1, 20, "projectiles.tick-interval", warnings);

        double maxRayRange = clampDouble(cfg.getDouble("raytrace.max-range-limit", 128.0), 1.0, 512.0, "raytrace.max-range-limit", warnings);
        int maxRayTargets = clampInt(cfg.getInt("raytrace.max-targets-limit", 64), 1, 256, "raytrace.max-targets-limit", warnings);
        double defaultRayStep = clampDouble(cfg.getDouble("raytrace.default-step-size", 0.25), 0.05, 2.0, "raytrace.default-step-size", warnings);

        boolean weEnabled = cfg.getBoolean("worldedit.enabled", true);
        int maxBlocks = clampInt(cfg.getInt("worldedit.max-blocks-per-operation", 50_000), 1, 2_000_000, "worldedit.max-blocks-per-operation", warnings);
        int maxWeRadius = clampInt(cfg.getInt("worldedit.max-radius", 32), 1, 256, "worldedit.max-radius", warnings);
        long minWeCd = Math.max(0L, cfg.getLong("worldedit.min-cooldown-millis", 1000L));
        String schemDir = nonBlank(cfg.getString("worldedit.schematics-directory"), "plugins/WorldEdit/schematics");
        boolean allowFaweAsync = cfg.getBoolean("worldedit.allow-fawe-async", true);

        int aiTick = clampInt(cfg.getInt("ai.goal-tick-interval", 2), 1, 40, "ai.goal-tick-interval", warnings);
        double maxAiRange = clampDouble(cfg.getDouble("ai.max-detection-range", 64.0), 1.0, 128.0, "ai.max-detection-range", warnings);

        String backupDir = nonBlank(cfg.getString("gui.backup-directory"), "backups");
        int maxBackups = clampInt(cfg.getInt("gui.max-backups-per-file", 10), 1, 100, "gui.max-backups-per-file", warnings);
        int itemsPerPage = clampInt(cfg.getInt("gui.items-per-page", 45), 9, 45, "gui.items-per-page", warnings);

        boolean weaponsEnabled = cfg.getBoolean("weapons.enabled", true);
        String weaponsDir = nonBlank(cfg.getString("weapons.directory"), "weapons");
        boolean weaponHud = cfg.getBoolean("weapons.actionbar-hud", true);
        long doubleShiftMs = Math.max(120L, Math.min(1000L, cfg.getLong("weapons.double-shift-window-ms", 350L)));
        int holdShiftTicks = clampInt(cfg.getInt("weapons.hold-shift-ticks", 20), 4, 100, "weapons.hold-shift-ticks", warnings);

        String menusDir = nonBlank(cfg.getString("menus.directory"), "menus");
        String dialogsDir = nonBlank(cfg.getString("dialogs.directory"), "dialogs");
        String commandsDir = nonBlank(cfg.getString("commands.directory"), "commands");

        boolean aiAdaptive = cfg.getBoolean("ai.adaptive-throttling.enabled", true);
        double aiNearRadius = clampDouble(cfg.getDouble("ai.adaptive-throttling.near-radius", 16.0), 1.0, 256.0, "ai.adaptive-throttling.near-radius", warnings);
        double aiFarRadius = clampDouble(cfg.getDouble("ai.adaptive-throttling.far-radius", 48.0), aiNearRadius, 512.0, "ai.adaptive-throttling.far-radius", warnings);
        int aiMaxInterval = clampInt(cfg.getInt("ai.adaptive-throttling.max-tick-interval", 10), 1, 100, "ai.adaptive-throttling.max-tick-interval", warnings);
        int aiAsyncThreads = clampInt(cfg.getInt("ai.adaptive-throttling.async-worker-threads", 2), 1, 8, "ai.adaptive-throttling.async-worker-threads", warnings);
        String cinematicsDir = nonBlank(cfg.getString("cinematics.directory"), "cinematics");
        String sourcePacksDir = nonBlank(cfg.getString("source-packs.directory"), "source-packs");

        if (logger != null) {
            for (String warning : warnings) {
                logger.warning("[Config] " + warning);
            }
        }

        return new PluginConfig(
                debug, enableFallbackAliases,
                mathCacheMaxSize, maxExpressionLength, maxAstDepth, divZero,
                defaultElement, critMult, preventRecursive, elements, defaultResistances, mobProfiles,
                scalingEnabled, defaultHealthEq, defaultDamageEq, minHealth, maxHealth, minDamage, maxDamage, mobScaling, worldScaling,
                maxActiveProj, maxBounces, maxLifetime, maxProjRange, maxChain, projTick,
                maxRayRange, maxRayTargets, defaultRayStep,
                weEnabled, maxBlocks, maxWeRadius, minWeCd, schemDir, allowFaweAsync,
                aiTick, maxAiRange,
                backupDir, maxBackups, itemsPerPage,
                weaponsEnabled, weaponsDir, weaponHud, doubleShiftMs, holdShiftTicks,
                menusDir, dialogsDir, commandsDir,
                aiAdaptive, aiNearRadius, aiFarRadius, aiMaxInterval, aiAsyncThreads,
                cinematicsDir, sourcePacksDir
        );
    }

    private static MobScalingConfig readScalingConfig(ConfigurationSection sec) {
        return new MobScalingConfig(
                sec.getString("health-equation", null),
                sec.getString("damage-equation", null),
                sec.getString("armor-equation", null),
                sec.getString("speed-equation", null)
        );
    }

    private static Map<String, Double> readDoubleMap(ConfigurationSection section) {
        Map<String, Double> map = new HashMap<>();
        if (section != null) {
            for (String key : section.getKeys(false)) {
                double val = section.getDouble(key, 1.0);
                if (Double.isFinite(val)) {
                    map.put(key.trim().toUpperCase(Locale.ROOT), val);
                }
            }
        }
        return map;
    }

    private static int clampInt(int value, int min, int max, String path, List<String> warnings) {
        if (value < min) {
            warnings.add(path + "=" + value + " is below minimum " + min + "; clamped to " + min);
            return min;
        }
        if (value > max) {
            warnings.add(path + "=" + value + " exceeds maximum " + max + "; clamped to " + max);
            return max;
        }
        return value;
    }

    private static double clampDouble(double value, double min, double max, String path, List<String> warnings) {
        if (!Double.isFinite(value) || value < min) {
            warnings.add(path + "=" + value + " is below minimum " + min + "; clamped to " + min);
            return min;
        }
        if (value > max) {
            warnings.add(path + "=" + value + " exceeds maximum " + max + "; clamped to " + max);
            return max;
        }
        return value;
    }

    private static String normalizeUpper(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static String nonBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    public boolean isDebug() { return debug; }
    public boolean isEnableFallbackAliases() { return enableFallbackAliases; }
    public int getMathCacheMaxSize() { return mathCacheMaxSize; }
    public int getMaxExpressionLength() { return maxExpressionLength; }
    public int getMaxAstDepth() { return maxAstDepth; }
    public double getDivisionByZeroFallback() { return divisionByZeroFallback; }
    public String getDefaultElement() { return defaultElement; }
    public double getCriticalDefaultMultiplier() { return criticalDefaultMultiplier; }
    public boolean isPreventRecursiveDamageEvents() { return preventRecursiveDamageEvents; }
    public Set<String> getRegisteredElements() { return registeredElements; }
    public Map<String, Double> getDefaultResistances() { return defaultResistances; }
    public Map<String, MobDamageProfileConfig> getMobDamageProfiles() { return mobDamageProfiles; }
    public boolean isScalingEnabled() { return scalingEnabled; }
    public String getDefaultHealthEquation() { return defaultHealthEquation; }
    public String getDefaultDamageEquation() { return defaultDamageEquation; }
    public double getMinHealth() { return minHealth; }
    public double getMaxHealth() { return maxHealth; }
    public double getMinDamage() { return minDamage; }
    public double getMaxDamage() { return maxDamage; }
    public Map<String, MobScalingConfig> getMobScalingOverrides() { return mobScalingOverrides; }
    public Map<String, MobScalingConfig> getWorldScalingOverrides() { return worldScalingOverrides; }
    public int getMaxActiveProjectiles() { return maxActiveProjectiles; }
    public int getMaxBouncesLimit() { return maxBouncesLimit; }
    public int getMaxProjectileLifetimeTicks() { return maxProjectileLifetimeTicks; }
    public double getMaxProjectileRangeLimit() { return maxProjectileRangeLimit; }
    public int getMaxChainTargetsLimit() { return maxChainTargetsLimit; }
    public int getProjectileTickInterval() { return projectileTickInterval; }
    public double getMaxRaytraceRangeLimit() { return maxRaytraceRangeLimit; }
    public int getMaxRaytraceTargetsLimit() { return maxRaytraceTargetsLimit; }
    public double getDefaultRaytraceStepSize() { return defaultRaytraceStepSize; }
    public boolean isWorldEditEnabled() { return worldEditEnabled; }
    public int getMaxBlocksPerOperation() { return maxBlocksPerOperation; }
    public int getMaxWorldEditRadius() { return maxWorldEditRadius; }
    public long getMinWorldEditCooldownMillis() { return minWorldEditCooldownMillis; }
    public String getSchematicsDirectory() { return schematicsDirectory; }
    public boolean isAllowFaweAsync() { return allowFaweAsync; }
    public int getAiGoalTickInterval() { return aiGoalTickInterval; }
    public double getMaxAiDetectionRange() { return maxAiDetectionRange; }
    public String getBackupDirectory() { return backupDirectory; }
    public int getMaxBackupsPerFile() { return maxBackupsPerFile; }
    public int getGuiItemsPerPage() { return guiItemsPerPage; }
    public boolean isWeaponsEnabled() { return weaponsEnabled; }
    public String getWeaponsDirectory() { return weaponsDirectory; }
    public boolean isWeaponActionBarHud() { return weaponActionBarHud; }
    public long getDoubleShiftWindowMillis() { return doubleShiftWindowMillis; }
    public int getHoldShiftTicks() { return holdShiftTicks; }
    public String getMenusDirectory() { return menusDirectory; }
    public String getDialogsDirectory() { return dialogsDirectory; }
    public String getCommandsDirectory() { return commandsDirectory; }
    public boolean isAiAdaptiveThrottlingEnabled() { return aiAdaptiveThrottlingEnabled; }
    public double getAiNearRadius() { return aiNearRadius; }
    public double getAiFarRadius() { return aiFarRadius; }
    public int getAiMaxTickInterval() { return aiMaxTickInterval; }
    public int getAiAsyncWorkerThreads() { return aiAsyncWorkerThreads; }
    public String getCinematicsDirectory() { return cinematicsDirectory; }
    public String getSourcePacksDirectory() { return sourcePacksDirectory; }
}
