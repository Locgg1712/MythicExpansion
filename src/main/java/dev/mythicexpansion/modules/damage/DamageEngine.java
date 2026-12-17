package dev.mythicexpansion.modules.damage;

import dev.mythicexpansion.core.config.PluginConfig;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;

/**
 * Core elemental damage calculator and safe Bukkit/Paper damage applier.
 * Supports custom elements, resistances, immunities, absorption, critical hits,
 * damage source tracking, and recursive event loop protection.
 */
public final class DamageEngine {

    private final DamageEventGuard guard = new DamageEventGuard();
    private final Map<String, DamageModifierProfile> mobProfiles = new ConcurrentHashMap<>();
    private final Map<UUID, DamageModifierProfile> entityProfiles = new ConcurrentHashMap<>();
    private final Map<UUID, DamageCalculationResult> lastDamageByVictim = new ConcurrentHashMap<>();
    private volatile DamageModifierProfile defaultProfile = DamageModifierProfile.neutral();
    private volatile boolean preventRecursiveEvents = true;
    private volatile double defaultCritMultiplier = 1.5;

    public DamageEngine(PluginConfig config) {
        reload(config);
    }

    public void reload(PluginConfig config) {
        this.preventRecursiveEvents = config.isPreventRecursiveDamageEvents();
        this.defaultCritMultiplier = config.getCriticalDefaultMultiplier();
        this.defaultProfile = new DamageModifierProfile(config.getDefaultResistances(), java.util.Set.of(), Map.of());
        this.mobProfiles.clear();
        config.getMobDamageProfiles().forEach((mobType, prof) ->
                this.mobProfiles.put(mobType, new DamageModifierProfile(
                        prof.resistances(), prof.immunities(), prof.absorption()
                ))
        );
    }

    public void setEntityProfile(UUID entityId, DamageModifierProfile profile) {
        if (entityId == null) return;
        if (profile == null) entityProfiles.remove(entityId);
        else entityProfiles.put(entityId, profile);
    }

    public void clearEntity(UUID entityId) {
        if (entityId != null) {
            entityProfiles.remove(entityId);
            lastDamageByVictim.remove(entityId);
        }
    }

    public DamageModifierProfile resolveProfile(UUID victimId, String mythicMobType) {
        if (victimId != null) {
            DamageModifierProfile entityProf = entityProfiles.get(victimId);
            if (entityProf != null) return entityProf;
        }
        if (mythicMobType != null) {
            DamageModifierProfile mobProf = mobProfiles.get(mythicMobType);
            if (mobProf != null) return mobProf;
        }
        return defaultProfile;
    }

    public DamageCalculationResult calculate(
            DamageCalculationRequest request,
            DamageModifierProfile profile,
            DoubleSupplier randomRoll
    ) {
        DamageElement element = request.element() != null ? request.element() : DamageElement.PHYSICAL;
        double base = Math.max(0.0, request.baseAmount()) * Math.max(0.0, request.multiplier());
        DamageModifierProfile effectiveProfile = profile != null ? profile : defaultProfile;

        if (effectiveProfile.isImmune(element)) {
            return new DamageCalculationResult(
                    base, 0.0, 0.0, false, true, element,
                    request.attackerId(), request.victimId(), request.sourceTag()
            );
        }

        double resMult = effectiveProfile.resistanceMultiplier(element);
        double scaled = base * resMult;

        double critChance = Math.max(0.0, Math.min(1.0, request.critChance()));
        boolean crit = critChance > 0.0 && randomRoll.getAsDouble() < critChance;
        if (crit) {
            double critMult = request.critMultiplier() > 0.0 ? request.critMultiplier() : defaultCritMultiplier;
            scaled *= critMult;
        }

        double flatAbsorb = effectiveProfile.flatAbsorption(element);
        double absorbed = Math.min(scaled, flatAbsorb);
        double finalDamage = Math.max(0.0, scaled - absorbed);

        return new DamageCalculationResult(
                base, finalDamage, absorbed, crit, false, element,
                request.attackerId(), request.victimId(), request.sourceTag()
        );
    }

    /**
     * Safely applies calculated damage to a Bukkit {@link LivingEntity} with recursive loop protection.
     */
    public DamageCalculationResult applyDamage(
            Entity attacker,
            LivingEntity victim,
            DamageCalculationRequest request,
            String victimMythicType
    ) {
        if (victim == null || !victim.isValid() || victim.isDead()) {
            return new DamageCalculationResult(
                    request.baseAmount(), 0.0, 0.0, false, false,
                    request.element(), request.attackerId(), request.victimId(), request.sourceTag()
            );
        }

        if (preventRecursiveEvents && guard.isGuarded(victim.getUniqueId())) {
            return new DamageCalculationResult(
                    request.baseAmount(), 0.0, 0.0, false, false,
                    request.element(), request.attackerId(), request.victimId(), request.sourceTag()
            );
        }

        DamageModifierProfile profile = resolveProfile(victim.getUniqueId(), victimMythicType);
        DamageCalculationResult result = calculate(request, profile, Math::random);
        lastDamageByVictim.put(victim.getUniqueId(), result);

        if (result.immune() || result.finalDamage() <= 0.0) {
            return result;
        }

        guard.runGuarded(victim.getUniqueId(), () -> {
            Vector savedVelocity = request.preventKnockback() ? victim.getVelocity().clone() : null;
            if (request.preventImmunity()) {
                victim.setNoDamageTicks(0);
            }
            if (request.ignoreArmor()) {
                double nextHealth = Math.max(0.0, victim.getHealth() - result.finalDamage());
                if (nextHealth <= 0.0) {
                    victim.damage(result.finalDamage() * 4.0 + 100.0, attacker);
                } else {
                    victim.setHealth(nextHealth);
                    victim.playHurtAnimation(0f);
                }
            } else {
                victim.damage(result.finalDamage(), attacker);
            }
            if (savedVelocity != null && victim.isValid()) {
                victim.setVelocity(savedVelocity);
            }
        });

        return result;
    }

    public DamageEventGuard getGuard() {
        return guard;
    }

    public Optional<DamageCalculationResult> getLastDamage(UUID victimId) {
        return victimId == null ? Optional.empty() : Optional.ofNullable(lastDamageByVictim.get(victimId));
    }

    public double getDefaultCritMultiplier() {
        return defaultCritMultiplier;
    }
}
