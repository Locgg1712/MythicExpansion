package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.weapon.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static dev.mythicexpansion.modules.weapon.WeaponTriggerType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class WeaponContractTest {
    private static final Path PACK = Path.of("packs/amethyst-spear");
    private static final Path WEAPONS = PACK.resolve("MythicExpansion/weapons");
    private final AtomicLong now = new AtomicLong(1000);
    private final WeaponCooldownManager cd = new WeaponCooldownManager(now::get);
    private final UUID a = new UUID(0, 1), b = new UUID(0, 2);

    @Test
    void perFormLabelsAndCooldownsKeepTheDefaultBindingIndependent() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
                weapons:
                  Orb:
                    forms: [BASE, DRAGON]
                    triggers:
                      RIGHT_CLICK:
                        displayName: Ward
                        skill: Ward
                        forms:
                          dragon: {skill: Fire, cooldownGroup: flame, displayName: Breath}
                """);
        var registry = new WeaponRegistry(null, null);
        assertEquals(1, registry.loadFromConfiguration(yaml, 350, 20));
        var binding = registry.getById("Orb").orElseThrow().getBinding(RIGHT_CLICK);
        assertEquals("flame", binding.cooldownGroup("DRAGON"));
        assertEquals("Breath", binding.displayName("DRAGON"));
        assertEquals("", binding.cooldownGroup("BASE"));
        assertEquals("Ward", binding.displayName("BASE"));
        cd.setCooldown(a, "Orb", RIGHT_CLICK, "flame", 2);
        cd.setCooldown(a, "Orb", RIGHT_CLICK, 5);
        now.addAndGet(2000);
        assertEquals(0, cd.getRemainingSeconds(a, "Orb", RIGHT_CLICK, "flame"));
        assertEquals(3, cd.getRemainingSeconds(a, "Orb", RIGHT_CLICK));
    }

    @Test
    void sneakPairsCannotCrossWeaponsOrSurviveGestureReset() {
        assertFalse(cd.recordSneakPress(a, "Axe", 350));
        assertFalse(cd.recordSneakPress(a, "Orb", 350));
        assertTrue(cd.recordSneakPress(a, "Orb", 350));
        for (UUID id : List.of(a, b)) {
            cd.startHoldShift(id, "Orb");
            assertFalse(cd.recordSneakPress(id, "Orb", 350));
        }
        cd.cancelGestures(a);
        assertNull(cd.getHoldState(a));
        assertNotNull(cd.getHoldState(b));
        assertFalse(cd.recordSneakPress(a, "Orb", 350));
        cd.setCooldown(b, "Orb", RIGHT_CLICK, 5);
        cd.clearGestures();
        assertNull(cd.getHoldState(b));
        assertFalse(cd.recordSneakPress(b, "Orb", 350));
        assertTrue(cd.isOnCooldown(b, "Orb", RIGHT_CLICK));
    }

    private WeaponRegistry loadPack() {
        var registry = new WeaponRegistry(null, null);
        assertEquals(2, registry.loadFromDirectory(WEAPONS, 350, 20));
        return registry;
    }

    @ParameterizedTest
    @CsvSource({
        "LEFT_CLICK,Strike_Melee,0.45,Strike_Ranged,0.55",
        "RIGHT_CLICK,CrystalLance_Melee,4,CrystalLance_Ranged,4.5",
        "SHIFT_LEFT_CLICK,ShardBreaker_Melee,7,ShardBreaker_Ranged,7.5",
        "SHIFT_RIGHT_CLICK,Judgment,18,Judgment,18",
        "DOUBLE_SHIFT,VioletTempest_Melee,6,VioletTempest_Ranged,6.5",
        "HOLD_SHIFT,TwinForm,1,TwinForm,1"
    })
    void packBindsBothFormsToExistingSkills(WeaponTriggerType input, String melee, double m, String ranged, double r)
            throws Exception {
        var yaml = new YamlConfiguration();
        yaml.load(PACK.resolve("MythicMobs/Skills/AmethystSpearSkills.yml").toFile());
        for (var weapon : loadPack().listAll()) {
            var binding = weapon.getBinding(input);
            assertNotNull(binding, weapon.id());
            for (var form : List.of("MELEE", "RANGED")) {
                String key = "AmethystSpear_" + (form.equals("MELEE") ? melee : ranged);
                assertEquals(key, binding.resolveSkill(form));
                assertFalse(yaml.getStringList(key + ".Skills").isEmpty(), "Missing skill " + key);
                assertEquals(weapon.noCooldown() ? 0 : form.equals("MELEE") ? m : r, binding.resolveCooldown(form));
            }
        }
    }

    @Test
    void normalItemsNeverResolveToTestVariantEvenIfRegistrationOrderChanges() {
        var registry = loadPack();
        var normal = registry.getById("AmethystSpear").orElseThrow();
        var debug = registry.getById("AmethystSpear_NoCool").orElseThrow();
        for (var first : List.of(normal, debug)) {
            var index = new WeaponRegistry(null, null);
            index.register(first);
            index.register(first == normal ? debug : normal);
            for (String id : normal.formItemsAdderIds().values())
                assertSame(normal, index.resolveByItemsAdderId(id).orElseThrow(), id);
            assertSame(debug, index.resolveByItemsAdderId("amethyst_spear:amethyst_spear_nocool").orElseThrow());
        }
    }

    @Test
    void malformedReloadDoesNotPublishHalfAPack(@TempDir Path dir) throws Exception {
        var registry = loadPack();
        Path valid = dir.resolve("a.yml");
        Files.writeString(valid, "weapons:\n  Replacement:\n    mythicItem: NewId\n");
        Path invalid = dir.resolve("b.yml");
        Files.writeString(invalid, "weapons: [broken");
        registry.loadFromDirectory(dir, 350, 20);
        assertTrue(registry.lastLoadError().orElseThrow().contains("b.yml"));
        assertTrue(registry.getById("AmethystSpear").isPresent());
        assertTrue(registry.resolveByMythicType("NewId").isEmpty());
        Files.delete(invalid);
        assertEquals(1, registry.loadFromDirectory(dir, 350, 20));
        assertTrue(registry.lastLoadError().isEmpty());
        assertTrue(registry.getById("AmethystSpear").isEmpty());
        assertTrue(registry.resolveByMythicType("NewId").isPresent());
    }

    @ParameterizedTest
    @CsvSource({
        "LEFT_CLICK_AIR,false,HAND,LEFT_CLICK", "LEFT_CLICK_BLOCK,false,HAND,LEFT_CLICK",
        "RIGHT_CLICK_AIR,false,HAND,RIGHT_CLICK", "RIGHT_CLICK_BLOCK,false,HAND,RIGHT_CLICK",
        "LEFT_CLICK_AIR,true,HAND,SHIFT_LEFT_CLICK", "LEFT_CLICK_BLOCK,true,HAND,SHIFT_LEFT_CLICK",
        "RIGHT_CLICK_AIR,true,HAND,SHIFT_RIGHT_CLICK", "RIGHT_CLICK_BLOCK,true,HAND,SHIFT_RIGHT_CLICK",
        "RIGHT_CLICK_AIR,true,OFF_HAND,", "LEFT_CLICK_BLOCK,false,OFF_HAND,", "PHYSICAL,false,HAND,"
    })
    void oneDispatchPerMainHandEvent(Action action, boolean sneaking, EquipmentSlot slot, WeaponTriggerType expected) {
        var weapon = loadPack().getById("AmethystSpear").orElseThrow();
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(player.isSneaking()).thenReturn(sneaking);
        var event = mock(PlayerInteractEvent.class);
        when(event.getHand()).thenReturn(slot);
        when(event.getPlayer()).thenReturn(player);
        when(event.getAction()).thenReturn(action);
        var registry = mock(WeaponRegistry.class);
        when(registry.resolveItem(null)).thenReturn(Optional.of(weapon));
        var engine = mock(WeaponSkillEngine.class);
        new WeaponTriggerListener(null, registry, cd, engine).onInteract(event);
        if (expected == null) {
            verifyNoInteractions(engine, registry);
            verify(event, never()).setCancelled(anyBoolean());
        } else {
            verify(engine).trigger(player, weapon, expected);
            verifyNoMoreInteractions(engine);
            verify(event).setCancelled(true);
        }
    }

    @Test
    void reloadResetsGesturesButPreservesCooldownAndDisableClearsAllIndexes() {
        var registry = loadPack();
        cd.setCooldown(a, "spear", LEFT_CLICK, 1);
        cd.startHoldShift(a, "spear");
        cd.recordSneakPress(a, 350);
        new WeaponTriggerListener(null, registry, cd, null).stopHoldTask();
        assertNull(cd.getHoldState(a));
        assertFalse(cd.recordSneakPress(a, 350));
        assertTrue(cd.isOnCooldown(a, "spear", LEFT_CLICK));
        registry.clear();
        assertTrue(registry.listAll().isEmpty());
        assertTrue(registry.resolveByMythicType("AmethystSpear").isEmpty());
        assertTrue(registry.resolveByItemsAdderId("amethyst_spear:amethyst_spear_melee").isEmpty());
    }

    @Test
    void exactCooldownBoundaryAndIndependentPlayersWeaponsAndKeys() {
        cd.setCooldown(a, "spear", LEFT_CLICK, .45);
        now.addAndGet(449);
        assertEquals(.001, cd.getRemainingSeconds(a, "spear", LEFT_CLICK));
        assertFalse(cd.isOnCooldown(a, "spear", RIGHT_CLICK));
        assertFalse(cd.isOnCooldown(a, "bow", LEFT_CLICK));
        assertFalse(cd.isOnCooldown(b, "spear", LEFT_CLICK));
        now.incrementAndGet();
        assertFalse(cd.isOnCooldown(a, "spear", LEFT_CLICK));
        now.decrementAndGet();
        assertFalse(cd.isOnCooldown(a, "spear", LEFT_CLICK), "Expired cooldown was not removed");
    }

    @Test
    void invalidGesturesAndClockRollbackDoNotGrantAnAction() {
        assertFalse(cd.recordSneakPress(null, 350));
        assertFalse(cd.recordSneakPress(a, 350));
        now.decrementAndGet();
        assertFalse(cd.recordSneakPress(a, 350));
        cd.startHoldShift(a, "spear");
        assertEquals(-1, cd.tickHoldShift(a, 1, 0));
        assertEquals(0, cd.getHoldState(a).ticksHeld());
        cd.setCooldown(a, "spear", RIGHT_CLICK, 1);
        cd.setCooldown(a, "spear", RIGHT_CLICK, 0);
        assertTrue(cd.isOnCooldown(a, "spear", RIGHT_CLICK));
    }

    @Test
    void gesturesConsumeOnePairAndStopAfterTheFirstCompletedHold() {
        assertFalse(cd.recordSneakPress(a, 350));
        now.addAndGet(350);
        assertTrue(cd.recordSneakPress(a, 350));
        assertFalse(cd.recordSneakPress(a, 350));
        now.addAndGet(351);
        assertFalse(cd.recordSneakPress(a, 350));
        cd.startHoldShift(a, "spear");
        assertEquals(.95, cd.tickHoldShift(a, 19, 20));
        assertEquals(1, cd.tickHoldShift(a, 1, 20));
        assertTrue(cd.getHoldState(a).fired());
        assertEquals(-1, cd.tickHoldShift(a, 2, 20));
        cd.startHoldShift(b, "bow");
        assertEquals(1, cd.tickHoldShift(b, 25, 20));
        cd.cancelHoldShift(b);
        assertNull(cd.getHoldState(b));
    }

    @Test
    void disconnectClearsOnlyItsOwnStateAndShutdownClearsAll() {
        for (UUID id : List.of(a,b)) {
            cd.recordSneakPress(id, 350);
            cd.setCooldown(id, "spear", RIGHT_CLICK, 1);
            cd.startHoldShift(id, "spear");
        }
        cd.clearPlayer(a);
        assertFalse(cd.isOnCooldown(a, "spear", RIGHT_CLICK));
        assertNull(cd.getHoldState(a));
        assertFalse(cd.recordSneakPress(a, 350));
        assertTrue(cd.isOnCooldown(b, "spear", RIGHT_CLICK));
        assertEquals("spear", cd.getHoldState(b).weaponId());
        assertTrue(cd.recordSneakPress(b, 350));
        cd.clearAll();
        assertNull(cd.getHoldState(b));
        assertFalse(cd.recordSneakPress(a, 350));
        assertFalse(cd.isOnCooldown(b, "spear", RIGHT_CLICK));
    }

    @Test
    void bindingCopiesInputsAndDistinguishesFreeOverrideFromMissingOverride() {
        var skills = new HashMap<>(Map.of(" ranged ", " Bow "));
        var cooldowns = new HashMap<>(Map.of("ranged", -1.0));
        var binding = new WeaponSkillBinding(" Sword ", skills, 2, cooldowns, " ", true);
        skills.clear();
        cooldowns.clear();
        assertEquals("Bow", binding.resolveSkill("RANGED"));
        assertEquals(0, binding.resolveCooldown(" RANGED "));
        assertEquals("Sword", binding.displayName());
        assertEquals("Slash", new WeaponSkillBinding("Sword", null, 1, null, " Slash ", true).displayName());
        assertEquals("Sword", binding.resolveSkill(null));
        assertEquals(2, binding.resolveCooldown(null));
        assertEquals(2, binding.resolveCooldown("other"));
        assertThrows(UnsupportedOperationException.class, () -> binding.formSkills().clear());
        assertThrows(UnsupportedOperationException.class, () -> binding.formCooldowns().clear());
    }
}
