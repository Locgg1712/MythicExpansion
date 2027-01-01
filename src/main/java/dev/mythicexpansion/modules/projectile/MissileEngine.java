package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Curving homing missile engine reproducing MythicMobs Premium {@code MissileMechanic}
 * with smooth {@code inertia} steering, {@code bounces}, {@code hitConditions},
 * {@code stopConditions}, and {@code blockConditions}.
 */
public final class MissileEngine {

    public record MissileConfig(
            double velocity,
            double inertia,
            double gravity,
            double verticalOffset,
            int maxBounces,
            double bounceRetention,
            int maxDurationTicks,
            double maxRange,
            double hitRadius,
            int pierce,
            String particleName,
            String hitConditionsRaw,
            String stopConditionsRaw,
            String blockConditionsRaw,
            String onTickSkill,
            String onHitSkill,
            String onHitBlockSkill,
            String onBounceSkill,
            String onEndSkill
    ) {
        public MissileConfig {
            velocity = Math.max(0.1, Math.min(5.0, velocity));
            inertia = Math.max(0.0, Math.min(0.99, inertia));
            maxBounces = Math.max(0, Math.min(20, maxBounces));
            bounceRetention = Math.max(0.1, Math.min(1.5, bounceRetention));
            maxDurationTicks = Math.max(1, Math.min(600, maxDurationTicks));
            maxRange = Math.max(1.0, Math.min(128.0, maxRange));
            hitRadius = Math.max(0.2, Math.min(5.0, hitRadius));
            pierce = Math.max(0, pierce);
            particleName = particleName == null ? "END_ROD" : particleName.trim();
            hitConditionsRaw = hitConditionsRaw == null ? "" : hitConditionsRaw.trim();
            stopConditionsRaw = stopConditionsRaw == null ? "" : stopConditionsRaw.trim();
            blockConditionsRaw = blockConditionsRaw == null ? "" : blockConditionsRaw.trim();
            onTickSkill = onTickSkill == null ? "" : onTickSkill.trim();
            onHitSkill = onHitSkill == null ? "" : onHitSkill.trim();
            onHitBlockSkill = onHitBlockSkill == null ? "" : onHitBlockSkill.trim();
            onBounceSkill = onBounceSkill == null ? "" : onBounceSkill.trim();
            onEndSkill = onEndSkill == null ? "" : onEndSkill.trim();
        }
    }

    private static final class ActiveMissile {
        final SkillMetadata originMeta;
        final UUID casterId;
        final UUID targetId;
        final Location targetLocationFallback;
        final MissileConfig config;
        final ConditionExpressionParser.ConditionNode hitNode;
        final ConditionExpressionParser.ConditionNode stopNode;
        final ConditionExpressionParser.ConditionNode blockNode;
        final Location position;
        Vector velocity;
        int ticksAlive;
        int bouncesRemaining;
        int piercesRemaining;
        double distanceTraveled;
        final Set<UUID> hitEntities = new HashSet<>();

        ActiveMissile(SkillMetadata originMeta, Location start, Vector initialVel, UUID targetId, Location fallbackLoc, MissileConfig config) {
            this.originMeta = originMeta.deepClone();
            this.casterId = originMeta.getCaster() != null && originMeta.getCaster().getEntity() != null
                    ? originMeta.getCaster().getEntity().getUniqueId() : null;
            this.targetId = targetId;
            this.targetLocationFallback = fallbackLoc != null ? fallbackLoc.clone() : null;
            this.config = config;
            this.hitNode = config.hitConditionsRaw().isBlank() ? null : ConditionExpressionParser.parse(config.hitConditionsRaw());
            this.stopNode = config.stopConditionsRaw().isBlank() ? null : ConditionExpressionParser.parse(config.stopConditionsRaw());
            this.blockNode = config.blockConditionsRaw().isBlank() ? null : ConditionExpressionParser.parse(config.blockConditionsRaw());
            this.position = start.clone();
            this.velocity = initialVel.clone();
            this.bouncesRemaining = config.maxBounces();
            this.piercesRemaining = config.pierce();
        }
    }

