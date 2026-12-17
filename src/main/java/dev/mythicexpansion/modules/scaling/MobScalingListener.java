package dev.mythicexpansion.modules.scaling;

import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Applies configured health and damage scaling equations on {@link MythicMobSpawnEvent}.
 */
public final class MobScalingListener implements Listener {

    private final ScalingEngine scalingEngine;

    public MobScalingListener(ScalingEngine scalingEngine) {
        this.scalingEngine = scalingEngine;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMythicMobSpawn(MythicMobSpawnEvent event) {
        if (!scalingEngine.isEnabled()) {
            return;
        }
        LivingEntity living = event.getLivingEntity();
        ActiveMob activeMob = event.getMob();
        if (living == null || activeMob == null) {
            return;
        }

        double level = event.getMobLevel();
        if (level <= 1.0) {
            return;
        }

        String mobType = activeMob.getMobType();
        double power = activeMob.getPower();
        double armor = activeMob.getArmor();

        AttributeInstance maxHealthAttr = living.getAttribute(Attribute.MAX_HEALTH);
        double baseHealth = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : living.getHealth();

        AttributeInstance damageAttr = living.getAttribute(Attribute.ATTACK_DAMAGE);
        double baseDamage = damageAttr != null ? damageAttr.getBaseValue() : activeMob.getDamage();

        double scaledHealth = scalingEngine.computeScaledHealth(mobType, baseHealth, level, power, baseDamage, armor);
        double scaledDamage = scalingEngine.computeScaledDamage(mobType, baseDamage, level, power, baseHealth, armor);

        if (maxHealthAttr != null) {
            maxHealthAttr.setBaseValue(scaledHealth);
            living.setHealth(Math.min(scaledHealth, maxHealthAttr.getValue()));
        }
        if (damageAttr != null) {
            damageAttr.setBaseValue(scaledDamage);
        }
    }
}
