package dev.mythicexpansion.modules.projectile;

import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clean-room physical bullet engine backed by Paper {@link ItemDisplay} / {@link TextDisplay} entities
 * (plus optional BetterModel VFX), condition filtering, global concurrency cap, profiler metrics, and raycast stepping.
 */
public final class BulletEngine {

    public enum DisplayType {
        ITEM,
        TEXT
    }

    public record BulletConfig(
            DisplayType displayType,
            String materialName,
            String text,
            double speed,
            double gravity,
            double maxDistance,
            int maxTicks,
            double hitRadius,
            double scale,
            int customModelData,
            String onTickSkill,
            String onHitEntitySkill,
            String onHitBlockSkill,
            String onEndSkill,
            String hitConditions,
            String stopConditions,
            String blockConditions,
            String betterModelId
    ) {
        public BulletConfig {
            displayType = displayType == null ? DisplayType.ITEM : displayType;
            materialName = materialName == null || materialName.isBlank() ? "ARROW" : materialName.trim();
            text = text == null ? "•" : text;
            speed = Double.isFinite(speed) && speed > 0 ? speed : 1.5;
            gravity = Double.isFinite(gravity) ? gravity : 0.0;
            maxDistance = Double.isFinite(maxDistance) && maxDistance > 0 ? maxDistance : 48.0;
            maxTicks = Math.max(1, maxTicks);
            hitRadius = Double.isFinite(hitRadius) && hitRadius > 0 ? hitRadius : 0.45;
            scale = Double.isFinite(scale) && scale > 0 ? scale : 0.5;
            onTickSkill = onTickSkill == null ? "" : onTickSkill.trim();
            onHitEntitySkill = onHitEntitySkill == null ? "" : onHitEntitySkill.trim();
            onHitBlockSkill = onHitBlockSkill == null ? "" : onHitBlockSkill.trim();
            onEndSkill = onEndSkill == null ? "" : onEndSkill.trim();
            hitConditions = hitConditions == null ? "" : hitConditions.trim();
            stopConditions = stopConditions == null ? "" : stopConditions.trim();
            blockConditions = blockConditions == null ? "" : blockConditions.trim();
            betterModelId = betterModelId == null ? "" : betterModelId.trim();
        }

        public BulletConfig(
                DisplayType displayType,
                String materialName,
                String text,
                double speed,
                double gravity,
                double maxDistance,
                int maxTicks,
                double hitRadius,
                double scale,
                int customModelData,
                String onTickSkill,
                String onHitEntitySkill,
                String onHitBlockSkill,
                String onEndSkill
        ) {
            this(displayType, materialName, text, speed, gravity, maxDistance, maxTicks, hitRadius,
                    scale, customModelData, onTickSkill, onHitEntitySkill, onHitBlockSkill, onEndSkill,
                    "", "", "", "");
        }
    }

    private static final class ActiveBullet {
        final UUID id = UUID.randomUUID();
        final BulletConfig config;
        final SkillMetadata originMeta;
        final UUID shooterId;
        final Display display;
        final BetterModelBridge.VfxHandle modelHandle;
        final ConditionExpressionParser.ConditionNode hitNode;
        final ConditionExpressionParser.ConditionNode stopNode;
        final ConditionExpressionParser.ConditionNode blockNode;
        Location position;
        Vector velocity;
        double traveled;
        int ageTicks;

        ActiveBullet(BulletConfig config, SkillMetadata originMeta, UUID shooterId,
                     Display display, BetterModelBridge.VfxHandle modelHandle, Location position, Vector velocity) {
            this.config = config;
            this.originMeta = originMeta;
            this.shooterId = shooterId;
            this.display = display;
            this.modelHandle = modelHandle;
            this.hitNode = config.hitConditions().isBlank() ? null : ConditionExpressionParser.parse(config.hitConditions());
            this.stopNode = config.stopConditions().isBlank() ? null : ConditionExpressionParser.parse(config.stopConditions());
            this.blockNode = config.blockConditions().isBlank() ? null : ConditionExpressionParser.parse(config.blockConditions());
            this.position = position.clone();
            this.velocity = velocity.clone();
        }
    }

    private final Plugin plugin;
    private final MetaSkillParameterService skillService;
    private SchedulerAdapter schedulerAdapter;
    private TargeterConditionEvaluator conditionEvaluator;
    private BetterModelBridge betterModelBridge;
    private EngineProfiler profiler;
    private int maxActiveBullets = 256;
    private final Set<ActiveBullet> activeBullets = ConcurrentHashMap.newKeySet();
    private SchedulerAdapter.CancellableTask tickTask;

