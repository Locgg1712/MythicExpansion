package dev.mythicexpansion.core.integration;

import dev.mythicexpansion.core.context.OriginResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.SkillTargeter;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Resolves {@code origin=@targeter} expressions via the official public MythicMobs
 * {@link io.lumine.mythic.api.skills.SkillManager#getTargeter(String)} and
 * {@link io.lumine.mythic.api.skills.SkillManager#processTargets(SkillMetadata, SkillTargeter)} APIs.
 */
public final class MythicTargeterOriginProvider implements OriginResolver.TargeterOriginProvider {

    private final SkillMetadata skillMetadata;

    public MythicTargeterOriginProvider(SkillMetadata skillMetadata) {
        this.skillMetadata = skillMetadata;
    }

    @Override
    public List<Location> resolveTargeter(String targeterExpression) {
        if (skillMetadata == null || targeterExpression == null || targeterExpression.isBlank()) {
            return List.of();
        }
        try {
            if (MythicBukkit.inst() == null || MythicBukkit.inst().getSkillManager() == null) {
                return List.of();
            }
            var skillManager = MythicBukkit.inst().getSkillManager();
            SkillTargeter targeter = skillManager.getTargeter(targeterExpression.trim());
            if (targeter == null) {
                return List.of();
            }

            List<Location> resolved = new ArrayList<>();
            SkillMetadata probe = skillMetadata.deepClone();
            SkillMetadata processed = skillManager.processTargets(probe, targeter);
            if (processed != null) {
                Collection<AbstractLocation> locTargets = processed.getLocationTargets();
                if (locTargets != null) {
                    for (AbstractLocation absLoc : locTargets) {
                        Location bukkit = MythicMobsContextBuilder.adaptLocation(absLoc);
                        if (bukkit != null) {
                            resolved.add(bukkit);
                        }
                    }
                }
                if (resolved.isEmpty()) {
                    Collection<AbstractEntity> entTargets = processed.getEntityTargets();
                    if (entTargets != null) {
                        for (AbstractEntity ent : entTargets) {
                            if (ent != null && ent.getLocation() != null) {
                                Location bukkit = MythicMobsContextBuilder.adaptLocation(ent.getLocation());
                                if (bukkit != null) {
                                    resolved.add(bukkit);
                                }
                            }
                        }
                    }
                }
            }
            if (resolved.isEmpty()) {
                AbstractLocation single = skillManager.getLocationTarget(targeter, skillMetadata.deepClone());
                if (single != null) {
                    Location bukkit = MythicMobsContextBuilder.adaptLocation(single);
                    if (bukkit != null) {
                        resolved.add(bukkit);
                    }
                }
            }
            return resolved;
        } catch (Throwable ignored) {
            return List.of();
        }
    }
}
