package dev.mythicexpansion.modules.weapon;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

import static dev.mythicexpansion.modules.weapon.WeaponTriggerType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class ShadowHudTest {
    @Test void labelsTrackIndividualCooldownAndForm() {
        var registry = new WeaponRegistry(null, Logger.getAnonymousLogger());
        registry.loadFromDirectory(Path.of("packs/shadowmancer/MythicExpansion/weapons"), 350, 18);
        var orb = registry.getById("OrbOfShadowmancer").orElseThrow();
        assertTrue(registry.passive(orb).shadowHud());
        var now = new AtomicLong(10);
        var cd = new WeaponCooldownManager(now::get);
        var engine = mock(WeaponSkillEngine.class);
        var id = UUID.randomUUID();
        when(engine.getForm(id, orb)).thenReturn("NORMAL");
        cd.setCooldown(id, orb.id(), DOUBLE_SHIFT, orb.getBinding(DOUBLE_SHIFT).cooldownGroup("NORMAL"), 8);
        var cooling = ShadowHud.render(id, orb, engine, cd).children();
        assertTrue(cooling.contains(Component.text("8s", net.kyori.adventure.text.format.TextColor.color(0xffbb72)).font(net.kyori.adventure.key.Key.key("shadowmancer", "skills"))));
        assertEquals(28, cooling.size());
        now.addAndGet(8000);
        when(engine.getForm(id, orb)).thenReturn("MARKED");
        var ready = ShadowHud.render(id, orb, engine, cd).children();
        assertTrue(ready.contains(Component.text("2xS", net.kyori.adventure.text.format.TextColor.color(0x94f7ff)).font(net.kyori.adventure.key.Key.key("shadowmancer", "skills"))));
        assertTrue(ready.contains(Component.text("BACK", net.kyori.adventure.text.format.TextColor.color(0xe5aeff)).font(net.kyori.adventure.key.Key.key("shadowmancer", "skills"))));
    }
}
