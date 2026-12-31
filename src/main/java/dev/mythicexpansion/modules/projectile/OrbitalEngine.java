package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 3D Orbital Projectile / VFX engine reproducing MythicMobs Premium {@code OrbitalMechanic}
 * with {@code points}, {@code radius}, {@code yOffset}, {@code angularVelocity}, {@code hitConditions},
 * {@code stopConditions}, and optional BetterModel 3D VFX attachment.
 */
public final class OrbitalEngine {

    public record OrbitalConfig(
            int points,
            double radius,
            double yOffset,
            double angularVelocityDegPerSec,
            int durationTicks,
            int intervalTicks,
            double hitRadius,
            int maxHits,
            int hitIntervalTicks,
            String particleName,
            String modelId,
            String animName,
            float modelScale,
            String onStartSkill,
            String onTickSkill,
            String onHitSkill,
            String onEndSkill,
            String hitConditionsRaw,
            String stopConditionsRaw
    ) {
        public OrbitalConfig {
            points = Math.max(1, Math.min(16, points));
            radius = Math.max(0.2, Math.min(32.0, radius));
            durationTicks = Math.max(1, durationTicks);
            intervalTicks = Math.max(1, intervalTicks);
            hitRadius = Math.max(0.2, Math.min(6.0, hitRadius));
            maxHits = Math.max(0, maxHits);
            hitIntervalTicks = Math.max(1, hitIntervalTicks);
            modelScale = Math.max(0.1f, Math.min(10.0f, modelScale));
            particleName = particleName == null ? "WITCH" : particleName.trim();
            modelId = modelId == null ? "" : modelId.trim();
            animName = animName == null ? "" : animName.trim();
            onStartSkill = onStartSkill == null ? "" : onStartSkill.trim();
            onTickSkill = onTickSkill == null ? "" : onTickSkill.trim();
            onHitSkill = onHitSkill == null ? "" : onHitSkill.trim();
            onEndSkill = onEndSkill == null ? "" : onEndSkill.trim();
            hitConditionsRaw = hitConditionsRaw == null ? "" : hitConditionsRaw.trim();
            stopConditionsRaw = stopConditionsRaw == null ? "" : stopConditionsRaw.trim();
        }
    }

    private static final class ActiveOrbit {
        final SkillMetadata originMeta;
        final UUID anchorId;
        String slot = "";
        boolean hitAsTrigger;
        final OrbitalConfig config;
        final ConditionExpressionParser.ConditionNode hitNode;
        final ConditionExpressionParser.ConditionNode stopNode;
        final Map<UUID, Integer> lastHitTick = new HashMap<>();
        final List<BetterModelBridge.VfxHandle> vfxHandles = new ArrayList<>();
        int ticksAlive;
        int totalHits;
        double currentAngleRad;

        ActiveOrbit(SkillMetadata originMeta, UUID anchorId, OrbitalConfig config) {
            this.originMeta = originMeta.deepClone();
            this.anchorId = anchorId;
            this.config = config;
            this.hitNode = config.hitConditionsRaw().isBlank() ? null : ConditionExpressionParser.parse(config.hitConditionsRaw());
            this.stopNode = config.stopConditionsRaw().isBlank() ? null : ConditionExpressionParser.parse(config.stopConditionsRaw());
        }
    }

    private final Plugin plugin;
    private final BetterModelBridge betterModelBridge;
    private final TargeterConditionEvaluator conditionEvaluator;
    private final MetaSkillParameterService skillService;
    private final List<ActiveOrbit> active = new ArrayList<>();
    private SchedulerAdapter.CancellableTask tickTask;
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();
    private EngineProfiler profiler;

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    public void setProfiler(EngineProfiler profiler) {
        this.profiler = profiler;
    }

    public OrbitalEngine(
            Plugin plugin,
            BetterModelBridge betterModelBridge,
            TargeterConditionEvaluator conditionEvaluator,
            MetaSkillParameterService skillService
    ) {
        this.plugin = plugin;
        this.betterModelBridge = betterModelBridge;
        this.conditionEvaluator = conditionEvaluator;
        this.skillService = skillService;
    }

    /**
     * Pure geometric helper computing the 3D offset of an orbital point around an anchor.
     */
    public static Vector computeOrbitOffset(double radius, double angleRadians, double yOffset) {
        return new Vector(
                Math.cos(angleRadians) * radius,
                yOffset,
                Math.sin(angleRadians) * radius
        );
    }

    /**
     * Pure geometric helper returning the angular step per server tick (20 TPS).
     */
    public static double angleStepPerTick(double angularVelocityDegPerSec) {
        return Math.toRadians(angularVelocityDegPerSec / 20.0);
    }

    public boolean start(SkillMetadata data, Entity anchor, OrbitalConfig config) {
        return start(data, anchor, config, "", true, false);
    }

