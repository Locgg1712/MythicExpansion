package dev.mythicexpansion.v32;

import dev.mythicexpansion.core.compat.AttributeCompat;
import dev.mythicexpansion.core.compat.DataComponentBridge;
import dev.mythicexpansion.core.compat.McVersion;
import dev.mythicexpansion.core.compat.ServerPlatformProfile;
import dev.mythicexpansion.core.registry.CompatibilityLevel;
import dev.mythicexpansion.core.registry.ComponentDescriptor;
import org.bukkit.attribute.Attribute;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Mc26MultiVersionCompatTest {

    @Test
    void mcVersionParsesAll26xAndLegacyStrings() {
        McVersion v2612 = McVersion.parse("26.1.2.build.74-stable");
        assertEquals(26, v2612.major());
        assertEquals(1, v2612.minor());
        assertEquals(2, v2612.patch());
        assertEquals("build.74-stable", v2612.qualifier());
        assertEquals("26.1.2", v2612.shortLabel());
        assertTrue(v2612.isMc26Family());
        assertTrue(v2612.isMc26OrNewer());
        assertTrue(v2612.isAtLeast(26, 1, 2));
        assertFalse(v2612.isAtLeast(26, 2, 0));

        McVersion v262 = McVersion.parse("26.2.build.135-stable");
        assertEquals(26, v262.major());
        assertEquals(2, v262.minor());
        assertEquals(0, v262.patch());
        assertEquals("26.2", v262.shortLabel());

        McVersion v263 = McVersion.parse("26.3-R0.1-SNAPSHOT");
        assertEquals("26.3", v263.shortLabel());
        assertTrue(v263.isAtLeast(26, 3, 0));

        McVersion v2641 = McVersion.parse("26.4.1.build.90-beta");
        assertEquals(26, v2641.major());
        assertEquals(4, v2641.minor());
        assertEquals(1, v2641.patch());
        assertEquals("26.4.1", v2641.shortLabel());
        assertTrue(v2641.isAtLeast(26, 4, 0));

        McVersion v265 = McVersion.parse("26.5-rc-1");
        assertEquals(26, v265.major());
        assertEquals(5, v265.minor());
        assertEquals("26.5", v265.shortLabel());
        assertTrue(v265.isMc26Family());

        McVersion legacy = McVersion.parse("1.21.11-R0.1-SNAPSHOT");
        assertEquals(1, legacy.major());
        assertEquals(21, legacy.minor());
        assertEquals(11, legacy.patch());
        assertTrue(legacy.isMc121Family());
        assertTrue(legacy.isSupported121Branch());
        assertFalse(legacy.isMc26Family());
        assertFalse(legacy.isMc26OrNewer());

        McVersion v1218 = McVersion.parse("1.21.8-R0.1-SNAPSHOT");
        assertTrue(v1218.isMc121Family());
        assertTrue(v1218.isSupported121Branch());

        McVersion v1214 = McVersion.parse("1.21.4-R0.1-SNAPSHOT");
        assertTrue(v1214.isMc121Family());
        assertTrue(v1214.isSupported121Branch());

        McVersion v1211 = McVersion.parse("1.21.1-R0.1-SNAPSHOT");
        assertTrue(v1211.isMc121Family());
        assertFalse(v1211.isSupported121Branch());

        assertTrue(McVersion.parse("").isUnknown());
        assertTrue(McVersion.parse(null).isUnknown());
        assertEquals("1.21.11", McVersion.UNKNOWN.shortLabel());
    }

    @Test
    void serverPlatformProfileDetectsHeadlessAndFormatsDiagnostics() {
        ServerPlatformProfile detected = ServerPlatformProfile.detect();
        assertEquals("Offline", detected.serverBrand());
        assertEquals(16, detected.dataComponents().size());
        assertTrue(detected.shortSummary().startsWith("MC "));
        assertEquals(3, detected.diagnosticLines().size());

        ServerPlatformProfile custom = ServerPlatformProfile.fromValues(
                McVersion.parse("26.4.1.build.90-beta"),
                "Folia",
                true,
                "5.14.0",
                true,
                true,
                true,
                true,
                true,
                Map.of("MaxStackSize", true, "AttackRange", false)
        );
        assertEquals("MC 26.4.1 / Folia / MythicMobs 5.14.0", custom.shortSummary());
        assertEquals(1, custom.supportedDataComponentCount());
        List<String> lines = custom.diagnosticLines();
        assertTrue(lines.get(0).contains("26.4.1"));
        assertTrue(lines.get(1).contains("folia=true"));
        assertTrue(lines.get(2).contains("AttackRange"));
    }

    @Test
    void dataComponentBridgeProbesAll16KeysCleanly() {
        Map<String, Boolean> probed = DataComponentBridge.probeSupportedComponents();
        assertEquals(16, probed.size());
        assertTrue(probed.containsKey("CustomModelData"));
        assertTrue(probed.containsKey("MaxStackSize"));
        assertTrue(probed.containsKey("MaxDamage"));
        assertTrue(probed.containsKey("Unbreakable"));
        assertTrue(probed.containsKey("EnchantmentGlintOverride"));
        assertTrue(probed.containsKey("Consumable"));
        assertTrue(probed.containsKey("AttackRange"));
        assertTrue(probed.containsKey("BreakSound"));
        assertTrue(probed.containsKey("BlocksAttacks"));
        assertTrue(probed.containsKey("DeathProtection"));
        assertTrue(probed.containsKey("Equippable"));
        assertTrue(probed.containsKey("Tool"));
        assertTrue(probed.containsKey("Weapon"));
        assertTrue(probed.containsKey("HideTooltip"));
        assertTrue(probed.containsKey("Rarity"));
        assertTrue(probed.containsKey("FireResistant"));
        assertTrue(DataComponentBridge.countSupportedComponents() >= 7,
                "At least the 7 ItemMeta-backed components must always be supported");
    }

    @Test
    void attributeCompatResolvesAliasesAndHandlesUnknownSafely() {
        assertEquals("attack_damage", AttributeCompat.canonicalKey("ATTACK_DAMAGE"));
        assertEquals("attack_damage", AttributeCompat.canonicalKey("generic_attack_damage"));
        assertEquals("max_health", AttributeCompat.canonicalKey("minecraft:health"));
        assertEquals("scale", AttributeCompat.canonicalKey("SCALE"));
        assertEquals("custom_new_attr", AttributeCompat.canonicalKey("minecraft:custom-new attr"));
        assertEquals("", AttributeCompat.canonicalKey(""));
        assertEquals("", AttributeCompat.canonicalKey(null));
        assertNull(AttributeCompat.resolve("non_existent_custom_attr_xyz"));
        assertNull(AttributeCompat.resolve(""));
        assertNull(AttributeCompat.resolve(null));
    }

    @Test
    void multiVersionArchitectureGuardsPass() throws IOException {
        String dialogEngine = Files.readString(
                Path.of("src/main/java/dev/mythicexpansion/modules/dialog/DialogEngine.java"), StandardCharsets.UTF_8);
        assertFalse(dialogEngine.contains("io.papermc.paper.dialog"),
                "DialogEngine must not directly reference io.papermc.paper.dialog.*");

        String itemEngine = Files.readString(
                Path.of("src/main/java/dev/mythicexpansion/modules/item/ItemAttributeEngine.java"), StandardCharsets.UTF_8);
        assertFalse(itemEngine.contains("io.papermc.paper.datacomponent"),
                "ItemAttributeEngine must delegate Data Components to DataComponentBridge");

        String pluginYml = Files.readString(Path.of("src/main/resources/plugin.yml"), StandardCharsets.UTF_8);
        assertTrue(pluginYml.contains("api-version: '1.21'"),
                "plugin.yml must keep api-version: '1.21' for broad 26.x loading");
        assertTrue(pluginYml.contains("folia-supported: true"));

        ComponentDescriptor desc = new ComponentDescriptor(
                ComponentDescriptor.ComponentType.MECHANIC,
                "mxCompatSample",
                List.of(),
                "compat-test",
                CompatibilityLevel.FULL,
                "sample",
                ""
        );
        assertEquals("26.x", desc.maxMinecraft());
    }
}
