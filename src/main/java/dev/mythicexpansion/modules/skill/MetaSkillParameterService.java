package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.core.context.ParameterScope;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.integration.MythicTargeterOriginProvider;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Executes nested MythicMobs MetaSkills with isolated {@link ParameterScope} inheritance,
 * default parameter declarations, dynamic expression-evaluated parameters, and custom
 * single- or multi-location origin resolution (including {@code origin=@targeter}).
 */
public final class MetaSkillParameterService {

    private final VariableResolver variableResolver;
    private dev.mythicexpansion.modules.pin.PinEngine pinEngine;

    public MetaSkillParameterService(VariableResolver variableResolver) {
        this.variableResolver = variableResolver;
    }

    public void setPinEngine(dev.mythicexpansion.modules.pin.PinEngine pinEngine) {
        this.pinEngine = pinEngine;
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
        return prepareChildMetadata(
                parentData, targetEntity, targetLocation, rawChildParams, Map.of(), inheritParentParams, originSpec, null
        );
    }

    public SkillMetadata prepareChildMetadata(
            SkillMetadata parentData,
            AbstractEntity targetEntity,
            AbstractLocation targetLocation,
            Map<String, String> rawChildParams,
            Map<String, String> rawDefaults,
            boolean inheritParentParams,
            OriginSpec originSpec,
            OriginResolver.TargeterOriginProvider targeterProvider
    ) {
        List<SkillMetadata> list = prepareChildMetadataList(
                parentData, targetEntity, targetLocation, rawChildParams, rawDefaults,
                inheritParentParams, originSpec, targeterProvider
        );
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * Prepares one or more child {@link SkillMetadata} instances (supporting multi-origin fan-out when
     * {@code origin=@targeter} resolves multiple locations with {@link OriginSpec.SelectionMode#ALL}).
     */
    public List<SkillMetadata> prepareChildMetadataList(
            SkillMetadata parentData,
            AbstractEntity targetEntity,
            AbstractLocation targetLocation,
            Map<String, String> rawChildParams,
            Map<String, String> rawDefaults,
            boolean inheritParentParams,
            OriginSpec originSpec,
            OriginResolver.TargeterOriginProvider targeterProvider
    ) {
        VariableContext parentCtx = MythicMobsContextBuilder.fromSkillMetadata(parentData, targetEntity);
        Map<String, String> evaluatedParams = evaluateParamMap(rawChildParams, parentCtx);
        Map<String, String> evaluatedDefaults = evaluateParamMap(rawDefaults, parentCtx);

        ParameterScope parentScope = getScope(parentData);
        ParameterScope childScope = parentScope.createChild(evaluatedParams, evaluatedDefaults, inheritParentParams);

        if (originSpec == null) {
            return List.of(buildChildClone(parentData, targetEntity, targetLocation, childScope, inheritParentParams, null));
        }

        Location currentOrigin = parentData.getOrigin() != null ? MythicMobsContextBuilder.adaptLocation(parentData.getOrigin()) : null;
        Entity casterBukkit = parentData.getCaster() != null && parentData.getCaster().getEntity() != null
                ? parentData.getCaster().getEntity().getBukkitEntity()
                : null;
        Entity targetBukkit = targetEntity != null ? targetEntity.getBukkitEntity() : null;

        if (originSpec.type() == OriginSpec.OriginType.PIN) {
            OriginSpec.AnchorMissingPolicy missingPolicy = originSpec.emptyPolicy() == OriginSpec.EmptyPolicy.FALLBACK_CASTER
                    ? OriginSpec.AnchorMissingPolicy.FALLBACK_CASTER
                    : OriginSpec.AnchorMissingPolicy.CANCEL;
            OriginResolver.PinOriginProvider pinProvider = pinId -> {
                if (pinEngine == null) return Optional.empty();
                return pinEngine.getLocation(pinId).flatMap(pin -> {
                    org.bukkit.World w = org.bukkit.Bukkit.getServer() != null
                            ? org.bukkit.Bukkit.getWorld(pin.worldName())
                            : null;
                    if (w == null && org.bukkit.Bukkit.getServer() != null) {
                        return Optional.empty();
                    }
                    return Optional.of(new Location(w, pin.x(), pin.y(), pin.z()));
                });
            };
            Optional<Location> resolved = OriginResolver.resolveWithAnchor(
                    originSpec,
                    originSpec.targeterExpression(),
                    missingPolicy,
                    currentOrigin,
                    casterBukkit != null ? casterBukkit.getLocation() : null,
                    pinProvider
            );
            return resolved.map(loc -> List.of(buildChildClone(parentData, targetEntity, targetLocation, childScope, inheritParentParams, loc)))
                    .orElseGet(List::of);
        }

        OriginResolver.TargeterOriginProvider provider = targeterProvider != null
                ? targeterProvider
                : new MythicTargeterOriginProvider(parentData);

        List<Location> origins = OriginResolver.resolveAll(originSpec, currentOrigin, casterBukkit, targetBukkit, provider);
        if (origins.isEmpty()) {
            return List.of();
        }
        List<SkillMetadata> clones = new ArrayList<>(origins.size());
        for (Location loc : origins) {
            clones.add(buildChildClone(parentData, targetEntity, targetLocation, childScope, inheritParentParams, loc));
        }
        return List.copyOf(clones);
    }

    private Map<String, String> evaluateParamMap(Map<String, String> raw, VariableContext ctx) {
        Map<String, String> evaluated = new LinkedHashMap<>();
        if (raw != null) {
            for (Map.Entry<String, String> entry : raw.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()) continue;
                String val = entry.getValue() == null ? "" : variableResolver.resolveString(entry.getValue(), ctx);
                evaluated.put(entry.getKey(), val);
            }
        }
        return evaluated;
    }

    private SkillMetadata buildChildClone(
            SkillMetadata parentData,
            AbstractEntity targetEntity,
            AbstractLocation targetLocation,
            ParameterScope childScope,
            boolean inheritParentParams,
            Location resolvedOrigin
    ) {
        SkillMetadata childMeta = parentData.deepClone();
        childMeta.setMetadata(MythicMobsContextBuilder.PARAMETER_SCOPE_METADATA_KEY, childScope);

        Map<String, String> nativeParams = childMeta.getParameters();
        if (nativeParams != null) {
            try {
                if (!inheritParentParams) {
                    nativeParams.clear();
                }
                nativeParams.putAll(childScope.flatten());
            } catch (UnsupportedOperationException ignored) {
                // ParameterScope metadata remains authoritative
            }
        }

        if (targetEntity != null) {
            childMeta.setEntityTarget(targetEntity);
        }
        if (targetLocation != null) {
            childMeta.setLocationTarget(targetLocation);
        }
        if (resolvedOrigin != null) {
            if (org.bukkit.Bukkit.getServer() != null) {
                childMeta.setOrigin(BukkitAdapter.adapt(resolvedOrigin));
            } else {
                childMeta.setOrigin(new AbstractLocation(
                        childMeta.getOrigin() != null ? childMeta.getOrigin().getWorld() : null,
                        resolvedOrigin.getX(), resolvedOrigin.getY(), resolvedOrigin.getZ(),
                        resolvedOrigin.getYaw(), resolvedOrigin.getPitch()
                ));
            }
            childMeta.setMetadata(MythicMobsContextBuilder.CUSTOM_ORIGIN_SET_KEY, Boolean.TRUE);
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
        return invokeSkill(skillName, parentData, targetEntity, targetLocation, rawChildParams, Map.of(), inheritParentParams, originSpec);
    }

    public boolean invokeSkill(
            String skillName,
            SkillMetadata parentData,
            AbstractEntity targetEntity,
            AbstractLocation targetLocation,
            Map<String, String> rawChildParams,
            Map<String, String> rawDefaults,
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
        List<SkillMetadata> children = prepareChildMetadataList(
                parentData, targetEntity, targetLocation, rawChildParams, rawDefaults,
                inheritParentParams, originSpec, null
        );
        if (children.isEmpty()) {
            return false;
        }
        Skill skill = optSkill.get();
        boolean anyExecuted = false;
        for (SkillMetadata childMeta : children) {
            if (skill.isUsable(childMeta)) {
                skill.execute(childMeta);
                anyExecuted = true;
            }
        }
        return anyExecuted;
    }
}