    public BulletEngine(Plugin plugin, MetaSkillParameterService skillService) {
        this.plugin = plugin;
        this.skillService = skillService;
        this.schedulerAdapter = new SchedulerAdapter();
    }

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) {
            this.schedulerAdapter = schedulerAdapter;
        }
    }

    public void setConditionEvaluator(TargeterConditionEvaluator conditionEvaluator) {
        this.conditionEvaluator = conditionEvaluator;
    }

    public void setBetterModelBridge(BetterModelBridge betterModelBridge) {
        this.betterModelBridge = betterModelBridge;
    }

    public void setProfiler(EngineProfiler profiler) {
        this.profiler = profiler;
    }

    public void setMaxActiveBullets(int maxActiveBullets) {
        this.maxActiveBullets = Math.max(1, Math.min(4096, maxActiveBullets));
    }

    public int getMaxActiveBullets() {
        return maxActiveBullets;
    }

    /**
     * Pure testable physics step helper advancing position and applying per-tick gravity.
     */
    public static Vector stepPosition(Vector pos, Vector velocity, double gravityPerTick) {
        if (pos == null) {
            return new Vector(0, 0, 0);
        }
        Vector nextVel = velocity == null ? new Vector(0, 0, 0) : velocity.clone();
        nextVel.setY(nextVel.getY() - gravityPerTick);
        return pos.clone().add(nextVel);
    }

    /**
     * Pure testable display scale helper returning a clamped JOML {@link Vector3f}.
     */
    public static Vector3f computeDisplayScale(double rawScale) {
        float clamped = (float) Math.max(0.05, Math.min(8.0, Double.isFinite(rawScale) ? rawScale : 0.5));
        return new Vector3f(clamped, clamped, clamped);
    }

    public void spawnBullet(Location origin, Vector direction, BulletConfig config, SkillMetadata meta, UUID shooterId) {
        if (origin == null || origin.getWorld() == null || config == null) {
            return;
        }
        if (activeBullets.size() >= maxActiveBullets) {
            return;
        }
        World world = origin.getWorld();
        Vector normDir = (direction != null && direction.lengthSquared() > 1e-6)
                ? direction.clone().normalize()
                : origin.getDirection().normalize();
        Vector velocity = normDir.multiply(config.speed());

        Display display = spawnDisplayEntity(world, origin, config);
        BetterModelBridge.VfxHandle modelHandle = null;
        if (!config.betterModelId().isBlank() && betterModelBridge != null && betterModelBridge.isAvailable()) {
            try {
                BetterModelBridge.VfxRequest req = new BetterModelBridge.VfxRequest(
                        config.betterModelId(), "idle", origin, display,
                        Math.max(1, config.maxTicks()), (float) config.scale(),
                        false, 0, 0.0, 0.0f, false, ""
                );
                modelHandle = betterModelBridge.spawnVfx(req);
            } catch (Throwable ignored) {
                modelHandle = null;
            }
        }
        SkillMetadata cloned = meta != null ? meta.deepClone() : null;
        ActiveBullet bullet = new ActiveBullet(config, cloned, shooterId, display, modelHandle, origin, velocity);
        activeBullets.add(bullet);
        ensureTaskRunning();
    }

    private Display spawnDisplayEntity(World world, Location loc, BulletConfig config) {
        Vector3f scaleVec = computeDisplayScale(config.scale());
        Transformation transform = new Transformation(
                new Vector3f(0, 0, 0),
                new Quaternionf(),
                scaleVec,
                new Quaternionf()
        );
        if (config.displayType() == DisplayType.TEXT) {
            return world.spawn(loc, TextDisplay.class, td -> {
                td.text(Component.text(config.text()));
                td.setBillboard(Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                td.setTransformation(transform);
                td.setPersistent(false);
            });
        }
        Material mat = Material.matchMaterial(config.materialName().toUpperCase(Locale.ROOT));
        if (mat == null || !mat.isItem()) {
            mat = Material.ARROW;
        }
        ItemStack stack = new ItemStack(mat);
        if (config.customModelData() > 0 && stack.getItemMeta() != null) {
            var meta = stack.getItemMeta();
            meta.setCustomModelData(config.customModelData());
            stack.setItemMeta(meta);
        }
        return world.spawn(loc, ItemDisplay.class, id -> {
            id.setItemStack(stack);
            id.setBillboard(Display.Billboard.CENTER);
            id.setTransformation(transform);
            id.setPersistent(false);
        });
    }

    private void ensureTaskRunning() {
        if (plugin == null || !plugin.isEnabled() || tickTask != null) {
            return;
        }
        tickTask = schedulerAdapter.runGlobalRepeating(plugin, this::profiledTickAll, 1L, 1L);
    }

    private void profiledTickAll() {
        long start = profiler != null ? System.nanoTime() : 0L;
        try {
            tickAll();
        } finally {
            if (profiler != null) {
                profiler.recordNanos("BulletEngine", System.nanoTime() - start);
            }
        }
    }

    private void tickAll() {
        if (activeBullets.isEmpty()) {
            if (tickTask != null) {
                tickTask.cancel();
                tickTask = null;
            }
            return;
        }
        Iterator<ActiveBullet> it = activeBullets.iterator();
        while (it.hasNext()) {
            ActiveBullet bullet = it.next();
            if (bullet.display == null || !bullet.display.isValid() || bullet.position.getWorld() == null) {
                cleanup(bullet);
                it.remove();
                continue;
            }
            bullet.ageTicks++;
            if (bullet.stopNode != null && checkLocationCondition(bullet, bullet.stopNode, bullet.position)) {
                finishBullet(bullet, bullet.config.onEndSkill(), null, bullet.position);
                it.remove();
                continue;
            }
            Vector step = bullet.velocity.clone();
            bullet.velocity.setY(bullet.velocity.getY() - bullet.config.gravity());
            double stepDist = step.length();
            if (stepDist < 1e-5) {
                finishBullet(bullet, bullet.config.onEndSkill(), null, bullet.position);
                it.remove();
                continue;
            }

            World world = bullet.position.getWorld();
            RayTraceResult hit = world.rayTrace(
                    bullet.position,
                    step.clone().normalize(),
                    stepDist,
                    FluidCollisionMode.NEVER,
                    true,
                    bullet.config.hitRadius(),
                    entity -> entity instanceof LivingEntity
                            && (bullet.shooterId == null || !entity.getUniqueId().equals(bullet.shooterId))
                            && !entity.equals(bullet.display)
            );

            if (hit != null) {
                Location hitLoc = hit.getHitPosition().toLocation(world);
                if (hit.getHitEntity() != null) {
                    if (bullet.hitNode == null || checkEntityCondition(bullet, bullet.hitNode, hit.getHitEntity())) {
                        finishBullet(bullet, bullet.config.onHitEntitySkill(), hit.getHitEntity(), hitLoc);
                        it.remove();
                        continue;
                    }
                } else {
                    if (bullet.blockNode == null || checkLocationCondition(bullet, bullet.blockNode, hitLoc)) {
                        finishBullet(bullet, bullet.config.onHitBlockSkill(), null, hitLoc);
                        it.remove();
                        continue;
                    }
                }
            }

            Vector nextVec = bullet.position.toVector().add(step);
            bullet.position = nextVec.toLocation(world, bullet.position.getYaw(), bullet.position.getPitch());
            bullet.traveled += stepDist;
            bullet.display.teleport(bullet.position);

            if (!bullet.config.onTickSkill().isBlank()) {
                invokeSkill(bullet, bullet.config.onTickSkill(), null, bullet.position);
            }
            if (bullet.ageTicks >= bullet.config.maxTicks() || bullet.traveled >= bullet.config.maxDistance()) {
                finishBullet(bullet, bullet.config.onEndSkill(), null, bullet.position);
                it.remove();
            }
        }
    }

    private boolean checkEntityCondition(ActiveBullet bullet, ConditionExpressionParser.ConditionNode node, Entity target) {
        if (conditionEvaluator == null || node == null) return true;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(bullet.originMeta, BukkitAdapter.adapt(target));
        TargeterConditionEvaluator.EntityEvalContext evalCtx = new TargeterConditionEvaluator.EntityEvalContext(
                target, target.getLocation(), ctx, BulletEngine::isMythicMob
        );
        return conditionEvaluator.testEntity(node, evalCtx);
    }

    private boolean checkLocationCondition(ActiveBullet bullet, ConditionExpressionParser.ConditionNode node, Location loc) {
        if (conditionEvaluator == null || node == null) return true;
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(bullet.originMeta, null);
        TargeterConditionEvaluator.LocationEvalContext evalCtx =
                new TargeterConditionEvaluator.LocationEvalContext(loc, bullet.position, ctx);
        return conditionEvaluator.testLocation(node, evalCtx);
    }

    private static boolean isMythicMob(Entity e) {
        try {
            return MythicBukkit.inst() != null && MythicBukkit.inst().getMobManager().isMythicMob(e);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void finishBullet(ActiveBullet bullet, String primarySkill, Entity target, Location loc) {
        if (primarySkill != null && !primarySkill.isBlank()) {
            invokeSkill(bullet, primarySkill, target, loc);
        }
        if (!bullet.config.onEndSkill().isBlank() && !bullet.config.onEndSkill().equals(primarySkill)) {
            invokeSkill(bullet, bullet.config.onEndSkill(), target, loc);
        }
        cleanup(bullet);
    }

    private void invokeSkill(ActiveBullet bullet, String skillName, Entity target, Location loc) {
        if (skillService == null || bullet.originMeta == null || skillName == null || skillName.isBlank()) {
            return;
        }
        AbstractEntity absTarget = target != null ? BukkitAdapter.adapt(target) : null;
        AbstractLocation absLoc = loc != null ? BukkitAdapter.adapt(loc) : null;
        skillService.invokeSkill(skillName, bullet.originMeta, absTarget, absLoc,
                Map.of("bullet_ticks", String.valueOf(bullet.ageTicks)), true, null);
    }

    private void cleanup(ActiveBullet bullet) {
        if (bullet.modelHandle != null) {
            try {
                bullet.modelHandle.close();
            } catch (Throwable ignored) {}
        }
        if (bullet.display != null && bullet.display.isValid()) {
            bullet.display.remove();
        }
    }

    public int getActiveCount() {
        return activeBullets.size();
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (ActiveBullet bullet : activeBullets) {
            cleanup(bullet);
        }
        activeBullets.clear();
    }
}
