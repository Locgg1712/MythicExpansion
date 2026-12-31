package dev.mythicexpansion.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCastResult;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillBinding;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Contract test verifying The Watcher's Shield class pack loads cleanly into MythicExpansion's
 * {@link WeaponRegistry}, passes {@link PackValidatorEngine} with zero errors, supports
 * single-use Ward early release and stack-scaled discharge, and ships valid ZIP audio/metadata.
 */
@Tag("contract")
class WatchersShieldClassPackContractTest {

    private static final Path PACK_DIR = Path.of("packs/watchers-shield");

    private static AuraEngine.AuraConfig aura(String name, int durationTicks, int maxStacks, String onEnd, String onTerminate) {
        return new AuraEngine.AuraConfig(
                name, durationTicks, 10, maxStacks, 0,
                "", "", onEnd, "", onTerminate,
                false, false, false,
                "", "", "", false, false,
                Set.of(), Map.of(), "", "", "", "", "", "", "",
                "", 0.0, false
        );
    }

    @Test
    void loadsWatchersShieldWithBothFormsAllSixTriggersEarlyReleaseAndItemsAdderIds() {
        WeaponRegistry registry = new WeaponRegistry(null, Logger.getLogger("WatchersShieldContractTest"));
        int loaded = registry.loadFromFile(
                PACK_DIR.resolve("MythicExpansion/weapons/watchers_shield.yml"),
                350L,
                20
        );
        assertEquals(2, loaded);

        WeaponDefinition main = registry.getById("WatchersShield").orElseThrow();
        assertEquals("NETHERITE_SWORD", main.fallbackMaterial());
        assertFalse(main.noCooldown());
        assertTrue(main.mythicItemIds().contains("WatchersShield"));
        assertTrue(main.itemsAdderIds().contains("watchers_shield:eldritch_gauntlet"));
        assertEquals("watchers_shield:eldritch_gauntlet", main.getItemModelForForm("WARDEN"));
        assertEquals("watchers_shield:eldritch_gauntlet_rift", main.getItemModelForForm("RIFT"));

        for (WeaponTriggerType trigger : WeaponTriggerType.values()) {
            assertNotNull(main.getBinding(trigger), "Missing trigger binding: " + trigger);
        }
        assertEquals("WS_Perihelion", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("WARDEN"));
        assertEquals("WS_RiftRipper_Thrust", main.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("RIFT"));
        WeaponSkillBinding rmb = main.getBinding(WeaponTriggerType.RIGHT_CLICK);
        assertEquals("WS_EldritchWard", rmb.resolveSkill("WARDEN"));
        assertTrue(rmb.hasEarlyRelease());
        assertEquals("WS_Ward_ToggleOff", rmb.releaseSkill());
        assertEquals("ws_ward_active", rmb.releaseAura());
        assertEquals("WS_Singularity", main.getBinding(WeaponTriggerType.SHIFT_LEFT_CLICK).resolveSkill("WARDEN"));
        assertEquals("WS_GazeOfTheLurker", main.getBinding(WeaponTriggerType.DOUBLE_SHIFT).resolveSkill("WARDEN"));
        assertEquals("WS_RiftRipper_Toggle", main.getBinding(WeaponTriggerType.HOLD_SHIFT).resolveSkill("WARDEN"));
        assertEquals("WS_Awakening", main.getBinding(WeaponTriggerType.SHIFT_RIGHT_CLICK).resolveSkill("WARDEN"));

        WeaponDefinition noCool = registry.getById("WatchersShield_NoCool").orElseThrow();
        assertTrue(noCool.noCooldown());
        assertTrue(noCool.itemsAdderIds().contains("watchers_shield:eldritch_gauntlet_nocool"));
        WeaponSkillBinding ncRmb = noCool.getBinding(WeaponTriggerType.RIGHT_CLICK);
        assertTrue(ncRmb.hasEarlyRelease());
        assertEquals("WS_Ward_ToggleOff", ncRmb.releaseSkill());
        assertEquals("ws_ward_active", ncRmb.releaseAura());
    }

