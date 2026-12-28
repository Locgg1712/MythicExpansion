package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MxCommonMechanics;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.adapters.AbstractWorld;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone332SoundContractTest {

    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    private static MythicLineConfig mockLineConfig(Map<String, String> values) {
        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), anyString())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return values.get(k);
                }
            }
            return call.getArgument(1);
        });
        when(cfg.getBoolean(any(String[].class), anyBoolean())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return Boolean.parseBoolean(values.get(k));
                }
            }
            return call.getArgument(1);
        });
        return cfg;
    }

    private static PackValidatorEngine validator() {
        return new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(variables()));
    }

    @Test
    void parseSoundSpecHandlesLegacyCustomNamespacedAndInvalidIds() {
        var legacy = MxCommonMechanics.parseSoundSpec("ENTITY_BLAZE_SHOOT");
        assertTrue(legacy.valid());
        assertEquals("minecraft", legacy.namespace());
        assertEquals("entity.blaze.shoot", legacy.path());
        assertEquals("minecraft:entity.blaze.shoot", legacy.canonicalId());
        assertFalse(legacy.customNamespace());
        assertEquals("entity.blaze.shoot", MxCommonMechanics.parseSoundName("ENTITY_BLAZE_SHOOT"));
        assertEquals(NamespacedKey.minecraft("entity.blaze.shoot"), legacy.toNamespacedKey());

        var custom = MxCommonMechanics.parseSoundSpec("shadowmancer:shadow_burst_cast");
        assertTrue(custom.valid());
        assertEquals("shadowmancer", custom.namespace());
        assertEquals("shadow_burst_cast", custom.path());
        assertEquals("shadowmancer:shadow_burst_cast", custom.canonicalId());
        assertTrue(custom.customNamespace());
        assertEquals("shadowmancer:shadow_burst_cast", MxCommonMechanics.parseSoundName("shadowmancer:shadow_burst_cast"));
        assertEquals(new NamespacedKey("shadowmancer", "shadow_burst_cast"), custom.toNamespacedKey());

        var quotedCustom = MxCommonMechanics.parseSoundSpec("\"shadowmancer:shadow_burst_cast\"");
        assertTrue(quotedCustom.valid());
        assertEquals("shadowmancer:shadow_burst_cast", quotedCustom.canonicalId());

        var vanillaNs = MxCommonMechanics.parseSoundSpec("minecraft:entity.player.levelup");
        assertTrue(vanillaNs.valid());
        assertEquals("minecraft", vanillaNs.namespace());
        assertEquals("entity.player.levelup", vanillaNs.path());
        assertEquals("minecraft:entity.player.levelup", vanillaNs.canonicalId());
        assertFalse(vanillaNs.customNamespace());
        assertEquals("minecraft:entity.player.levelup", MxCommonMechanics.parseSoundName("minecraft:entity.player.levelup"));

        var dottedVanilla = MxCommonMechanics.parseSoundSpec("entity.experience_orb.pickup");
        assertTrue(dottedVanilla.valid());
        assertEquals("minecraft", dottedVanilla.namespace());
        assertEquals("entity.experience_orb.pickup", dottedVanilla.path());
        assertEquals("entity.experience_orb.pickup", MxCommonMechanics.parseSoundName("entity.experience_orb.pickup"));

        var blank = MxCommonMechanics.parseSoundSpec("  ");
        assertTrue(blank.valid());
        assertEquals("entity.experience_orb.pickup", blank.path());

        var extraColon = MxCommonMechanics.parseSoundSpec("bad:key:extra");
        assertFalse(extraColon.valid());
        assertNotNull(extraColon.error());
        assertFalse(extraColon.error().isBlank());
        assertNull(extraColon.toNamespacedKey());

        var spaceInPath = MxCommonMechanics.parseSoundSpec("shadowmancer:bad key");
        assertFalse(spaceInPath.valid());
        assertNotNull(spaceInPath.error());

        var unbalanced = MxCommonMechanics.parseSoundSpec("\"shadowmancer:unterminated");
        assertFalse(unbalanced.valid());
        assertNotNull(unbalanced.error());
    }

    @Test
    void mxSoundMechanicPlaysCustomStringVanillaEnumAndHandlesInvalidWithoutThrowing() {
        World world = mock(World.class);
        Location loc = new Location(world, 1.0, 64.0, 2.0);
        AbstractWorld absWorld = mock(AbstractWorld.class);
        when(absWorld.getName()).thenReturn("world");
        AbstractLocation absLoc = mock(AbstractLocation.class);
        when(absLoc.getWorld()).thenReturn(absWorld);
        when(absLoc.getX()).thenReturn(1.0);
        when(absLoc.getY()).thenReturn(64.0);
        when(absLoc.getZ()).thenReturn(2.0);

        List<String> loggedWarnings = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { loggedWarnings.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });

        SkillMetadata meta = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);

        try (var ignoredRegistry = HeadlessRegistrySupport.installFakeRegistryAccess();
             var adapter = mockStatic(io.lumine.mythic.bukkit.BukkitAdapter.class)) {
            adapter.when(() -> io.lumine.mythic.bukkit.BukkitAdapter.adapt(absLoc)).thenReturn(loc);

            // 1. Custom namespaced sound calls String overload verbatim.
            var customMech = new MxCommonMechanics.MxSoundMechanic(
                    variables(),
                    mockLineConfig(Map.of("sound", "shadowmancer:shadow_burst_cast", "volume", "0.95", "pitch", "1.0")),
                    logger,
                    key -> fail("Custom namespaced sound should not query vanilla registry: " + key)
            );
            SkillResult customResult = customMech.castAtLocation(meta, absLoc);
            assertEquals(SkillResult.SUCCESS, customResult);
            verify(world).playSound(any(Location.class), eq("shadowmancer:shadow_burst_cast"), eq(0.95f), eq(1.0f));

            // 2. Vanilla sound found in lookup uses Sound overload.
            Sound fakeBlaze = HeadlessRegistrySupport.fakeEntry(
                    Sound.class, "sound", NamespacedKey.minecraft("entity.blaze.shoot"));
            var vanillaMech = new MxCommonMechanics.MxSoundMechanic(
                    variables(),
                    mockLineConfig(Map.of("sound", "ENTITY_BLAZE_SHOOT")),
                    logger,
                    key -> NamespacedKey.minecraft("entity.blaze.shoot").equals(key) ? fakeBlaze : null
            );
            assertEquals(SkillResult.SUCCESS, vanillaMech.castAtLocation(meta, absLoc));
            verify(world).playSound(any(Location.class), same(fakeBlaze), eq(1.0f), eq(1.0f));

            // 3. Vanilla sound missing from lookup falls back cleanly to String overload.
            var fallbackMech = new MxCommonMechanics.MxSoundMechanic(
                    variables(),
                    mockLineConfig(Map.of("sound", "minecraft:entity.player.levelup")),
                    logger,
                    key -> null
            );
            assertEquals(SkillResult.SUCCESS, fallbackMech.castAtLocation(meta, absLoc));
            verify(world).playSound(any(Location.class), eq("minecraft:entity.player.levelup"), eq(1.0f), eq(1.0f));

            // 4. Invalid sound returns INVALID_CONFIG, logs warning, and does not throw.
            var invalidMech = new MxCommonMechanics.MxSoundMechanic(
                    variables(),
                    mockLineConfig(Map.of("sound", "bad:key:extra")),
                    logger,
                    key -> null
            );
            SkillResult invalidResult = assertDoesNotThrow(() -> invalidMech.castAtLocation(meta, absLoc));
            assertEquals(SkillResult.INVALID_CONFIG, invalidResult);
            assertTrue(loggedWarnings.stream().anyMatch(m -> m.contains("bad:key:extra")),
                    "Expected warning mentioning bad:key:extra, got: " + loggedWarnings);

            // 5. IllegalArgumentException from Bukkit playSound is caught cleanly so follow-up mechanics run.
            doThrow(new IllegalArgumentException("bad sound key"))
                    .when(world).playSound(any(Location.class), eq("shadowmancer:throws"), anyFloat(), anyFloat());
            var throwingMech = new MxCommonMechanics.MxSoundMechanic(
                    variables(),
                    mockLineConfig(Map.of("sound", "shadowmancer:throws")),
                    logger,
                    key -> null
            );
            assertEquals(SkillResult.INVALID_CONFIG,
                    assertDoesNotThrow(() -> throwingMech.castAtLocation(meta, absLoc)));
        }
    }

    @Test
    void validatorSharesSoundRulesAndReportsSkillNameAndBadValue(@TempDir Path root) throws IOException {
        Path skillsDir = root.resolve("MythicMobs/Skills");
        Files.createDirectories(skillsDir);
        Files.writeString(skillsDir.resolve("SoundsTest.yml"), """
                ValidSoundSkill:
                  Skills:
                    - mxSound{sound=shadowmancer:shadow_burst_cast;volume=0.9;pitch=1.0} @self
                    - mxSound{sound=ENTITY_BLAZE_SHOOT;volume=1.0} @self
                    - mxSound{sound=minecraft:entity.player.levelup} @self
                    - mxSound{sound=<mx.var.sfx>} @self
                BrokenSoundSkill:
                  Skills:
                    - mxSound{sound=bad:key:extra;volume=1.0} @self
                """);

        var report = validator().validateDirectory(root);
        assertEquals(1, report.errors().size(), "Expected exactly 1 sound error, got: " + report.errors());
        var err = report.errors().get(0);
        assertEquals(PackValidatorEngine.Severity.ERROR, err.severity());
        assertTrue(err.message().contains("BrokenSoundSkill"), "Missing skill name in error: " + err.message());
        assertTrue(err.message().contains("bad:key:extra"), "Missing offending sound ID in error: " + err.message());
    }
}
