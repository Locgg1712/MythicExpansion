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

        String worldName = living.getWorld() != null ? living.getWorld().getName() : null;
        String mobType = activeMob.getMobType();
        double power = activeMob.getPower();
        double armor = activeMob.getArmor();

        AttributeInstance maxHealthAttr = living.getAttribute(Attribute.MAX_HEALTH);
        double baseHealth = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : living.getHealth();

        AttributeInstance damageAttr = living.getAttribute(Attribute.ATTACK_DAMAGE);
        double baseDamage = damageAttr != null ? damageAttr.getBaseValue() : activeMob.getDamage();

        AttributeInstance armorAttr = living.getAttribute(Attribute.ARMOR);
        double baseArmor = armorAttr != null ? armorAttr.getBaseValue() : armor;

        AttributeInstance speedAttr = living.getAttribute(Attribute.MOVEMENT_SPEED);
        double baseSpeed = speedAttr != null ? speedAttr.getBaseValue() : 0.25;

        double scaledHealth = scalingEngine.computeScaledHealth(worldName, mobType, baseHealth, level, power, baseDamage, baseArmor);
        double scaledDamage = scalingEngine.computeScaledDamage(worldName, mobType, baseDamage, level, power, baseHealth, baseArmor);
        double scaledArmor = scalingEngine.computeScaledArmor(worldName, mobType, baseArmor, level, power, baseHealth, baseDamage);
        double scaledSpeed = scalingEngine.computeScaledSpeed(worldName, mobType, baseSpeed, level, power, baseHealth, baseDamage);

        if (maxHealthAttr != null) {
            maxHealthAttr.setBaseValue(scaledHealth);
            living.setHealth(Math.min(scaledHealth, maxHealthAttr.getValue()));
        }
        if (damageAttr != null) {
            damageAttr.setBaseValue(scaledDamage);
        }
        if (armorAttr != null && Math.abs(scaledArmor - baseArmor) > 1e-6) {
            armorAttr.setBaseValue(scaledArmor);
        }
        if (speedAttr != null && Math.abs(scaledSpeed - baseSpeed) > 1e-6) {
            speedAttr.setBaseValue(scaledSpeed);
        }
    }
}
