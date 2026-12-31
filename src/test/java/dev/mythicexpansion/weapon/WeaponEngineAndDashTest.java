package dev.mythicexpansion.weapon;

import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.MxDashMechanic;
import dev.mythicexpansion.modules.weapon.MxFormMechanic;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WeaponEngineAndDashTest {

    @Test
    void loadsAmethystSpearPackYamlWithBothVariantsAndItemsAdderMappings() {
        Path yml = Path.of("packs/amethyst-spear/MythicExpansion/weapons/amethyst_spear.yml");
        WeaponRegistry registry = new WeaponRegistry(null, ItemsAdderBridge.disabled(null), null);
        int count = registry.loadFromFile(yml, 350L, 20);
        assertEquals(2, count);

        WeaponDefinition spear = registry.getById("AmethystSpear").orElseThrow();
        assertFalse(spear.noCooldown());
        assertEquals(List.of("MELEE", "RANGED"), spear.forms());
        assertEquals("MELEE", spear.defaultForm());
        assertEquals("amethyst_spear:amethyst_spear_melee", spear.getItemModelForForm("MELEE"));
        assertEquals("amethyst_spear:amethyst_spear_ranged", spear.getItemModelForForm("RANGED"));
        assertEquals("amethyst_spear:amethyst_spear_melee", spear.getItemsAdderIdForForm("MELEE"));
        assertEquals("amethyst_spear:amethyst_spear_ranged", spear.getItemsAdderIdForForm("RANGED"));

        assertTrue(registry.resolveByItemsAdderId("amethyst_spear:amethyst_spear_ranged").isPresent());
        assertTrue(registry.resolveByMythicType("AmethystSpear").isPresent());
        assertEquals(6, spear.bindings().size());
        assertEquals("AmethystSpear_Strike_Melee", spear.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("MELEE"));
        assertEquals("AmethystSpear_Strike_Ranged", spear.getBinding(WeaponTriggerType.LEFT_CLICK).resolveSkill("RANGED"));
        assertEquals(0.45, spear.getBinding(WeaponTriggerType.LEFT_CLICK).resolveCooldown("MELEE"), 1e-6);
        assertEquals(0.55, spear.getBinding(WeaponTriggerType.LEFT_CLICK).resolveCooldown("RANGED"), 1e-6);
        assertEquals("AmethystSpear_Judgment", spear.getBinding(WeaponTriggerType.SHIFT_RIGHT_CLICK).resolveSkill("RANGED"));
        assertEquals(18.0, spear.getBinding(WeaponTriggerType.SHIFT_RIGHT_CLICK).resolveCooldown("MELEE"), 1e-6);

        WeaponDefinition nocool = registry.getById("AmethystSpear_NoCool").orElseThrow();
        assertTrue(nocool.noCooldown());
        assertTrue(registry.resolveByItemsAdderId("amethyst_spear:amethyst_spear_nocool").isPresent());
    }

    @Test
    void tracksCooldownsDoubleShiftAndHoldShiftDeterministically() {
        AtomicLong clock = new AtomicLong(10_000L);
        WeaponCooldownManager mgr = new WeaponCooldownManager(clock::get);
        UUID player = UUID.randomUUID();

        // Cooldowns
        assertFalse(mgr.isOnCooldown(player, "AmethystSpear", WeaponTriggerType.RIGHT_CLICK));
        mgr.setCooldown(player, "AmethystSpear", WeaponTriggerType.RIGHT_CLICK, 4.0);
        assertTrue(mgr.isOnCooldown(player, "AmethystSpear", WeaponTriggerType.RIGHT_CLICK));
        assertEquals(4.0, mgr.getRemainingSeconds(player, "AmethystSpear", WeaponTriggerType.RIGHT_CLICK), 1e-6);

        clock.addAndGet(2500L);
        assertEquals(1.5, mgr.getRemainingSeconds(player, "AmethystSpear", WeaponTriggerType.RIGHT_CLICK), 1e-6);
        clock.addAndGet(1501L);
        assertFalse(mgr.isOnCooldown(player, "AmethystSpear", WeaponTriggerType.RIGHT_CLICK));

        // Double shift within 350ms window
        assertFalse(mgr.recordSneakPress(player, 350L));
        clock.addAndGet(200L);
        assertTrue(mgr.recordSneakPress(player, 350L)); // consumes pair
        clock.addAndGet(100L);
        assertFalse(mgr.recordSneakPress(player, 350L)); // fresh first press
        clock.addAndGet(400L);
        assertFalse(mgr.recordSneakPress(player, 350L)); // outside window

        // Hold shift progression & cancel
        mgr.startHoldShift(player, "AmethystSpear");
        assertEquals(0.5, mgr.tickHoldShift(player, 10, 20), 1e-6);
        assertEquals(1.0, mgr.tickHoldShift(player, 10, 20), 1e-6);
        assertEquals(-1.0, mgr.tickHoldShift(player, 2, 20), 1e-6); // already fired
        mgr.startHoldShift(player, "AmethystSpear");
        mgr.cancelHoldShift(player);
        assertEquals(-1.0, mgr.tickHoldShift(player, 2, 20), 1e-6);
    }

    @Test
    void computesDirectionalDashBackdashStrafeLookAndClamping() {
        // Yaw 0 faces +Z in Minecraft
        Vector fwd = MxDashMechanic.computeVelocity(0.0, 0.0, 1.8, 0.2, 0.0, 3.5, false);
        assertEquals(0.0, fwd.getX(), 1e-6);
        assertEquals(0.2, fwd.getY(), 1e-6);
        assertEquals(1.8, fwd.getZ(), 1e-6);

        // Backdash + high leap
        Vector backLeap = MxDashMechanic.computeVelocity(0.0, 0.0, -1.35, 0.95, 0.0, 3.5, false);
        assertEquals(-1.35, backLeap.getZ(), 1e-6);
        assertEquals(0.95, backLeap.getY(), 1e-6);

        // Lateral strafe at yaw 0 points along -X
        Vector strafe = MxDashMechanic.computeVelocity(0.0, 0.0, 0.0, 0.0, 1.0, 3.5, false);
        assertEquals(-1.0, strafe.getX(), 1e-6);
        assertEquals(0.0, strafe.getZ(), 1e-6);

        // 3D look-facing pitch -30 aims upward
        Vector lookUp = MxDashMechanic.computeVelocity(0.0, -30.0, 2.0, 0.0, 0.0, 3.5, true);
        assertEquals(1.0, lookUp.getY(), 1e-5);
        assertTrue(lookUp.getZ() > 1.7);

        // Max speed clamp
        Vector clamped = MxDashMechanic.computeVelocity(0.0, 0.0, 10.0, 10.0, 0.0, 2.5, false);
        assertEquals(2.5, clamped.length(), 1e-6);
    }

    @Test
    void togglesFormsAndEvaluatesFormConditionAndDisabledBridges() {
        VariableStore store = new VariableStore();
        WeaponRegistry registry = new WeaponRegistry(null, ItemsAdderBridge.disabled(null), null);
        WeaponCooldownManager cd = new WeaponCooldownManager();
        WeaponSkillEngine engine = new WeaponSkillEngine(registry, cd, store, ItemsAdderBridge.disabled(null), true);

        UUID id = UUID.randomUUID();
        assertEquals("MELEE", engine.getForm(id, "amethyst_form", "MELEE"));
        assertEquals("RANGED", engine.toggleFormRaw(id, "amethyst_form", List.of("MELEE", "RANGED")));
        assertEquals("MELEE", engine.toggleFormRaw(id, "amethyst_form", List.of("MELEE", "RANGED")));

        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), anyString())).thenAnswer(inv -> {
            String[] keys = inv.getArgument(0);
            String def = inv.getArgument(1);
            for (String k : keys) {
                if ("form".equals(k)) return "RANGED";
                if ("var".equals(k)) return "amethyst_form";
                if ("default".equals(k)) return "MELEE";
            }
            return def;
        });

        MxFormMechanic.MxFormCondition cond = new MxFormMechanic.MxFormCondition(engine, cfg);
        AbstractEntity entity = mock(AbstractEntity.class);
        when(entity.getUniqueId()).thenReturn(id);

        assertFalse(cond.check(entity));
        engine.setFormRaw(id, "amethyst_form", "RANGED");
        assertTrue(cond.check(entity));

        // Disabled bridges must degrade gracefully
        BetterModelBridge bm = BetterModelBridge.disabled(null);
        assertFalse(bm.isAvailable());
        assertEquals(0, bm.getActiveTrackerCount());
        assertEquals(0xB967FF, BetterModelBridge.parseHexRgb("#B967FF", 0));

        ItemsAdderBridge ia = ItemsAdderBridge.disabled(null);
        assertFalse(ia.isAvailable());
        assertTrue(ia.createItemStack("amethyst_spear:amethyst_spear_melee").isEmpty());
        assertFalse(ia.applyVisualFromCustomStack(null, "amethyst_spear:amethyst_spear_ranged"));
    }

    @Test
    void onEntityAttackSkipsGuardedSkillDamage() {
        WeaponRegistry registry = mock(WeaponRegistry.class);
        WeaponCooldownManager cd = mock(WeaponCooldownManager.class);
        WeaponSkillEngine engine = mock(WeaponSkillEngine.class);
        dev.mythicexpansion.modules.weapon.WeaponTriggerListener listener =
                new dev.mythicexpansion.modules.weapon.WeaponTriggerListener(null, registry, cd, engine);
        dev.mythicexpansion.modules.damage.DamageEventGuard guard = new dev.mythicexpansion.modules.damage.DamageEventGuard();
        listener.setDamageEventGuard(guard);

        org.bukkit.entity.Player attacker = mock(org.bukkit.entity.Player.class);
        org.bukkit.entity.Entity victim = mock(org.bukkit.entity.Entity.class);
        UUID victimId = UUID.randomUUID();
        when(victim.getUniqueId()).thenReturn(victimId);

        org.bukkit.event.entity.EntityDamageByEntityEvent event = mock(org.bukkit.event.entity.EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(attacker);
        when(event.getEntity()).thenReturn(victim);
        when(event.getCause()).thenReturn(org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK);

        guard.runGuarded(victimId, () -> listener.onEntityAttack(event));

        org.mockito.Mockito.verify(event, org.mockito.Mockito.never()).setCancelled(true);
        org.mockito.Mockito.verifyNoInteractions(registry, engine);
    }
}