    @Test
    void validatesWatchersShieldPackWithZeroPackValidatorErrors() {
        PackValidatorEngine validator = new PackValidatorEngine();
        PackValidatorEngine.ValidationReport report = validator.validateDirectory(PACK_DIR);
        assertFalse(report.hasErrors(), "Unexpected PackValidatorEngine errors:\n"
                + String.join("\n", report.errors().stream().map(PackValidatorEngine.ValidationIssue::format).toList()));
        assertTrue(report.discoveredSkills().contains("WS_ShieldReturn_Resonance"));
        assertTrue(report.discoveredSkills().contains("WS_ShieldHud_Update"));
        assertTrue(report.discoveredSkills().contains("WS_Perihelion"));
        assertTrue(report.discoveredSkills().contains("WS_EldritchWard"));
        assertTrue(report.discoveredSkills().contains("WS_Ward_ToggleOff"));
        assertTrue(report.discoveredSkills().contains("WS_Ward_CancelCleanup"));
        assertTrue(report.discoveredSkills().contains("WS_Singularity"));
        assertTrue(report.discoveredSkills().contains("WS_Singularity_Pair34"));
        assertTrue(report.discoveredSkills().contains("WS_GazeOfTheLurker"));
        assertTrue(report.discoveredSkills().contains("WS_RiftRipper_Toggle"));
        assertTrue(report.discoveredSkills().contains("WS_RiftRipper_Thrust"));
        assertTrue(report.discoveredSkills().contains("WS_Awakening"));
    }