    private boolean start(SkillMetadata data, Entity anchor, OrbitalConfig config, String slot, boolean glow, boolean hitAsTrigger) {
        if (data == null || anchor == null || !anchor.isValid()) return false;
        if (slot != null && !slot.isBlank()) {
            for (ActiveOrbit old : active) {
                if (old.anchorId.equals(anchor.getUniqueId()) && slot.equals(old.slot)) return true;
            }
        }
        ActiveOrbit orbit = new ActiveOrbit(data, anchor.getUniqueId(), config);
        orbit.slot = slot;
        orbit.hitAsTrigger = hitAsTrigger;
        active.add(orbit);

        if (!config.onStartSkill().isBlank() && skillService != null) {
            skillService.invokeSkill(config.onStartSkill(), orbit.originMeta, BukkitAdapter.adapt(anchor),
                    BukkitAdapter.adapt(anchor.getLocation()), Map.of(), true, null);
        }
        if (betterModelBridge != null && betterModelBridge.isAvailable() && !config.modelId().isBlank()) {
            Location base = anchor.getLocation();
            for (int i = 0; i < config.points(); i++) {
                double ang = (Math.PI * 2.0 * i) / config.points();
                Location pt = base.clone().add(computeOrbitOffset(config.radius(), ang, config.yOffset()));
                BetterModelBridge.VfxHandle h = betterModelBridge.spawnVfx(new BetterModelBridge.VfxRequest(
                        config.modelId(), config.animName(), pt, null,
                        config.durationTicks(), config.modelScale(), glow, 0xB86EFF,
                        0.0, 0.0f, false, config.particleName()
                ));
                orbit.vfxHandles.add(h);
            }
        }
        ensureTaskRunning();
        return true;
    }

