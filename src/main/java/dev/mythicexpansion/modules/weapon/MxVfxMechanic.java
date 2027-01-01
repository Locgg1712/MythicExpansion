package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.core.integration.SyncMechanic;
import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * {@code mxVfx} / {@code mxBetterModel} / {@code mxModelVfx} mechanic that spawns animated
 * 3D BetterModel DummyTracker VFX at a caster, target entity, or location, with graceful
 * amethyst/arcane particle fallback when BetterModel is unavailable.
 */
public final class MxVfxMechanic implements SyncMechanic, INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {

    private final BetterModelBridge bridge;
    private final VariableResolver variableResolver;
    private final String modelIdExpr;
    private final String animExpr;
    private final String durationExpr;
    private final String scaleExpr;
    private final boolean follow;
    private final boolean glow;
    private final String glowColorRaw;
    private final String forwardExpr;
    private final String sideExpr;
    private final String upExpr;
    private final String yawOffsetExpr;
    private final boolean usePitch;
    private final String fallbackParticle;
    private final String slot;
    private final String action;
    private final boolean viewerOnly;
    private final boolean faceCaster;
    private final boolean perTarget;

    public MxVfxMechanic(
            BetterModelBridge bridge,
            VariableResolver variableResolver,
            MythicLineConfig config
    ) {
        this.bridge = bridge;
        this.variableResolver = variableResolver;
        this.modelIdExpr = config.getString(new String[]{"model", "m", "mid"}, "");
        this.animExpr = config.getString(new String[]{"anim", "animation", "state", "a"}, "");
        this.durationExpr = config.getString(new String[]{"duration", "d", "ticks"}, "40");
        this.scaleExpr = config.getString(new String[]{"scale", "s"}, "1.0");
        this.follow = config.getBoolean(new String[]{"follow", "f"}, false);
        this.glow = config.getBoolean(new String[]{"glow", "g"}, false);
        this.glowColorRaw = config.getString(new String[]{"glowColor", "color", "c"}, "#B967FF");
        this.forwardExpr = config.getString(new String[]{"forward", "fwd"}, "0");
        this.sideExpr = config.getString(new String[]{"side", "right"}, "0");
        this.upExpr = config.getString(new String[]{"up", "oy", "yOffset"}, "0");
        this.yawOffsetExpr = config.getString(new String[]{"yawOffset", "yaw"}, "0");
        this.usePitch = config.getBoolean(new String[]{"usePitch", "pitch"}, false);
        this.slot = config.getString(new String[]{"slot"}, "");
        this.action = config.getString(new String[]{"action"}, "spawn");
        this.viewerOnly = config.getBoolean(new String[]{"viewerOnly", "onlyCaster", "casterOnly"}, false);
        this.faceCaster = config.getBoolean(new String[]{"faceCaster", "billboard", "faceViewer"}, false);
        this.perTarget = config.getBoolean(new String[]{"perTarget", "targetSlot"}, false);
        this.fallbackParticle = config.getString(new String[]{"fallbackParticle", "particle"}, "DRAGON_BREATH");
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        if (caster == null || caster.getBukkitEntity() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        return spawn(data, caster, caster.getBukkitEntity().getLocation());
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        if (target == null || target.getBukkitEntity() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        return spawn(data, target, target.getBukkitEntity().getLocation());
    }

    @Override
    public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
        if (target == null || target.getWorld() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        Location loc = io.lumine.mythic.bukkit.BukkitAdapter.adapt(target);
        return spawn(data, null, loc);
    }

    private SkillResult spawn(SkillMetadata data, AbstractEntity targetEntity, Location baseLocation) {
        if (baseLocation == null || baseLocation.getWorld() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, targetEntity);
        String modelId = variableResolver.resolveString(modelIdExpr, ctx).trim();
        String anim = variableResolver.resolveString(animExpr, ctx).trim();
        int duration = Math.max(1, Math.min(600, variableResolver.resolveInt(durationExpr, ctx, 40)));
        float scale = (float) Math.max(0.05, Math.min(12.0, variableResolver.resolveDouble(scaleExpr, ctx, 1.0)));
        var owner = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        String resolvedSlot = (slot == null || slot.isBlank()) ? "" : variableResolver.resolveString(slot, ctx).trim();
        if (!resolvedSlot.isEmpty() && perTarget && targetEntity != null) {
            resolvedSlot = resolvedSlot + ":" + targetEntity.getUniqueId();
        }
        boolean named = !resolvedSlot.isEmpty();
        if (named && owner == null) return SkillResult.INVALID_TARGET;
        if (named && "close".equalsIgnoreCase(action)) {
            bridge.closeSlot(owner.getUniqueId(), resolvedSlot);
            return SkillResult.SUCCESS;
        }
        if (named && "animate".equalsIgnoreCase(action)) {
            bridge.animateSlot(owner.getUniqueId(), resolvedSlot, anim);
            return SkillResult.SUCCESS;
        }
        double fwd = variableResolver.resolveDouble(forwardExpr, ctx, 0.0);
        double side = variableResolver.resolveDouble(sideExpr, ctx, 0.0);
        double up = variableResolver.resolveDouble(upExpr, ctx, 0.0);
        float yawOff = (float) variableResolver.resolveDouble(yawOffsetExpr, ctx, 0.0);
        int rgb = BetterModelBridge.parseHexRgb(glowColorRaw, 0xB967FF);

        Entity followEntity = (follow && targetEntity != null) ? targetEntity.getBukkitEntity() : null;
        Player viewer = (owner != null && owner.getBukkitEntity() instanceof Player p) ? p : null;
        BetterModelBridge.VfxRequest req = new BetterModelBridge.VfxRequest(
                modelId,
                anim,
                baseLocation.clone(),
                followEntity,
                duration,
                scale,
                glow,
                rgb,
                up,
                yawOff,
                usePitch,
                fallbackParticle,
                fwd,
                side,
                viewer,
                viewerOnly,
                faceCaster
        );
        if (named) bridge.playInSlot(owner.getUniqueId(), resolvedSlot, req);
        else bridge.spawnVfx(req);
        return SkillResult.SUCCESS;
    }
}