    @Test
    void noWhitespaceInsideBracesAndNoAtTargetOnAoECallbacks() throws Exception {
        Path skillsFile = PACK_DIR.resolve("MythicMobs/Skills/WatchersShieldSkills.yml");
        assertTrue(Files.isRegularFile(skillsFile), "Missing WatchersShieldSkills.yml");
        Pattern bracePattern = Pattern.compile("\\{[^}]*\\}");
        List<String> wsViolations = new ArrayList<>();
        List<String> targetViolations = new ArrayList<>();
        List<String> lines = Files.readAllLines(skillsFile);
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (!trimmed.startsWith("- ")) {
                continue;
            }
            if (trimmed.contains("@target")) {
                targetViolations.add("L" + (i + 1) + ": " + trimmed);
            }
            Matcher matcher = bracePattern.matcher(trimmed);
            while (matcher.find()) {
                String block = matcher.group();
                if (block.chars().anyMatch(Character::isWhitespace)) {
                    wsViolations.add("L" + (i + 1) + ": " + block);
                }
            }
        }
        assertTrue(wsViolations.isEmpty(), "Whitespace inside {...} breaks MythicMobs 5.14.0: " + wsViolations);
        assertTrue(targetViolations.isEmpty(), "@target inside AoE callbacks drops targets: " + targetViolations);
    }

    @Test
    void wardEarlyReleaseAndStackFormulaAndSlotBitmasksMatchSpec() {
        WeaponRegistry registry = new WeaponRegistry(null, Logger.getLogger("WatchersShieldContractTest"));
        registry.loadFromFile(PACK_DIR.resolve("MythicExpansion/weapons/watchers_shield.yml"), 350L, 20);
        WeaponDefinition weapon = registry.getById("WatchersShield").orElseThrow();

        AtomicLong clock = new AtomicLong(1_000L);
        List<String> hooks = new ArrayList<>();
        MetaSkillParameterService svc = mock(MetaSkillParameterService.class);
        Mockito.doAnswer(inv -> {
            hooks.add(inv.getArgument(0, String.class));
            return true;
        }).when(svc).invokeSkill(
                Mockito.anyString(),
                Mockito.nullable(SkillMetadata.class),
                Mockito.nullable(AbstractEntity.class),
                Mockito.nullable(AbstractLocation.class),
                Mockito.anyMap(),
                Mockito.anyBoolean(),
                Mockito.nullable(dev.mythicexpansion.core.context.OriginSpec.class)
        );
        AuraEngine auraEngine = new AuraEngine(null, null, svc, clock::get);
        WeaponCooldownManager cd = new WeaponCooldownManager(clock::get);
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cd, new VariableStore(), false);
        engine.setClockMillis(clock::get);
        engine.setAuraActiveChecker(auraEngine::hasAura);
        engine.setAuraTerminator((pid, a) -> auraEngine.removeAura(pid, a, true));

        UUID pid = UUID.randomUUID();
        UUID victim = UUID.randomUUID();
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(pid);
        when(player.getName()).thenReturn("WatcherTester");
        Server server = mock(Server.class);
        SkillMetadata meta = mock(SkillMetadata.class);
        when(meta.deepClone()).thenReturn(meta);

        engine.setSkillInvoker((p, skill, castId) -> {
            if ("WS_EldritchWard".equals(skill)) {
                auraEngine.applyAura(p.getUniqueId(), aura("ws_ward_active", 50, 1, "WS_Ward_Discharge", "WS_Ward_CancelCleanup"), meta, null);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "open");
            }
            if ("WS_Ward_ToggleOff".equals(skill)) {
                auraEngine.removeAura(p.getUniqueId(), "ws_ward_active", false);
                return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "close");
            }
            return new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "nope");
        });

        try (MockedStatic<Bukkit> bukkit = Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(() -> Bukkit.getEntity(pid)).thenReturn(player);

            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            clock.addAndGet(1_250L);
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            assertEquals(List.of("WS_Ward_Discharge"), hooks);
            assertEquals(WeaponCastResult.CastOutcome.ON_COOLDOWN, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            assertEquals(6.75, cd.getRemainingSeconds(pid, weapon.id(), WeaponTriggerType.RIGHT_CLICK, ""), 1e-6);

            clock.addAndGet(6_750L);
            assertEquals(WeaponCastResult.CastOutcome.ACCEPTED, engine.triggerDetailed(player, weapon, WeaponTriggerType.RIGHT_CLICK).outcome());
            hooks.clear();
            engine.cancelActiveReleases(pid);
            assertEquals(List.of("WS_Ward_CancelCleanup"), hooks);
        }

        VariableResolver resolver = new VariableResolver(new ExpressionEngine(128, 256, 32, 0.0), new VariableStore(), null);
        resolver.setAuraEngine(auraEngine);
        for (int i = 0; i < 5; i++) {
            auraEngine.applyAura(victim, aura("ws_ward_charge", 60, 5, "", ""), null, null);
        }
        VariableContext ctx = VariableContext.builder().casterId(pid).targetId(victim).build();
        int[] expected = {14, 18, 22, 26, 30, 34, 34};
        for (int hit = 0; hit <= 6; hit++) {
            if (hit > 0) {
                auraEngine.applyAura(pid, aura("ws_ward_charge", 60, 5, "", ""), null, null);
            }
            assertEquals(expected[hit], resolver.resolveDouble("14+4*min(5,<caster.mx.aura.stacks.ws_ward_charge>)", ctx, -1.0), 1e-6);
        }

        String[] slots = {"ws_s1_out", "ws_s2_out", "ws_s3_out", "ws_s4_out"};
        String freeExpr = "(1-<caster.mx.aura.has.ws_s1_out>)+(1-<caster.mx.aura.has.ws_s2_out>)+(1-<caster.mx.aura.has.ws_s3_out>)+(1-<caster.mx.aura.has.ws_s4_out>)";
        for (int mask = 0; mask < 16; mask++) {
            int busy = 0;
            for (int bit = 0; bit < 4; bit++) {
                auraEngine.removeAura(pid, slots[bit], true);
                if ((mask & (1 << bit)) != 0) {
                    auraEngine.applyAura(pid, aura(slots[bit], 70, 1, "", ""), null, null);
                    busy++;
                }
            }
            assertEquals(4 - busy, resolver.resolveInt(freeExpr, ctx, -1), "mask=" + mask);
        }
    }

    @Test
    void resourcePackAndItemsAdderZipsHaveValidSoundsOggsAndDualPackMcmeta() throws Exception {
        String skills = Files.readString(PACK_DIR.resolve("MythicMobs/Skills/WatchersShieldSkills.yml"), StandardCharsets.UTF_8);
        Set<String> usedSounds = new LinkedHashSet<>();
        Matcher soundMatcher = Pattern.compile("sound\\{(?:s|sound)=watchers_shield:([^;}]+)", Pattern.CASE_INSENSITIVE).matcher(skills);
        while (soundMatcher.find()) {
            usedSounds.add(soundMatcher.group(1));
        }
        assertTrue(usedSounds.size() >= 16, "Expected >=16 sound IDs, found: " + usedSounds.size());

        try (ZipFile rp = new ZipFile(PACK_DIR.resolve("resourcepack-final.zip").toFile())) {
            ZipEntry metaEntry = rp.getEntry("pack.mcmeta");
            assertNotNull(metaEntry, "pack.mcmeta missing at ZIP root");
            JsonObject packObj = JsonParser.parseString(new String(rp.getInputStream(metaEntry).readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("pack");
            assertEquals(46, packObj.get("pack_format").getAsInt());
            JsonArray minFmt = packObj.getAsJsonArray("min_format");
            JsonArray maxFmt = packObj.getAsJsonArray("max_format");
            assertTrue(minFmt.get(0).getAsInt() <= 46 && maxFmt.get(0).getAsInt() >= 98);

            verifySoundsInZip(rp, "assets/", usedSounds);
        }

        try (ZipFile ia = new ZipFile(PACK_DIR.resolve("ItemsAdder.zip").toFile())) {
            var entries = ia.entries();
            int count = 0;
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                assertTrue(name.startsWith("contents/"), "ItemsAdder entry must start with contents/: " + name);
                assertFalse(name.startsWith("contents/contents/"), "Double contents/ nesting detected: " + name);
                count++;
            }
            assertTrue(count >= 40, "Expected audio+model+texture entries in ItemsAdder.zip, found: " + count);
            verifySoundsInZip(ia, "contents/watchers_shield/resourcepack/assets/", usedSounds);
        }
    }

    private static void verifySoundsInZip(ZipFile zip, String prefix, Set<String> usedSounds) throws Exception {
        ZipEntry soundsEntry = zip.getEntry(prefix + "watchers_shield/sounds.json");
        assertNotNull(soundsEntry, "Missing sounds.json at " + prefix);
        JsonObject events = JsonParser.parseString(new String(zip.getInputStream(soundsEntry).readAllBytes(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (String id : usedSounds) {
            assertTrue(events.has(id), "Sound ID missing in sounds.json: " + id);
        }
        for (Map.Entry<String, JsonElement> e : events.entrySet()) {
            JsonArray arr = e.getValue().getAsJsonObject().getAsJsonArray("sounds");
            for (JsonElement s : arr) {
                String key = s.isJsonPrimitive() ? s.getAsString() : s.getAsJsonObject().get("name").getAsString();
                String[] parts = key.split(":", 2);
                ZipEntry ogg = zip.getEntry(prefix + parts[0] + "/sounds/" + parts[1] + ".ogg");
                assertNotNull(ogg, "Missing OGG file for sound " + key + " under " + prefix);
                byte[] header = zip.getInputStream(ogg).readNBytes(4);
                assertEquals("OggS", new String(header, StandardCharsets.US_ASCII), "Invalid OGG header: " + key);
            }
        }
    }
}