    private final Plugin plugin;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private final List<ActiveMissile> active = new ArrayList<>();
    private SchedulerAdapter.CancellableTask tickTask;
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();
    private EngineProfiler profiler;

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    public void setProfiler(EngineProfiler profiler) {
        this.profiler = profiler;
    }

    public MissileEngine(
            Plugin plugin,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService
    ) {
        this.plugin = plugin;
        this.conditionEvaluator = conditionEvaluator;
        this.skillService = skillService;
    }

    /**
     * Pure homing steering helper using MythicMobs {@code inertia} semantics:
     * {@code inertia=0.0} snaps immediately to target; {@code inertia=0.9} curves gently with momentum.
     */
    public static Vector steerVelocity(Vector currentVel, Vector toTarget, double speed, double inertia) {
        double safeSpeed = Math.max(0.05, speed);
        double clampInertia = Math.max(0.0, Math.min(0.99, inertia));
        if (toTarget == null || toTarget.lengthSquared() < 1e-8) {
            if (currentVel == null || currentVel.lengthSquared() < 1e-8) {
                return new Vector(0, 0, safeSpeed);
            }
            return currentVel.clone().normalize().multiply(safeSpeed);
        }
        Vector desired = toTarget.clone().normalize().multiply(safeSpeed);
        Vector prev = (currentVel == null || currentVel.lengthSquared() < 1e-8)
                ? desired
                : currentVel.clone().normalize().multiply(safeSpeed);
        Vector blended = prev.multiply(clampInertia).add(desired.multiply(1.0 - clampInertia));
        if (blended.lengthSquared() < 1e-8) {
            return desired;
        }
        return blended.normalize().multiply(safeSpeed);
    }

    public boolean launch(SkillMetadata data, Location start, Vector direction, UUID targetId, Location fallbackLoc, MissileConfig config) {
        if (data == null || start == null || start.getWorld() == null) {
            return false;
        }
        Vector initDir = (direction == null || direction.lengthSquared() < 1e-8)
                ? start.getDirection() : direction.clone().normalize();
        ActiveMissile m = new ActiveMissile(data, start, initDir.multiply(config.velocity()), targetId, fallbackLoc, config);
        active.add(m);
        ensureTaskRunning();
        return true;
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        active.clear();
    }

    private void ensureTaskRunning() {
        if (plugin == null || !plugin.isEnabled() || tickTask != null) {
            return;
        }
        try {
            tickTask = schedulerAdapter.runGlobalRepeating(plugin, this::profiledTickAll, 1L, 1L);
        } catch (Throwable ignored) {}
    }

    private void profiledTickAll() {
        long start = profiler != null ? System.nanoTime() : 0L;
        try {
            tickAll();
        } finally {
            if (profiler != null) {
                profiler.recordNanos("MissileEngine", System.nanoTime() - start);
            }
        }
    }

