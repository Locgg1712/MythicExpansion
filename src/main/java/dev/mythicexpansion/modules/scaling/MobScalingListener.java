package dev.mythicexpansion.modules.scaling;

import dev.mythicexpansion.modules.math.ExpressionEngine;
import io.lumine.mythic.api.config.MythicConfig;
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Applies configured health, damage, armor, and speed scaling equations on {@link MythicMobSpawnEvent}
 * (including level 1), snapshots immutable base stats so re-applying/reloading never stacks modifiers,
 * recomputes stats on cross-world teleport using only the new world + mob overrides, and applies
 * optional {@code MythicExpansion.DynamicOptions} expression-driven attributes.
 */
public final class MobScalingListener implements Listener {

    public record BaseStats(double health, double damage, double armor, double speed, String mobType, double level, double power) {}

    private static final NamespacedKey BASE_HEALTH_KEY = new NamespacedKey("mythicexpansion", "scale_base_hp");
    private static final NamespacedKey BASE_DAMAGE_KEY = new NamespacedKey("mythicexpansion", "scale_base_dmg");
    private static final NamespacedKey BASE_ARMOR_KEY = new NamespacedKey("mythicexpansion", "scale_base_armor");
    private static final NamespacedKey BASE_SPEED_KEY = new NamespacedKey("mythicexpansion", "scale_base_speed");
    private static final NamespacedKey MOB_TYPE_KEY = new NamespacedKey("mythicexpansion", "scale_mob_type");
    private static final NamespacedKey LEVEL_KEY = new NamespacedKey("mythicexpansion", "scale_level");
    private static final NamespacedKey POWER_KEY = new NamespacedKey("mythicexpansion", "scale_power");

    private final ScalingEngine scalingEngine;
    private ExpressionEngine expressionEngine;
    private final Map<UUID, BaseStats> baseStatsCache = new ConcurrentHashMap<>();

    public MobScalingListener(ScalingEngine scalingEngine) {
        this(scalingEngine, null);
    }

    public MobScalingListener(ScalingEngine scalingEngine, ExpressionEngine expressionEngine) {
        this.scalingEngine = scalingEngine;
        this.expressionEngine = expressionEngine;
    }

    public void setExpressionEngine(ExpressionEngine expressionEngine) {
        this.expressionEngine = expressionEngine;
    }

    /**
     * Pure testable helper evaluating a {@code MythicExpansion.DynamicOptions} expression.
     */
    public static double evaluateDynamicOption(
            ExpressionEngine engine,
            String expr,
            double level,
            double power,
            double base
    ) {
        if (engine == null || expr == null || expr.isBlank()) {
            return base;
        }
        try {
            double val = engine.evaluateDouble(expr.trim(), Map.of(
                    "level", level,
                    "l", level,
                    "power", power,
                    "base", base
            ));
            return Double.isFinite(val) ? val : base;
        } catch (Throwable ignored) {
            return base;
        }
    }

    /**
     * Pure headless-testable scaling applicator backed by immutable base stats snapshot keyed by entity ID.
     * Repeated calls or reloads recompute strictly against the captured base stats (never compounding),
     * and world changes apply only the new world + mob overrides in priority order.
     */
    public ScalingEngine.ScaledStats applyWithSnapshot(
            UUID entityId,
            String mobType,
            double level,
            double power,
            String worldName,
            double currentHealth,
            double currentDamage,
            double currentArmor,
            double currentSpeed,
            java.util.function.Consumer<ScalingEngine.ScaledStats> applier
    ) {
        BaseStats base = entityId != null
                ? baseStatsCache.computeIfAbsent(entityId,
                    id -> new BaseStats(currentHealth, currentDamage, currentArmor, currentSpeed, mobType, level, power))
                : new BaseStats(currentHealth, currentDamage, currentArmor, currentSpeed, mobType, level, power);
        ScalingEngine.ScaledStats scaled = scalingEngine.preview(
                worldName, base.mobType(), base.health(), base.damage(), base.armor(), base.speed(), level, power
        );
        if (applier != null) {
            applier.accept(scaled);
        }
        return scaled;
    }

    /**
     * Pure helper preserving a wounded mob's HP fraction when max health changes (e.g., 20/100 -> 40/200).
     */
    public static double computeProportionalHealth(double currentHealth, double previousMaxHealth, double newMaxHealth) {
        if (!Double.isFinite(newMaxHealth) || newMaxHealth <= 0.0) {
            return 0.0;
        }
        if (!Double.isFinite(previousMaxHealth) || previousMaxHealth <= 0.0) {
            return newMaxHealth;
        }
        double ratio = Math.clamp(currentHealth / previousMaxHealth, 0.0, 1.0);
        return newMaxHealth * ratio;
    }

