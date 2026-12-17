package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.registry.ComponentDescriptor;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;
import io.lumine.mythic.api.skills.conditions.ISkillMetaCondition;

import java.util.Locale;

/**
 * Capability condition ({@code mxCapable} / {@code mxPremium}) reporting whether MythicExpansion
 * (or a specific named module/feature) is installed and active.
 * Never impersonates or alters MythicMobs license verification.
 */
public final class MxCapableCondition implements IEntityCondition, ISkillMetaCondition {

    private final ComponentRegistry registry;
    private final String feature;

    public MxCapableCondition(ComponentRegistry registry, MythicLineConfig config) {
        this.registry = registry;
        this.feature = config.getString(new String[]{"feature", "module", "f"}, "").trim();
    }

    @Override
    public boolean check(AbstractEntity entity) {
        return isCapable();
    }

    @Override
    public boolean check(SkillMetadata data) {
        return isCapable();
    }

    public boolean isCapable() {
        if (feature.isEmpty()) {
            return true;
        }
        String norm = feature.toLowerCase(Locale.ROOT);
        for (ComponentDescriptor desc : registry.listAll()) {
            if (desc.module().toLowerCase(Locale.ROOT).equals(norm)
                    || desc.canonicalName().toLowerCase(Locale.ROOT).equals(norm)) {
                return true;
            }
        }
        return false;
    }
}