    private void tickAll() {
        if (active.isEmpty()) {
            if (tickTask != null) {
                tickTask.cancel();
                tickTask = null;
            }
            return;
        }
        Iterator<ActiveMissile> it = active.iterator();
        while (it.hasNext()) {
            ActiveMissile m = it.next();
            m.ticksAlive++;
            if (m.ticksAlive > m.config.maxDurationTicks() || m.distanceTraveled >= m.config.maxRange()) {
                fireEnd(m);
                it.remove();
                continue;
            }
            // Steer toward live entity target or fallback location
            Location goal = resolveGoalLocation(m);
            if (goal != null && goal.getWorld() != null && goal.getWorld().equals(m.position.getWorld())) {
                Vector toTarget = goal.toVector().subtract(m.position.toVector());
                m.velocity = steerVelocity(m.velocity, toTarget, m.config.velocity(), m.config.inertia());
            }
            if (Math.abs(m.config.gravity()) > 1e-6) {
                m.velocity.add(new Vector(0, -m.config.gravity(), 0));
            }
            Location prevPos = m.position.clone();
            m.position.add(m.velocity);
            m.distanceTraveled += m.velocity.length();

            Particle pt = resolveParticle(m.config.particleName());
            if (pt != null) {
                dev.mythicexpansion.core.compat.SafeParticleSpawner.spawn(m.position.getWorld(), pt, m.position, 1, 0.02, 0.02, 0.02, 0.0);
            }
            if (!m.config.onTickSkill().isBlank() && skillService != null) {
                skillService.invokeSkill(m.config.onTickSkill(), m.originMeta, null,
                        BukkitAdapter.adapt(m.position), Map.of(), true, null);
            }

            // Block collision & bounce / blockConditions
            Block block = m.position.getBlock();
            if (block.getType().isSolid() && passesBlockConditions(m, m.position)) {
                if (!m.config.onHitBlockSkill().isBlank() && skillService != null) {
                    skillService.invokeSkill(m.config.onHitBlockSkill(), m.originMeta, null,
                            BukkitAdapter.adapt(m.position), Map.of(), true, null);
                }
                if (m.bouncesRemaining > 0) {
                    m.bouncesRemaining--;
                    Vector normal = BouncePhysics.inferBlockNormal(prevPos.toVector(), block.getLocation().toVector().add(new Vector(0.5, 0.5, 0.5)));
                    m.velocity = BouncePhysics.reflect(m.velocity, normal, 1.0, m.config.bounceRetention());
                    m.position.setX(prevPos.getX());
                    m.position.setY(prevPos.getY());
                    m.position.setZ(prevPos.getZ());
                    if (!m.config.onBounceSkill().isBlank() && skillService != null) {
                        skillService.invokeSkill(m.config.onBounceSkill(), m.originMeta, null,
                                BukkitAdapter.adapt(m.position), Map.of(), true, null);
                    }
                    continue;
                }
                fireEnd(m);
                it.remove();
                continue;
            }

            // Entity hits
            boolean stopped = false;
            double r = m.config.hitRadius();
            Collection<Entity> nearby = m.position.getWorld().getNearbyEntities(m.position, r, r, r);
            for (Entity candidate : nearby) {
                if (!(candidate instanceof LivingEntity) || candidate.isDead()) continue;
                if (m.casterId != null && m.casterId.equals(candidate.getUniqueId())) continue;
                if (m.hitEntities.contains(candidate.getUniqueId())) continue;
                if (!passesEntityNode(m.hitNode, m, candidate)) continue;

                m.hitEntities.add(candidate.getUniqueId());
                if (!m.config.onHitSkill().isBlank() && skillService != null) {
                    skillService.invokeSkill(m.config.onHitSkill(), m.originMeta, BukkitAdapter.adapt(candidate),
                            BukkitAdapter.adapt(m.position), Map.of(), true, null);
                }
                if (m.stopNode != null && passesEntityNode(m.stopNode, m, candidate)) {
                    stopped = true;
                    break;
                }
                if (m.piercesRemaining > 0) {
                    m.piercesRemaining--;
                } else {
                    stopped = true;
                    break;
                }
            }
            if (stopped) {
                fireEnd(m);
                it.remove();
            }
        }
    }

    private Location resolveGoalLocation(ActiveMissile m) {
        if (m.targetId != null) {
            Entity e = Bukkit.getEntity(m.targetId);
            if (e != null && e.isValid() && !e.isDead()) {
                return e.getLocation().add(0, m.config.verticalOffset(), 0);
            }
        }
        return m.targetLocationFallback;
    }

    private boolean passesBlockConditions(ActiveMissile m, Location loc) {
        if (m.blockNode == null || conditionEvaluator == null) return true;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(m.originMeta, null);
        return conditionEvaluator.testLocation(m.blockNode, new TargeterConditionEvaluator.LocationEvalContext(
                loc, m.position, ctx
        ));
    }

