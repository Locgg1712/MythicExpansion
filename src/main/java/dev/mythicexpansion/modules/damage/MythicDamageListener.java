package dev.mythicexpansion.modules.damage;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.damage.DamageMetadata;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicDamageEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Integrates MythicExpansion elemental profiles with official {@link MythicDamageEvent}
 * while guarding against recursive damage loops.
 */
public final class MythicDamageListener implements Listener {

    private final DamageEngine damageEngine;

    public MythicDamageListener(DamageEngine damageEngine) {
        this.damageEngine = damageEngine;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMythicDamage(MythicDamageEvent event) {
        AbstractEntity target = event.getTarget();
        if (target == null) return;
        if (damageEngine.getGuard().isGuarded(target.getUniqueId())) {
            return;
        }

        DamageMetadata meta = event.getDamageMetadata();
        if (meta == null) return;

        String elementName = meta.getElement();
        if (elementName == null || elementName.isBlank()) {
            return;
        }

        String victimMobType = MythicBukkit.inst().getMobManager().getActiveMob(target.getUniqueId())
                .map(ActiveMob::getMobType)
                .orElse(null);

        DamageModifierProfile profile = damageEngine.resolveProfile(target.getUniqueId(), victimMobType);
        DamageCalculationRequest req = new DamageCalculationRequest(
                event.getDamage(),
                DamageElement.of(elementName),
                meta.getMultiplier() > 0 ? meta.getMultiplier() : 1.0,
                0.0,
                1.0,
                Boolean.TRUE.equals(meta.getIgnoresArmor()),
                Boolean.TRUE.equals(meta.getPreventsImmunity()),
                Boolean.TRUE.equals(meta.getPreventsKnockback()),
                event.getCaster() != null && event.getCaster().getEntity() != null
                        ? event.getCaster().getEntity().getUniqueId()
                        : null,
                target.getUniqueId(),
                "mythicDamageEvent"
        );

        DamageCalculationResult result = damageEngine.calculate(req, profile, () -> 1.0);
        if (result.immune()) {
            event.setCancelled(true);
            event.setDamage(0.0);
        } else {
            event.setDamage(result.finalDamage());
        }
    }
}
