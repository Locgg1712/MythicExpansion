package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.modules.damage.DamageElement;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import org.bukkit.Particle;

/**
 * Immutable configuration for a launched MythicExpansion projectile,
 * including entity-type hit filters, surface-hugging, and immunity delay.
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
        boolean stopAtBlock,
        boolean hitPlayers,
        boolean hitNonPlayers,
        boolean hitSelf,
        boolean hitArmorStands,
        boolean hitTargetOnly,
        boolean hugSurface,
        int immuneDelayTicks,
        ConditionExpressionParser.ConditionNode stopConditions,
        ConditionExpressionParser.ConditionNode blockConditions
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
            String onHitBlockSkill,
            String onTickSkill,
            String onEndSkill,
            boolean stopAtBlock,
            boolean hitPlayers,
            boolean hitNonPlayers,
            boolean hitSelf,
            boolean hitArmorStands,
            boolean hitTargetOnly,
            boolean hugSurface,
            int immuneDelayTicks
    ) {
        this(velocity, gravity, maxBounces, restitution, velocityRetention, bounceEntities,
                maxLifetimeTicks, maxRange, piercing, homing, homingStrength, homingRadius, targetSwitch,
                hitRadius, damage, element, trailParticle, hitConditions,
                onBounceSkill, onHitSkill, onHitBlockSkill, onTickSkill, onEndSkill, stopAtBlock,
                hitPlayers, hitNonPlayers, hitSelf, hitArmorStands, hitTargetOnly, hugSurface, immuneDelayTicks,
                null, null);
    }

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
            String onHitBlockSkill,
            String onTickSkill,
            String onEndSkill,
            boolean stopAtBlock
    ) {
        this(velocity, gravity, maxBounces, restitution, velocityRetention, bounceEntities,
                maxLifetimeTicks, maxRange, piercing, homing, homingStrength, homingRadius, targetSwitch,
                hitRadius, damage, element, trailParticle, hitConditions,
                onBounceSkill, onHitSkill, onHitBlockSkill, onTickSkill, onEndSkill, stopAtBlock,
                true, true, false, false, false, false, 2000, null, null);
    }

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
