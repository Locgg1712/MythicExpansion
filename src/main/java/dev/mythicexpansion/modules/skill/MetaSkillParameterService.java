package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.Skill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Executes nested MythicMobs MetaSkills with isolated {@link ParameterScope} inheritance,
 * dynamic expression-evaluated parameters, and optional custom origin overrides.
 */
public final class MetaSkillParameterService {

    private final VariableResolver variableResolver;

    public MetaSkillParameterService(VariableResolver variableResolver) {
        this.variableResolver = variableResolver;
    }

    public ParameterScope getScope(SkillMetadata data) {
        if (data == null) {
            return ParameterScope.empty();
        }
        return data.getMetadata(ParameterScope.class, MythicMobsContextBuilder.PARAMETER_SCOPE_METADATA_KEY)
                .orElseGet(() -> ParameterScope.root(data.getParameters()));
    }

    /**
     * Builds an isolated child {@link SkillMetadata} clone with evaluated dynamic parameters
     * and optional custom origin without mutating the parent execution metadata.
     */
    public SkillMetadata prepareChildMetadata(
            SkillMetadata parentData,
            AbstractEntity targetEntity,
            AbstractLocation targetLocation,
            Map<String, String> rawChildParams,
            boolean inheritParentParams,
            OriginSpec originSpec
    ) {
        VariableContext parentCtx = MythicMobsContextBuilder.fromSkillMetadata(parentData, targetEntity);
        Map<String, String> evaluatedParams = new LinkedHashMap<>();
        if (rawChildParams != null) {
            for (Map.Entry<String, String> entry : rawChildParams.entrySet()) {
                String evaluated = variableResolver.resolveString(entry.getValue(), parentCtx);
                evaluatedParams.put(entry.getKey(), evaluated);
            }
        }

        ParameterScope parentScope = getScope(parentData);
        ParameterScope childScope = parentScope.createChild(evaluatedParams, inheritParentParams);

        SkillMetadata childMeta = parentData.deepClone();
        childMeta.setMetadata(MythicMobsContextBuilder.PARAMETER_SCOPE_METADATA_KEY, childScope);

        // Also mirror flattened parameters into MythicMobs' native parameter map on the cloned metadata
        Map<String, String> nativeParams = childMeta.getParameters();
        if (nativeParams != null) {
            try {
                if (!inheritParentParams) {
                    nativeParams.clear();
                }
                nativeParams.putAll(childScope.flatten());
            } catch (UnsupportedOperationException ignored) {
                // Some SkillMetadata implementations expose an unmodifiable parameter map;
                // MythicExpansion's ParameterScope metadata remains authoritative.
            }
        }

        if (targetEntity != null) {
            childMeta.setEntityTarget(targetEntity);
        }
        if (targetLocation != null) {
            childMeta.setLocationTarget(targetLocation);
        }

        if (originSpec != null) {
            Location currentOrigin = childMeta.getOrigin() != null ? BukkitAdapter.adapt(childMeta.getOrigin()) : null;
            Entity casterBukkit = childMeta.getCaster() != null && childMeta.getCaster().getEntity() != null
                    ? childMeta.getCaster().getEntity().getBukkitEntity()
                    : null;
            Entity targetBukkit = targetEntity != null ? targetEntity.getBukkitEntity() : null;
            Location resolvedOrigin = OriginResolver.resolve(originSpec, currentOrigin, casterBukkit, targetBukkit);
            if (resolvedOrigin != null) {
                childMeta.setOrigin(BukkitAdapter.adapt(resolvedOrigin));
                childMeta.setMetadata(MythicMobsContextBuilder.CUSTOM_ORIGIN_SET_KEY, Boolean.TRUE);
            }
        }

        return childMeta;
    }

    public boolean invokeSkill(
            String skillName,
            SkillMetadata parentData,
            AbstractEntity targetEntity,
            AbstractLocation targetLocation,
            Map<String, String> rawChildParams,
            boolean inheritParentParams,
            OriginSpec originSpec
    ) {
        if (skillName == null || skillName.isBlank()) {
            return false;
        }
        Optional<Skill> optSkill = MythicBukkit.inst().getSkillManager().getSkill(skillName.trim());
        if (optSkill.isEmpty()) {
            return false;
        }
        SkillMetadata childMeta = prepareChildMetadata(
                parentData, targetEntity, targetLocation, rawChildParams, inheritParentParams, originSpec
        );
        Skill skill = optSkill.get();
        if (skill.isUsable(childMeta)) {
            skill.execute(childMeta);
            return true;
        }
        return false;
    }
}
