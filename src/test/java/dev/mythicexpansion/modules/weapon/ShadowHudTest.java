package dev.mythicexpansion.modules.weapon;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Files;
import org.junit.jupiter.api.io.TempDir;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

import static dev.mythicexpansion.modules.weapon.WeaponTriggerType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class ShadowHudTest {
    @Test void labelsTrackIndividualCooldownAndForm(@TempDir Path weapons) throws Exception {
        var registry = new WeaponRegistry(null, Logger.getAnonymousLogger());
        Files.writeString(weapons.resolve("athame.yml"), """
                weapons:
                  ThreadweaverAthame:
                    forms: [BASE, CIRCLE_EMPOWERED]
                    defaultForm: BASE
                    hudStyle: threadweaver
                    hudFont: threadweaver:skills
                    passive: {id: threadweaver_passive, skill: TW_Passive_HoldTick, durationTicks: 40}
                    triggers:
                      LEFT_CLICK: {skill: TW_LMB_Router}
                      RIGHT_CLICK: {skill: TW_CrowHex_Cast}
                      DOUBLE_SHIFT: {skill: TW_EldritchElixirs_Cast, cooldown: 7}
                      SHIFT_LEFT_CLICK: {skill: TW_Doomspike_Cast}
                      SHIFT_RIGHT_CLICK: {skill: TW_AbyssalCrucible_Router}
                      HOLD_SHIFT: {skill: TW_SpellCircle_Cast}
                """);
        assertEquals(1, registry.loadFromDirectory(weapons, 350, 18));
        var athame = registry.getById("ThreadweaverAthame").orElseThrow();
        var passive = registry.passive(athame);
        assertNotNull(passive);
        assertTrue(passive.hasHud());
        assertEquals("threadweaver", passive.hudStyle());
        assertEquals("threadweaver:skills", passive.hudFont());

        var now = new AtomicLong(10);
        var cd = new WeaponCooldownManager(now::get);
        var engine = mock(WeaponSkillEngine.class);
        var id = UUID.randomUUID();
        var font = Key.key("threadweaver", "skills");

        when(engine.getForm(id, athame)).thenReturn("BASE");
        when(engine.getIntVar(id, "tw_thread")).thenReturn(3);
        when(engine.getIntVar(id, "tw_doomspike_charges")).thenReturn(2);
        cd.setCooldown(id, athame.id(), DOUBLE_SHIFT, athame.getBinding(DOUBLE_SHIFT).cooldownGroup("BASE"), 7);

        var cooling = ShadowHud.render(id, athame, engine, cd, passive).children();
        assertEquals(28, cooling.size());
        assertTrue(cooling.contains(Component.text("3/6", TextColor.color(0xff6b8b)).font(font)));
        assertTrue(cooling.contains(Component.text("7s", TextColor.color(0xffbb72)).font(font)));
        assertTrue(cooling.contains(Component.text("x2", TextColor.color(0xe5aeff)).font(font)));

        now.addAndGet(7000);
        when(engine.getForm(id, athame)).thenReturn("CIRCLE_EMPOWERED");
        var circle = ShadowHud.render(id, athame, engine, cd, passive).children();
        assertTrue(circle.contains(Component.text("2xS", TextColor.color(0x94f7ff)).font(font)));
        assertTrue(circle.contains(Component.text("EMP", TextColor.color(0xe5aeff)).font(font)));
        assertTrue(circle.contains(Component.text("GOD", TextColor.color(0xe5aeff)).font(font)));
        assertTrue(circle.contains(Component.text("ON", TextColor.color(0xe5aeff)).font(font)));
    }

    @Test void shadowmancerLegacyHudStillWorks() {
        var binding = new WeaponSkillBinding("SM_Test", Map.of(), 5.0, Map.of(), "Test", true);
        var orb = new WeaponDefinition(
                "OrbOfShadowmancer", Set.of("OrbOfShadowmancer"), Set.of(),
                "Orb", "ECHO_SHARD", "NORMAL", List.of("NORMAL", "MARKED"),
                "shadowmancer_form", Map.of(), Map.of(),
                350, 18, false, true,
                Map.of(LEFT_CLICK, binding, RIGHT_CLICK, binding, DOUBLE_SHIFT, binding,
                        SHIFT_RIGHT_CLICK, binding, HOLD_SHIFT, binding, SHIFT_LEFT_CLICK, binding)
        );
        var font = Key.key("shadowmancer", "skills");
        var cd = new WeaponCooldownManager(System::currentTimeMillis);
        var engine = mock(WeaponSkillEngine.class);
        var id = UUID.randomUUID();
        when(engine.getForm(id, orb)).thenReturn("MARKED");
        var ready = ShadowHud.render(id, orb, engine, cd).children();
        assertEquals(28, ready.size());
        assertTrue(ready.contains(Component.text("BACK", TextColor.color(0xe5aeff)).font(font)));
    }

    @Test void closeRangeEntityAttackCancelsMeleeAndDeduplicates() {
        var binding = new WeaponSkillBinding("TW_LMB_Router", Map.of(), 0.45, Map.of(), "Sigil", true);
        var weapon = new WeaponDefinition(
                "ThreadweaverAthame", Set.of("ThreadweaverAthame"), Set.of(),
                "Athame", "NETHERITE_SWORD", "BASE", List.of("BASE"),
                "tw_stance", Map.of(), Map.of(),
                350, 18, false, true,
                Map.of(LEFT_CLICK, binding, SHIFT_LEFT_CLICK, binding)
        );
        var registry = mock(WeaponRegistry.class);
        var engine = mock(WeaponSkillEngine.class);
        var player = mock(Player.class);
        var inv = mock(PlayerInventory.class);
        var item = mock(ItemStack.class);
        var pid = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(pid);
        when(player.getInventory()).thenReturn(inv);
        when(inv.getItemInMainHand()).thenReturn(item);
        when(registry.resolveItem(item)).thenReturn(Optional.of(weapon));
        when(player.isSneaking()).thenReturn(false);

        var listener = new WeaponTriggerListener(null, registry, new WeaponCooldownManager(), engine);
        var ev1 = mock(EntityDamageByEntityEvent.class);
        when(ev1.getDamager()).thenReturn(player);
        when(ev1.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        var ev2 = mock(EntityDamageByEntityEvent.class);
        when(ev2.getDamager()).thenReturn(player);
        when(ev2.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        listener.onEntityAttack(ev1);
        listener.onEntityAttack(ev2);

        verify(ev1).setCancelled(true);
        verify(ev2).setCancelled(true);
        verify(engine, times(1)).trigger(player, weapon, LEFT_CLICK);
    }
}