    /**
     * Applies scaling using the entity's immutable base stats snapshot so repeated calls or reloads
     * never compound previously scaled attribute values.
     */
    public ScalingEngine.ScaledStats applyToEntity(LivingEntity living, String mobType, double level, double power) {
        String worldName = living.getWorld() != null ? living.getWorld().getName() : null;
        return applyToEntity(living, mobType, level, power, worldName, 0.0, false);
    }

    public ScalingEngine.ScaledStats applyToEntity(
            LivingEntity living,
            String mobType,
            double level,
            double power,
            String worldName,
            double fallbackArmor
    ) {
        return applyToEntity(living, mobType, level, power, worldName, fallbackArmor, false);
    }

    public ScalingEngine.ScaledStats applyToEntity(
            LivingEntity living,
            String mobType,
            double level,
            double power,
            String worldName,
            double fallbackArmor,
            boolean preserveHealthRatio
    ) {
        if (living == null) {
            return null;
        }
        BaseStats base = getOrCaptureBaseStats(living, mobType, level, power, fallbackArmor);
        ScalingEngine.ScaledStats scaled = scalingEngine.preview(
                worldName, base.mobType(), base.health(), base.damage(), base.armor(), base.speed(), level, power
        );

        AttributeInstance maxHealthAttr = living.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr != null) {
            double prevMax = maxHealthAttr.getValue();
            double prevHealth = living.getHealth();
            maxHealthAttr.setBaseValue(scaled.health());
            double effectiveMax = maxHealthAttr.getValue();
            double targetHealth = preserveHealthRatio
                    ? computeProportionalHealth(prevHealth, prevMax, effectiveMax)
                    : Math.min(scaled.health(), effectiveMax);
            living.setHealth(Math.min(effectiveMax, Math.max(0.0, targetHealth)));
        }
        AttributeInstance damageAttr = living.getAttribute(Attribute.ATTACK_DAMAGE);
        if (damageAttr != null) {
            damageAttr.setBaseValue(scaled.damage());
        }
        AttributeInstance armorAttr = living.getAttribute(Attribute.ARMOR);
        if (armorAttr != null && Math.abs(armorAttr.getBaseValue() - scaled.armor()) > 1e-6) {
            armorAttr.setBaseValue(scaled.armor());
        }
        AttributeInstance speedAttr = living.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speedAttr != null && Math.abs(speedAttr.getBaseValue() - scaled.speed()) > 1e-6) {
            speedAttr.setBaseValue(scaled.speed());
        }
        return scaled;
    }

    private BaseStats getOrCaptureBaseStats(LivingEntity living, String mobType, double level, double power, double fallbackArmor) {
        UUID id = living.getUniqueId();
        BaseStats cached = id != null ? baseStatsCache.get(id) : null;
        if (cached != null) {
            return cached;
        }
        BaseStats persisted = readFromPdc(living);
        if (persisted != null) {
            if (id != null) baseStatsCache.put(id, persisted);
            return persisted;
        }

        AttributeInstance maxHealthAttr = living.getAttribute(Attribute.MAX_HEALTH);
        double baseHealth = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : living.getHealth();
        AttributeInstance damageAttr = living.getAttribute(Attribute.ATTACK_DAMAGE);
        double baseDamage = damageAttr != null ? damageAttr.getBaseValue() : 0.0;
        AttributeInstance armorAttr = living.getAttribute(Attribute.ARMOR);
        double baseArmor = armorAttr != null ? armorAttr.getBaseValue() : fallbackArmor;
        AttributeInstance speedAttr = living.getAttribute(Attribute.MOVEMENT_SPEED);
        double baseSpeed = speedAttr != null ? speedAttr.getBaseValue() : 0.25;

        BaseStats captured = new BaseStats(baseHealth, baseDamage, baseArmor, baseSpeed, mobType, level, power);
        if (id != null) {
            baseStatsCache.put(id, captured);
        }
        writeToPdc(living, captured);
        return captured;
    }

    private static BaseStats readFromPdc(LivingEntity living) {
        try {
            PersistentDataContainer pdc = living.getPersistentDataContainer();
            if (pdc == null || !pdc.has(BASE_HEALTH_KEY, PersistentDataType.DOUBLE)) {
                return null;
            }
            Double h = pdc.get(BASE_HEALTH_KEY, PersistentDataType.DOUBLE);
            Double d = pdc.get(BASE_DAMAGE_KEY, PersistentDataType.DOUBLE);
            Double a = pdc.get(BASE_ARMOR_KEY, PersistentDataType.DOUBLE);
            Double s = pdc.get(BASE_SPEED_KEY, PersistentDataType.DOUBLE);
            String m = pdc.get(MOB_TYPE_KEY, PersistentDataType.STRING);
            Double lvl = pdc.get(LEVEL_KEY, PersistentDataType.DOUBLE);
            Double pwr = pdc.get(POWER_KEY, PersistentDataType.DOUBLE);
            if (h == null) return null;
            return new BaseStats(h, d != null ? d : 0.0, a != null ? a : 0.0, s != null ? s : 0.25,
                    m, lvl != null ? lvl : 1.0, pwr != null ? pwr : 1.0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeToPdc(LivingEntity living, BaseStats stats) {
        try {
            PersistentDataContainer pdc = living.getPersistentDataContainer();
            if (pdc == null) return;
            pdc.set(BASE_HEALTH_KEY, PersistentDataType.DOUBLE, stats.health());
            pdc.set(BASE_DAMAGE_KEY, PersistentDataType.DOUBLE, stats.damage());
            pdc.set(BASE_ARMOR_KEY, PersistentDataType.DOUBLE, stats.armor());
            pdc.set(BASE_SPEED_KEY, PersistentDataType.DOUBLE, stats.speed());
            if (stats.mobType() != null) {
                pdc.set(MOB_TYPE_KEY, PersistentDataType.STRING, stats.mobType());
            }
            pdc.set(LEVEL_KEY, PersistentDataType.DOUBLE, stats.level());
            pdc.set(POWER_KEY, PersistentDataType.DOUBLE, stats.power());
        } catch (Throwable ignored) {
            // Headless/mock entity without PDC backing
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMythicMobSpawn(MythicMobSpawnEvent event) {
        LivingEntity living = event.getLivingEntity();
        ActiveMob activeMob = event.getMob();
        if (living == null || activeMob == null) {
            return;
        }

        double level = event.getMobLevel();
        double power = activeMob.getPower();

        if (scalingEngine.isEnabled()) {
            String worldName = living.getWorld() != null ? living.getWorld().getName() : null;
            applyToEntity(living, activeMob.getMobType(), level, power, worldName, activeMob.getArmor());
        }

        if (expressionEngine != null && activeMob.getType() != null && activeMob.getType().getConfig() != null) {
            MythicConfig cfg = activeMob.getType().getConfig();
            applyDynamicOption(living, cfg, "FollowRange", Attribute.FOLLOW_RANGE, level, power, 1.0, 256.0);
            applyDynamicOption(living, cfg, "KnockbackResistance", Attribute.KNOCKBACK_RESISTANCE, level, power, 0.0, 1.0);
            applyDynamicOption(living, cfg, "MovementSpeed", Attribute.MOVEMENT_SPEED, level, power, 0.01, 10.0);
            applyDynamicOption(living, cfg, "Scale", Attribute.SCALE, level, power, 0.0625, 16.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent event) {
        if (event.isCancelled() || !scalingEngine.isEnabled() || event.getTo() == null || event.getTo().getWorld() == null) {
            return;
        }
        if (event.getFrom().getWorld() != null && event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        BaseStats base = baseStatsCache.get(living.getUniqueId());
        if (base == null) {
            base = readFromPdc(living);
            if (base == null) return;
            baseStatsCache.put(living.getUniqueId(), base);
        }
        applyToEntity(living, base.mobType(), base.level(), base.power(),
                event.getTo().getWorld().getName(), base.armor(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntity() != null) {
            removeEntity(event.getEntity().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesUnload(org.bukkit.event.world.EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity != null) {
                removeEntity(entity.getUniqueId());
            }
        }
    }

    public void removeEntity(UUID entityId) {
        if (entityId != null) {
            baseStatsCache.remove(entityId);
        }
    }

    public void clearCache() {
        baseStatsCache.clear();
    }

    private void applyDynamicOption(
            LivingEntity living,
            MythicConfig cfg,
            String optionKey,
            Attribute attribute,
            double level,
            double power,
            double min,
            double max
    ) {
        String expr = cfg.getString("MythicExpansion.DynamicOptions." + optionKey, "");
        if (expr == null || expr.isBlank()) {
            return;
        }
        AttributeInstance inst = living.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        double base = inst.getBaseValue();
        double evaluated = evaluateDynamicOption(expressionEngine, expr, level, power, base);
        double clamped = Math.max(min, Math.min(max, evaluated));
        if (Math.abs(clamped - base) > 1e-6) {
            inst.setBaseValue(clamped);
        }
    }
}
