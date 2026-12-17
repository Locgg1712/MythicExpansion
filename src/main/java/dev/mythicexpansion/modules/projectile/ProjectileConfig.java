package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import org.bukkit.Particle;

/**
 * Immutable configuration for a launched MythicExpansion projectile.
 */
public record ProjectileConfig(
        double velocity,
        double gravity,
        int maxBounces,
        double restitution,
        double velocityRetention,
        boolean bounceEntities,
        int maxLifetimeTicks,
        double maxRange,
        int piercing,
        boolean homing,
        double homingStrength,
        double homingRadius,
        boolean targetSwitch,
        double hitRadius,
        double damage,
        DamageElement element,
        Particle trailParticle,
        ConditionExpressionParser.ConditionNode hitConditions,
        String onBounceSkill,
        String onHitSkill,
        String onHitBlockSkill,
        String onTickSkill,
        String onEndSkill,
        boolean stopAtBlock
) {
    public ProjectileConfig(
            double velocity,
            double gravity,
            int maxBounces,
            double restitution,
            double velocityRetention,
            boolean bounceEntities,
            int maxLifetimeTicks,
            double maxRange,
            int piercing,
            boolean homing,
            double homingStrength,
            double homingRadius,
            boolean targetSwitch,
            double hitRadius,
            double damage,
            DamageElement element,
            Particle trailParticle,
            ConditionExpressionParser.ConditionNode hitConditions,
            String onBounceSkill,
            String onHitSkill,
            String onTickSkill,
            String onEndSkill
    ) {
        this(velocity, gravity, maxBounces, restitution, velocityRetention, bounceEntities,
                maxLifetimeTicks, maxRange, piercing, homing, homingStrength, homingRadius, targetSwitch,
                hitRadius, damage, element, trailParticle, hitConditions,
                onBounceSkill, onHitSkill, "", onTickSkill, onEndSkill, true);
    }
}