    private boolean passesEntityNode(ConditionExpressionParser.ConditionNode node, ActiveMissile m, Entity candidate) {
        if (node == null || conditionEvaluator == null) return true;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(m.originMeta, BukkitAdapter.adapt(candidate));
        return conditionEvaluator.testEntity(node, new TargeterConditionEvaluator.EntityEvalContext(
                candidate, m.position, ctx, MissileEngine::isMythicMob
        ));
    }

    private void fireEnd(ActiveMissile m) {
        if (!m.config.onEndSkill().isBlank() && skillService != null) {
            skillService.invokeSkill(m.config.onEndSkill(), m.originMeta, null,
                    BukkitAdapter.adapt(m.position), Map.of(), true, null);
        }
    }

    private static Particle resolveParticle(String name) {
        if (name == null || name.isBlank()) return null;
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return Particle.END_ROD;
        }
    }

    private static boolean isMythicMob(Entity e) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static final class MxMissileMechanic implements ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {
        private final MissileEngine engine;
        private final MissileConfig config;

        public MxMissileMechanic(MissileEngine engine, MythicLineConfig mlc) {
            this.engine = engine;
            this.config = new MissileConfig(
                    mlc.getDouble(new String[]{"velocity", "v", "speed"}, 1.2),
                    mlc.getDouble(new String[]{"inertia", "in"}, 0.85),
                    mlc.getDouble(new String[]{"gravity", "g"}, 0.0),
                    mlc.getDouble(new String[]{"verticalOffset", "vo", "targetYOffset"}, 1.0),
                    mlc.getInteger(new String[]{"bounces", "bounce"}, 0),
                    mlc.getDouble(new String[]{"bounceRetention", "retention", "br"}, 0.85),
                    mlc.getInteger(new String[]{"duration", "maxDuration", "d"}, 120),
                    mlc.getDouble(new String[]{"maxRange", "range", "mr"}, 48.0),
                    mlc.getDouble(new String[]{"hitRadius", "hr"}, 1.0),
                    mlc.getInteger(new String[]{"pierce", "piercing"}, 0),
                    mlc.getString(new String[]{"particle", "pt"}, "END_ROD"),
                    mlc.getString(new String[]{"hitConditions", "conditions", "cond"}, ""),
                    mlc.getString(new String[]{"stopConditions", "stopCond", "sc"}, ""),
                    mlc.getString(new String[]{"blockConditions", "blockCond", "bc"}, ""),
                    mlc.getString(new String[]{"onTickSkill", "onTick", "ot"}, ""),
                    mlc.getString(new String[]{"onHitSkill", "onHit", "oh"}, ""),
                    mlc.getString(new String[]{"onHitBlockSkill", "onHitBlock", "ohb"}, ""),
                    mlc.getString(new String[]{"onBounceSkill", "onBounce", "ob"}, ""),
                    mlc.getString(new String[]{"onEndSkill", "onEnd", "oe"}, "")
            );
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            if (caster == null) return SkillResult.INVALID_TARGET;
            Location start = BukkitAdapter.adapt(caster.getLocation()).add(0, 1.4, 0);
            return engine.launch(data, start, start.getDirection(), null, null, config)
                    ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            if (caster == null || target == null) return SkillResult.INVALID_TARGET;
            Location start = BukkitAdapter.adapt(caster.getLocation()).add(0, 1.4, 0);
            Location tLoc = BukkitAdapter.adapt(target.getLocation()).add(0, config.verticalOffset(), 0);
            return engine.launch(data, start, start.getDirection(), target.getUniqueId(), tLoc, config)
                    ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            if (caster == null || target == null) return SkillResult.INVALID_TARGET;
            Location start = BukkitAdapter.adapt(caster.getLocation()).add(0, 1.4, 0);
            Location tLoc = BukkitAdapter.adapt(target);
            return engine.launch(data, start, start.getDirection(), null, tLoc, config)
                    ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
        }
    }
}
