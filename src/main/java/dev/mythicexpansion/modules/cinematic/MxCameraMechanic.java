package dev.mythicexpansion.modules.cinematic;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import org.bukkit.entity.Player;

/**
 * MythicMobs mechanic {@code mxCamera} backed by {@link CinematicEngine}.
 */
public final class MxCameraMechanic implements ITargetedEntitySkill, INoTargetSkill {

    private final CinematicEngine engine;
    private final String pathId;
    private final boolean stopMode;

    public MxCameraMechanic(CinematicEngine engine, MythicLineConfig mlc) {
        this.engine = engine;
        this.pathId = mlc.getString(new String[]{"path", "id", "cinematic", "p"}, "");
        this.stopMode = mlc.getBoolean(new String[]{"stop", "cancel"}, false);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return execute(caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return execute(target);
    }

    private SkillResult execute(AbstractEntity target) {
        if (engine == null || target == null || !(target.getBukkitEntity() instanceof Player player)) {
            return SkillResult.INVALID_TARGET;
        }
        if (stopMode) {
            return engine.stop(player, true) ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
        }
        if (pathId.isBlank()) {
            return SkillResult.INVALID_CONFIG;
        }
        return engine.play(player, pathId) ? SkillResult.SUCCESS : SkillResult.CONDITION_FAILED;
    }
}
