package dev.mythicexpansion.modules.damage;

import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.damage.DamageMetadata;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicDamageEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.skills.SkillMetadataImpl;
import io.lumine.mythic.core.skills.SkillTriggers;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.Map;

/**
 * Integrates MythicExpansion elemental profiles and dynamic {@code mxOnDamaged} auras
 * with official {@link MythicDamageEvent} while guarding against recursive damage loops.
 */
public final class MythicDamageListener implements Listener {

    private final DamageEngine damageEngine;
    private final MetaSkillParameterService skillService;

    public MythicDamageListener(DamageEngine damageEngine) {
        this(damageEngine, null);
    }

    public MythicDamageListener(DamageEngine damageEngine, MetaSkillParameterService skillService) {
        this.damageEngine = damageEngine;
        this.skillService = skillService;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMythicDamage(MythicDamageEvent event) {
        if (event.isCancelled()) {
            return;
        }
        AbstractEntity target = event.getTarget();
        if (target == null) return;
        if (damageEngine.getGuard().isGuarded(target.getUniqueId())) {
            return;
        }

        DamageMetadata meta = event.getDamageMetadata();
        if (meta == null) return;

        List<DamageEngine.TimedDamageAura> activeAuras = damageEngine.getActiveAuras(target.getUniqueId());
        String elementName = meta.getElement();
        boolean hasElement = elementName != null && !elementName.isBlank();
        if (!hasElement && activeAuras.isEmpty()) {
            return;
        }

        String victimMobType = null;
        MythicBukkit mythic = MythicBukkit.inst();
        if (mythic != null && mythic.getMobManager() != null) {
            victimMobType = mythic.getMobManager().getActiveMob(target.getUniqueId())
                    .map(ActiveMob::getMobType)
                    .orElse(null);
        }

        DamageModifierProfile profile = damageEngine.resolveProfile(target.getUniqueId(), victimMobType);
        DamageElement element = hasElement ? DamageElement.of(elementName) : DamageElement.PHYSICAL;
        DamageCalculationRequest req = new DamageCalculationRequest(
                event.getDamage(),
                element,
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
        DamageEngine.ShieldOutcome shield = damageEngine.evaluateAndConsumeShields(target.getUniqueId(), result.finalDamage());
        if (shield.blocked()) {
            event.setCancelled(true);
            event.setDamage(0.0);
            damageEngine.recordAudit(new DamageAuditEntry(
                    req.castId(), damageEngine.currentTimeMillis(), req.attackerId(), req.victimId(),
                    req.sourceTag(), element, result.finalDamage(), true,
                    result.absorbedAmount(), 0.0, shield.chargesConsumed()
            ));
            triggerAuraSkills(event, target, shield.triggeredSkills(), 0.0, element.id());
            return;
        }

        if (result.immune()) {
            event.setCancelled(true);
            event.setDamage(0.0);
        } else {
            event.setDamage(result.finalDamage());
        }
        damageEngine.recordAudit(new DamageAuditEntry(
                req.castId(), damageEngine.currentTimeMillis(), req.attackerId(), req.victimId(),
                req.sourceTag(), element, result.finalDamage(), result.immune(),
                result.absorbedAmount(),
                result.immune() ? 0.0 : DamageAuditEntry.UNMEASURED_HEALTH_LOSS,
                shield.chargesConsumed()
        ));
        triggerAuraSkills(event, target, shield.triggeredSkills(), result.finalDamage(), element.id());
    }

    private void triggerAuraSkills(
            MythicDamageEvent event,
            AbstractEntity victim,
            List<String> skills,
            double finalDamage,
            String elementId
    ) {
        if (skillService == null || skills.isEmpty() || event.getCaster() == null) {
            return;
        }
        damageEngine.getGuard().runGuarded(victim.getUniqueId(), () -> {
            AbstractEntity attacker = event.getCaster().getEntity();
            SkillMetadataImpl reactMeta = new SkillMetadataImpl(
                    SkillTriggers.DAMAGED,
                    event.getCaster(),
                    attacker,
                    victim.getLocation(),
                    List.of(victim),
                    List.of(victim.getLocation()),
                    1.0f
            );
            Map<String, String> params = Map.of(
                    "damage_amount", String.valueOf(finalDamage),
                    "damage_element", elementId
            );
            for (String skill : skills) {
                skillService.invokeSkill(skill, reactMeta, attacker != null ? attacker : victim, victim.getLocation(), params, false, null);
            }
        });
    }
}
