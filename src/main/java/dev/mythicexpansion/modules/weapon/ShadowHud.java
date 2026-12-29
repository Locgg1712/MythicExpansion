package dev.mythicexpansion.modules.weapon;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import java.util.UUID;

import static dev.mythicexpansion.modules.weapon.WeaponTriggerType.*;

final class ShadowHud {
    private static final Key FONT = Key.key("shadowmancer", "skills");
    private static final WeaponTriggerType[] KEYS = {
            LEFT_CLICK, RIGHT_CLICK, DOUBLE_SHIFT, SHIFT_RIGHT_CLICK, HOLD_SHIFT, SHIFT_LEFT_CLICK
    };
    private static final String[] LABELS = {"LMB", "RMB", "2xS", "S+R", "HOLD", "S+L"};
    private static final int READY = 0x94f7ff, WAIT = 0xffbb72, ACTIVE = 0xe5aeff;

    static Component render(UUID id, WeaponDefinition weapon, WeaponSkillEngine engine, WeaponCooldownManager cd) {
        var bar = Component.text();
        String form = engine.getForm(id, weapon);
        DragonRide ride = engine.ride(id);
        if (ride != null) {
            tile(bar, 6, ride.secondsLeft() + "s", ACTIVE);
            bar.append(Component.text("  Dragon Fire Breath  ", TextColor.color(READY)));
            tile(bar, 1, "RMB", READY);
            bar.append(Component.text("  Shift ↓", TextColor.color(ACTIVE)));
            return bar.build();
        }
        tile(bar, 0, "P", ACTIVE);
        for (int i = 0; i < KEYS.length; i++) {
            var trigger = KEYS[i];
            var binding = weapon.getBinding(trigger);
            if (binding == null) continue;
            double seconds = weapon.noCooldown() || binding.resolveCooldown(form) <= 0 ? 0
                    : cd.getRemainingSeconds(id, weapon.id(), trigger, binding.cooldownGroup(form));
            String label = LABELS[i];
            int color = READY;
            if (seconds > 0) {
                label = (int)Math.ceil(seconds) + "s";
                color = WAIT;
            } else if (trigger == RIGHT_CLICK && "MARKED".equals(form)) {
                label = "BACK";
                color = ACTIVE;
            } else if (trigger == HOLD_SHIFT && cd.getHoldState(id) != null) {
                label = Math.min(100, cd.getHoldState(id).ticksHeld() * 100 / Math.max(1, weapon.holdShiftTicks())) + "%";
                color = ACTIVE;
            }
            tile(bar, i + 1, label, color);
        }
        return bar.build();
    }

    // Each icon advances 25 pixels. Rewind to center the vanilla text on a 28px grid.
    private static void tile(TextComponent.Builder bar, int icon, String label, int color) {
        int width = label.length() * 6;
        int left = (24 - width) / 2;
        bar.append(Component.text(String.valueOf((char)(0xe100 + icon)), TextColor.color(
                color == WAIT ? 0x786984 : 0xffffff)).font(FONT));
        bar.append(space(left - 25));
        bar.append(Component.text(label, TextColor.color(color)).font(FONT));
        bar.append(space(28 - left - width));
    }

    private static Component space(int pixels) {
        return Component.text(String.valueOf((char)(0xe220 + pixels))).font(FONT);
    }
}