    public void endSlot(UUID owner, String slot) {
        active.removeIf(orbit -> {
            if (!orbit.anchorId.equals(owner) || !slot.equals(orbit.slot)) return false;
            orbit.vfxHandles.forEach(BetterModelBridge.VfxHandle::close);
            return true;
        });
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (ActiveOrbit orbit : active) {
            for (BetterModelBridge.VfxHandle h : orbit.vfxHandles) {
                if (h != null) h.close();
            }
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
                profiler.recordNanos("OrbitalEngine", System.nanoTime() - start);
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
        Iterator<ActiveOrbit> it = active.iterator();
        while (it.hasNext()) {
            ActiveOrbit orbit = it.next();
            Entity anchor = Bukkit.getEntity(orbit.anchorId);
            if (anchor == null || !anchor.isValid() || anchor.isDead()
                    || orbit.ticksAlive >= orbit.config.durationTicks()
                    || shouldStop(orbit, anchor)) {
                finishOrbit(orbit, anchor);
                it.remove();
                continue;
            }
            orbit.ticksAlive++;
            orbit.currentAngleRad += angleStepPerTick(orbit.config.angularVelocityDegPerSec());
            World world = anchor.getWorld();
            Location base = anchor.getLocation();
            Particle particle = resolveParticle(orbit.config.particleName());

            for (int i = 0; i < orbit.config.points(); i++) {
                double ang = orbit.currentAngleRad + (Math.PI * 2.0 * i) / orbit.config.points();
                Location pt = base.clone().add(computeOrbitOffset(orbit.config.radius(), ang, orbit.config.yOffset()));
                if (i < orbit.vfxHandles.size()) {
                    orbit.vfxHandles.get(i).move(pt);
                }
                if (orbit.ticksAlive % orbit.config.intervalTicks() == 0) {
                    if (particle != null) {
                        dev.mythicexpansion.core.compat.SafeParticleSpawner.spawn(world, particle, pt, 1, 0.04, 0.04, 0.04, 0.0);
                    }
                    if (!orbit.config.onTickSkill().isBlank() && skillService != null) {
                        skillService.invokeSkill(orbit.config.onTickSkill(), orbit.originMeta,
                                BukkitAdapter.adapt(anchor), BukkitAdapter.adapt(pt), Map.of(), true, null);
                    }
                }
                checkHits(orbit, anchor, pt);
                if (orbit.config.maxHits() > 0 && orbit.totalHits >= orbit.config.maxHits()) {
                    finishOrbit(orbit, anchor);
                    it.remove();
                    break;
                }
            }
        }
    }

    private boolean shouldStop(ActiveOrbit orbit, Entity anchor) {
        if (orbit.stopNode == null || conditionEvaluator == null) {
            return false;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(orbit.originMeta, BukkitAdapter.adapt(anchor));
        return conditionEvaluator.testEntity(orbit.stopNode, new TargeterConditionEvaluator.EntityEvalContext(
                anchor, anchor.getLocation(), ctx, OrbitalEngine::isMythicMob
        ));
    }

    private void checkHits(ActiveOrbit orbit, Entity anchor, Location pt) {
        double r = orbit.config.hitRadius();
        Collection<Entity> nearby = pt.getWorld().getNearbyEntities(pt, r, r, r);
        for (Entity candidate : nearby) {
            if (!(candidate instanceof LivingEntity) || candidate.isDead() || candidate.getUniqueId().equals(anchor.getUniqueId())) {
                continue;
            }
            Integer prev = orbit.lastHitTick.get(candidate.getUniqueId());
            if (prev != null && (orbit.ticksAlive - prev) < orbit.config.hitIntervalTicks()) {
                continue;
            }
            if (orbit.hitNode != null && conditionEvaluator != null) {
                VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(orbit.originMeta, BukkitAdapter.adapt(candidate));
                boolean ok = conditionEvaluator.testEntity(orbit.hitNode, new TargeterConditionEvaluator.EntityEvalContext(
                        candidate, pt, ctx, OrbitalEngine::isMythicMob
                ));
                if (!ok) {
                    continue;
                }
            }
            orbit.lastHitTick.put(candidate.getUniqueId(), orbit.ticksAlive);
            orbit.totalHits++;
            if (!orbit.config.onHitSkill().isBlank() && skillService != null) {
                var hit = BukkitAdapter.adapt(candidate);
                SkillMetadata source = orbit.originMeta;
                if (orbit.hitAsTrigger) {
                    source = source.deepClone();
                    source.setTrigger(hit);
                }
                skillService.invokeSkill(orbit.config.onHitSkill(), source,
                        hit, BukkitAdapter.adapt(pt), Map.of(), true, null);
            }
            if (orbit.config.maxHits() > 0 && orbit.totalHits >= orbit.config.maxHits()) {
                return;
            }
        }
    }

    private void finishOrbit(ActiveOrbit orbit, Entity anchor) {
        for (BetterModelBridge.VfxHandle h : orbit.vfxHandles) {
            if (h != null) h.close();
        }
        orbit.vfxHandles.clear();
        if (!orbit.config.onEndSkill().isBlank() && skillService != null) {
            AbstractEntity ae = anchor != null ? BukkitAdapter.adapt(anchor) : null;
            skillService.invokeSkill(orbit.config.onEndSkill(), orbit.originMeta, ae,
                    ae != null ? ae.getLocation() : null, Map.of(), true, null);
        }
    }

    private static Particle resolveParticle(String name) {
        if (name == null || name.isBlank()) return null;
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return Particle.WITCH;
        }
    }

    private static boolean isMythicMob(Entity e) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static final class MxOrbitalMechanic implements ITargetedEntitySkill, INoTargetSkill {
        private final OrbitalEngine engine;
        private final OrbitalConfig config;
        private final String slot;
        private final boolean glow;
        private final boolean hitAsTrigger;

        public MxOrbitalMechanic(OrbitalEngine engine, MythicLineConfig mlc) {
            this.engine = engine;
            this.hitAsTrigger = mlc.getBoolean(new String[]{"hitAsTrigger"}, false);
            this.glow = mlc.getBoolean(new String[]{"glow"}, true);
            this.slot = mlc.getString(new String[]{"slot"}, "");
            this.config = new OrbitalConfig(
                    mlc.getInteger(new String[]{"points", "p", "count"}, 3),
                    mlc.getDouble(new String[]{"radius", "r"}, 2.5),
                    mlc.getDouble(new String[]{"yOffset", "yo", "height"}, 1.0),
                    mlc.getDouble(new String[]{"angularVelocity", "av", "speed"}, 180.0),
                    mlc.getInteger(new String[]{"duration", "d", "ticks"}, 100),
                    mlc.getInteger(new String[]{"interval", "i"}, 2),
                    mlc.getDouble(new String[]{"hitRadius", "hr"}, 1.0),
                    mlc.getInteger(new String[]{"maxHits", "mh"}, 0),
                    mlc.getInteger(new String[]{"hitInterval", "hi"}, 10),
                    mlc.getString(new String[]{"particle", "pt"}, "WITCH"),
                    mlc.getString(new String[]{"model", "m"}, ""),
                    mlc.getString(new String[]{"anim", "animation"}, ""),
                    mlc.getFloat(new String[]{"scale", "s"}, 1.0f),
                    mlc.getString(new String[]{"onStartSkill", "onStart", "os"}, ""),
                    mlc.getString(new String[]{"onTickSkill", "onTick", "ot"}, ""),
                    mlc.getString(new String[]{"onHitSkill", "onHit", "oh"}, ""),
                    mlc.getString(new String[]{"onEndSkill", "onEnd", "oe"}, ""),
                    mlc.getString(new String[]{"hitConditions", "conditions", "cond"}, ""),
                    mlc.getString(new String[]{"stopConditions", "stopCond", "sc"}, "")
            );
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            return (caster != null && engine.start(data, caster.getBukkitEntity(), config, slot, glow, hitAsTrigger))
                    ? SkillResult.SUCCESS
                    : SkillResult.INVALID_TARGET;
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return (target != null && engine.start(data, target.getBukkitEntity(), config, slot, glow, hitAsTrigger))
                    ? SkillResult.SUCCESS
                    : SkillResult.INVALID_TARGET;
        }
    }
}
