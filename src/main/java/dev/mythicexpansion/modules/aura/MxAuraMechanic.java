package dev.mythicexpansion.modules.aura;

import dev.mythicexpansion.core.integration.SyncMechanic;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/**
 * MythicMobs mechanics and conditions backed by {@link AuraEngine}:
 * <ul>
 *     <li>{@code mxAura} (aliases: {@code mxTerminable}, {@code mxChannel}, {@code mxBuff})</li>
 *     <li>{@code mxRemoveAura} (alias: {@code mxEndAura})</li>
 *     <li>{@code mxHasAura} condition (aliases: {@code mxAuraActive}, {@code mxAuraStacks})</li>
 * </ul>
 */
public final class MxAuraMechanic implements SyncMechanic, ITargetedEntitySkill, INoTargetSkill {

    private final AuraEngine engine;
    private final AuraEngine.AuraConfig config;

    public MxAuraMechanic(AuraEngine engine, MythicLineConfig mlc) {
        this.engine = engine;
        this.config = new AuraEngine.AuraConfig(
                mlc.getString(new String[]{"auraName", "name", "aura", "n"}, "mx_aura"),
                mlc.getInteger(new String[]{"duration", "ticks", "d"}, 100),
                mlc.getInteger(new String[]{"interval", "tickInterval", "i"}, 10),
                mlc.getInteger(new String[]{"maxStacks", "stacks", "ms"}, 1),
                mlc.getInteger(new String[]{"charges", "c"}, 0),
                mlc.getString(new String[]{"onStartSkill", "onStart", "os"}, ""),
                mlc.getString(new String[]{"onTickSkill", "onTick", "ot"}, ""),
                mlc.getString(new String[]{"onEndSkill", "onEnd", "oe"}, ""),
                mlc.getString(new String[]{"terminateConditions", "terminate", "tc"}, ""),
                mlc.getString(new String[]{"onTerminateSkill", "onTerminate", "oterm"}, ""),
                mlc.getBoolean(new String[]{"cancelOnDeath", "cod"}, true),
                mlc.getBoolean(new String[]{"cancelOnDamage", "codmg"}, false),
                mlc.getBoolean(new String[]{"cancelOnMove", "com"}, false),
                mlc.getString(new String[]{"onAttackSkill", "onAttack", "oa"}, ""),
                mlc.getString(new String[]{"onShootSkill", "onShoot", "osh"}, ""),
                mlc.getString(new String[]{"onDeathSkill", "onDeath", "od"}, ""),
                mlc.getBoolean(new String[]{"rebound", "reboundProjectiles", "reflect"}, false),
                mlc.getBoolean(new String[]{"deep", "terminateChildren", "cascade"}, false),
                parseComponents(mlc.getString(new String[]{"components", "comp", "effects"}, "")),
                parseStatModifiers(mlc.getString(new String[]{"statModifiers", "stats", "stat"}, "")),
                mlc.getString(new String[]{"parentAura", "parent", "pa"}, ""),
                mlc.getString(new String[]{"onBlockBreakSkill", "onBlockBreak", "obb"}, ""),
                mlc.getString(new String[]{"onBlockPlaceSkill", "onBlockPlace", "obp"}, ""),
                mlc.getString(new String[]{"onInteractSkill", "onInteract", "oint"}, ""),
                mlc.getString(new String[]{"onLeftClickSkill", "onLeftClick", "olc"}, ""),
                mlc.getString(new String[]{"onChatSkill", "onChat", "och"}, ""),
                mlc.getString(new String[]{"onPlayerInputSkill", "onInput", "onPlayerInput", "opi"}, ""),
                mlc.getString(new String[]{"onDamagedSkill", "onDamaged", "odmg"}, ""),
                mlc.getDouble(new String[]{"absorb", "absorbAmount", "shield"}, 0.0),
                mlc.getBoolean(new String[]{"triggerOnAbsorbed", "triggerOnAbsorb", "onAbsorbed", "toa"}, true)
        );
    }

    public static java.util.Set<String> parseComponents(String raw) {
        if (raw == null || raw.isBlank()) {
            return java.util.Set.of();
        }
        java.util.Set<String> set = new java.util.LinkedHashSet<>();
        for (String part : raw.split("[,;]")) {
            String trimmed = part.trim().toUpperCase(java.util.Locale.ROOT);
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return set;
    }

    public static java.util.Map<String, Double> parseStatModifiers(String raw) {
        if (raw == null || raw.isBlank()) {
            return java.util.Map.of();
        }
        java.util.Map<String, Double> map = new java.util.LinkedHashMap<>();
        for (String part : raw.split("[,;]")) {
            String trimmed = part.trim();
            int sep = trimmed.indexOf(':');
            if (sep <= 0) sep = trimmed.indexOf('=');
            if (sep <= 0 || sep >= trimmed.length() - 1) continue;
            String key = trimmed.substring(0, sep).trim().toUpperCase(java.util.Locale.ROOT);
            try {
                double val = Double.parseDouble(trimmed.substring(sep + 1).trim());
                if (Double.isFinite(val)) {
                    map.put(key, val);
                }
            } catch (NumberFormatException ignored) {
                // Skip invalid number entries
            }
        }
        return map;
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return apply(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return apply(data, target);
    }

    private SkillResult apply(SkillMetadata data, AbstractEntity entity) {
        if (entity == null || engine == null) {
            return SkillResult.INVALID_TARGET;
        }
        Entity bukkit = entity.getBukkitEntity();
        Location startLoc = bukkit != null ? bukkit.getLocation() : null;
        engine.applyAura(entity.getUniqueId(), config, data, startLoc);
        return SkillResult.SUCCESS;
    }

    public static final class MxRemoveAuraMechanic implements SyncMechanic, ITargetedEntitySkill, INoTargetSkill {
        private final AuraEngine engine;
        private final String auraName;
        private final boolean terminated;

        public MxRemoveAuraMechanic(AuraEngine engine, MythicLineConfig mlc) {
            this.engine = engine;
            this.auraName = mlc.getString(new String[]{"auraName", "name", "aura", "n"}, "");
            this.terminated = mlc.getBoolean(new String[]{"terminated", "term"}, false);
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            return remove(caster);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return remove(target);
        }

        private SkillResult remove(AbstractEntity entity) {
            if (entity == null || auraName.isBlank() || engine == null) {
                return SkillResult.INVALID_CONFIG;
            }
            return engine.removeAura(entity.getUniqueId(), auraName, terminated)
                    ? SkillResult.SUCCESS
                    : SkillResult.CONDITION_FAILED;
        }
    }

    public static final class MxHasAuraCondition implements IEntityCondition {
        private final AuraEngine engine;
        private final String auraName;
        private final int minStacks;

        public MxHasAuraCondition(AuraEngine engine, MythicLineConfig mlc) {
            this.engine = engine;
            this.auraName = mlc.getString(new String[]{"auraName", "name", "aura", "n"}, "");
            this.minStacks = Math.max(1, mlc.getInteger(new String[]{"minStacks", "stacks", "s"}, 1));
        }

        @Override
        public boolean check(AbstractEntity entity) {
            if (entity == null || auraName.isBlank() || engine == null) {
                return false;
            }
            return engine.getStacks(entity.getUniqueId(), auraName) >= minStacks;
        }
    }
}
