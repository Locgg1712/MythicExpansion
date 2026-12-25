package dev.mythicexpansion.core.compat;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runtime snapshot of the hosting Paper / Folia {@code 26.x} server platform and probed API capabilities.
 * Safe to call in headless unit tests when {@link Bukkit#getServer()} is {@code null}.
 */
public record ServerPlatformProfile(
        McVersion minecraftVersion,
        String serverBrand,
        boolean folia,
        String mythicMobsVersion,
        boolean dataComponentApi,
        boolean nativeDialogApi,
        boolean mobGoalsApi,
        boolean displayEntityApi,
        boolean registryAccessApi,
        Map<String, Boolean> dataComponents
) {

    public ServerPlatformProfile {
        minecraftVersion = minecraftVersion != null ? minecraftVersion : McVersion.UNKNOWN;
        serverBrand = (serverBrand == null || serverBrand.isBlank()) ? "Paper" : serverBrand.trim();
        mythicMobsVersion = (mythicMobsVersion == null || mythicMobsVersion.isBlank()) ? "5.14.x" : mythicMobsVersion.trim();
        dataComponents = dataComponents == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(dataComponents));
    }

    public static ServerPlatformProfile fromValues(
            McVersion minecraftVersion,
            String serverBrand,
            boolean folia,
            String mythicMobsVersion,
            boolean dataComponentApi,
            boolean nativeDialogApi,
            boolean mobGoalsApi,
            boolean displayEntityApi,
            boolean registryAccessApi,
            Map<String, Boolean> dataComponents
    ) {
        return new ServerPlatformProfile(
                minecraftVersion,
                serverBrand,
                folia,
                mythicMobsVersion,
                dataComponentApi,
                nativeDialogApi,
                mobGoalsApi,
                displayEntityApi,
                registryAccessApi,
                dataComponents
        );
    }

    public static ServerPlatformProfile detect() {
        boolean hasServer = Bukkit.getServer() != null;
        boolean folia = classPresent("io.papermc.paper.threadedregions.RegionizedServer");
        String brand = hasServer ? (folia ? "Folia" : safeServerName()) : "Offline";
        McVersion mcVersion = hasServer ? safeMcVersion() : McVersion.UNKNOWN;
        String mythicVer = hasServer ? safePluginVersion("MythicMobs") : "5.14.x";
        boolean dataComp = DataComponentBridge.isDataComponentApiAvailable();
        boolean nativeDialog = classPresent("io.papermc.paper.dialog.Dialog")
                && classPresent("io.papermc.paper.registry.data.dialog.DialogBase");
        boolean mobGoals = classPresent("com.destroystokyo.paper.entity.ai.MobGoals");
        boolean display = classPresent("org.bukkit.entity.ItemDisplay")
                && classPresent("org.bukkit.entity.TextDisplay");
        boolean regAccess = classPresent("io.papermc.paper.registry.RegistryAccess");
        Map<String, Boolean> components = DataComponentBridge.probeSupportedComponents();
        return new ServerPlatformProfile(
                mcVersion, brand, folia, mythicVer, dataComp, nativeDialog, mobGoals, display, regAccess, components
        );
    }

    public int supportedDataComponentCount() {
        int count = 0;
        for (boolean ok : dataComponents.values()) {
            if (ok) count++;
        }
        return count;
    }

    public String shortSummary() {
        return "MC " + minecraftVersion.shortLabel()
                + " / " + serverBrand
                + " / MythicMobs " + mythicMobsVersion;
    }

    public List<String> diagnosticLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Platform: " + shortSummary() + " (raw=" + minecraftVersion.raw() + ")");
        lines.add("Runtime: folia=" + folia
                + ", dataComponentApi=" + dataComponentApi
                + ", nativeDialogApi=" + nativeDialogApi
                + ", mobGoalsApi=" + mobGoalsApi
                + ", displayEntityApi=" + displayEntityApi
                + ", registryAccessApi=" + registryAccessApi);
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : dataComponents.entrySet()) {
            if (!e.getValue()) {
                missing.add(e.getKey());
            }
        }
        lines.add("DataComponents: " + supportedDataComponentCount() + "/" + dataComponents.size()
                + (missing.isEmpty() ? " (all available)" : " (missing: " + String.join(", ", missing) + ")"));
        return lines;
    }

    private static McVersion safeMcVersion() {
        try {
            String ver = Bukkit.getMinecraftVersion();
            if (ver != null && !ver.isBlank()) {
                return McVersion.parse(ver);
            }
        } catch (Throwable ignored) {
            // Fall through to getBukkitVersion
        }
        try {
            return McVersion.parse(Bukkit.getBukkitVersion());
        } catch (Throwable ignored) {
            return McVersion.UNKNOWN;
        }
    }

    private static String safeServerName() {
        try {
            String name = Bukkit.getName();
            return (name == null || name.isBlank()) ? "Paper" : name;
        } catch (Throwable ignored) {
            return "Paper";
        }
    }

    private static String safePluginVersion(String name) {
        try {
            Plugin p = Bukkit.getPluginManager().getPlugin(name);
            if (p != null && p.getPluginMeta() != null) {
                return p.getPluginMeta().getVersion();
            }
        } catch (Throwable ignored) {
            // Fall through
        }
        return "5.14.x";
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, ServerPlatformProfile.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
