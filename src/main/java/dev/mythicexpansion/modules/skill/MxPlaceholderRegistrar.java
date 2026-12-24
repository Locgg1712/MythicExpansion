package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.placeholders.PlaceholderManager;
import io.lumine.mythic.core.skills.placeholders.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Registers MythicExpansion placeholders through the official MythicMobs {@link PlaceholderManager}.
 * Supported tags:
 * <ul>
 *     <li>{@code <mx.math.<expression>>} — evaluates math expression dynamically</li>
 *     <li>{@code <mx.param.<name>>} — reads MetaSkill parameter from isolated ParameterScope</li>
 *     <li>{@code <mx.var.<name>>} — resolves scoped variable</li>
 *     <li>{@code <mx.boss.phase>} — returns current boss phase id for the caster</li>
 *     <li>{@code <mx.boss.phase_time>} — returns elapsed seconds in the current boss phase</li>
 *     <li>{@code <mx.boss.topthreat>} — returns name/UUID of highest-threat entity on the boss</li>
 *     <li>{@code <mx.damage.last>} — returns last calculated MythicExpansion damage dealt to entity</li>
 *     <li>{@code <mx.damage.element>} — returns last MythicExpansion damage element hit on entity</li>
 *     <li>{@code <mx.damage.crit>} — returns whether last hit on entity was a critical hit</li>
 *     <li>{@code <mx.weapon.form>} — returns active form for player's held class weapon</li>
 *     <li>{@code <mx.weapon.cooldown.<trigger>>} — returns remaining cooldown seconds for trigger</li>
 * </ul>
 */
public final class MxPlaceholderRegistrar {

    private final VariableResolver variableResolver;
    private final Function<UUID, String> bossPhaseLookup;
    private final AiAndBossEngine aiAndBossEngine;
    private final DamageEngine damageEngine;
    private final WeaponRegistry weaponRegistry;
    private final WeaponSkillEngine weaponSkillEngine;
    private final WeaponCooldownManager weaponCooldownManager;

    public MxPlaceholderRegistrar(VariableResolver variableResolver, Function<UUID, String> bossPhaseLookup) {
        this.variableResolver = variableResolver;
        this.bossPhaseLookup = bossPhaseLookup;
        this.aiAndBossEngine = null;
        this.damageEngine = null;
        this.weaponRegistry = null;
        this.weaponSkillEngine = null;
        this.weaponCooldownManager = null;
    }

    public MxPlaceholderRegistrar(
            VariableResolver variableResolver,
            AiAndBossEngine aiAndBossEngine,
            DamageEngine damageEngine
    ) {
        this(variableResolver, aiAndBossEngine, damageEngine, null, null, null);
    }

    public MxPlaceholderRegistrar(
            VariableResolver variableResolver,
            AiAndBossEngine aiAndBossEngine,
            DamageEngine damageEngine,
            WeaponRegistry weaponRegistry,
            WeaponSkillEngine weaponSkillEngine,
            WeaponCooldownManager weaponCooldownManager
    ) {
        this.variableResolver = variableResolver;
        this.aiAndBossEngine = aiAndBossEngine;
        this.bossPhaseLookup = aiAndBossEngine != null ? aiAndBossEngine::getCurrentPhase : id -> "none";
        this.damageEngine = damageEngine;
        this.weaponRegistry = weaponRegistry;
        this.weaponSkillEngine = weaponSkillEngine;
        this.weaponCooldownManager = weaponCooldownManager;
    }

    @SuppressWarnings("removal")
    public void registerAll(PlaceholderManager manager) {
        if (manager == null) {
            return;
        }
        manager.register("mx.math", Placeholder.meta((meta, arg) -> {
            if (arg == null || arg.isBlank()) return "0";
            SkillMetadata skillMeta = meta instanceof SkillMetadata sm ? sm : null;
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(skillMeta, null);
            double value = variableResolver.resolveDouble(arg, ctx, 0.0);
            return formatNumber(value);
        }));

        manager.register("mx.param", Placeholder.meta((meta, arg) -> {
            if (arg == null || arg.isBlank()) return "";
            SkillMetadata skillMeta = meta instanceof SkillMetadata sm ? sm : null;
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(skillMeta, null);
            return ctx.getParameterScope().getOrDefault(arg, "");
        }));

        manager.register("mx.var", Placeholder.meta((meta, arg) -> {
            if (arg == null || arg.isBlank()) return "";
            SkillMetadata skillMeta = meta instanceof SkillMetadata sm ? sm : null;
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(skillMeta, null);
            return variableResolver.resolveRawKey(arg, ctx).orElse("");
        }));

        manager.register("mx.boss.phase", Placeholder.entity((entity, arg) -> {
            if (entity == null || bossPhaseLookup == null) return "none";
            String phase = bossPhaseLookup.apply(entity.getUniqueId());
            return phase != null ? phase : "none";
        }));

        manager.register("mx.boss.phase_time", Placeholder.entity((entity, arg) -> {
            if (entity == null || aiAndBossEngine == null) return "0";
            return formatNumber(Math.floor(aiAndBossEngine.getPhaseElapsedSeconds(entity.getUniqueId())));
        }));

        manager.register("mx.boss.topthreat", Placeholder.entity((entity, arg) -> {
            if (entity == null || aiAndBossEngine == null) return "none";
            return aiAndBossEngine.getTopThreat(entity.getUniqueId())
                    .map(id -> {
                        Entity top = Bukkit.getEntity(id);
                        return top != null ? top.getName() : id.toString();
                    })
                    .orElse("none");
        }));

        manager.register("mx.damage.last", Placeholder.entity((entity, arg) -> {
            if (entity == null || damageEngine == null) return "0";
            return damageEngine.getLastDamage(entity.getUniqueId())
                    .map(res -> formatNumber(res.finalDamage()))
                    .orElse("0");
        }));

        manager.register("mx.damage.element", Placeholder.entity((entity, arg) -> {
            if (entity == null || damageEngine == null) return "PHYSICAL";
            return damageEngine.getLastDamage(entity.getUniqueId())
                    .map(res -> res.element().id())
                    .orElse("PHYSICAL");
        }));

        manager.register("mx.damage.crit", Placeholder.entity((entity, arg) -> {
            if (entity == null || damageEngine == null) return "false";
            return damageEngine.getLastDamage(entity.getUniqueId())
                    .map(res -> Boolean.toString(res.critical()))
                    .orElse("false");
        }));

        manager.register("mx.damage.post", Placeholder.entity((entity, arg) -> {
            if (entity == null || damageEngine == null) return "0";
            return damageEngine.getLastDamage(entity.getUniqueId())
                    .map(res -> formatNumber(res.finalDamage()))
                    .orElse("0");
        }));

        manager.register("mx.weapon.form", Placeholder.entity((entity, arg) -> {
            if (entity == null || weaponSkillEngine == null) return "DEFAULT";
            if (arg != null && !arg.isBlank()) {
                return weaponSkillEngine.getForm(entity.getUniqueId(), arg.trim(), "MELEE");
            }
            if (weaponRegistry != null && entity.getBukkitEntity() instanceof Player player) {
                Optional<WeaponDefinition> w = weaponRegistry.resolveItem(player.getInventory().getItemInMainHand());
                if (w.isPresent()) {
                    return weaponSkillEngine.getForm(player.getUniqueId(), w.get());
                }
            }
            return weaponSkillEngine.getForm(entity.getUniqueId(), "amethyst_form", "MELEE");
        }));

        manager.register("mx.weapon.cooldown", Placeholder.entity((entity, arg) -> {
            if (entity == null || weaponCooldownManager == null || weaponRegistry == null) return "0";
            if (!(entity.getBukkitEntity() instanceof Player player)) return "0";
            Optional<WeaponDefinition> w = weaponRegistry.resolveItem(player.getInventory().getItemInMainHand());
            if (w.isEmpty()) return "0";
            Optional<WeaponTriggerType> trig = WeaponTriggerType.parse(arg);
            if (trig.isEmpty()) return "0";
            double rem = weaponCooldownManager.getRemainingSeconds(player.getUniqueId(), w.get().id(), trig.get());
            return String.format(Locale.ROOT, "%.1f", rem);
        }));

        manager.register("mx.skill.power", Placeholder.meta((meta, arg) -> {
            if (meta instanceof SkillMetadata sm) {
                return formatNumber(sm.getPower());
            }
            return "1";
        }));

        manager.register("mx.random.uuid", Placeholder.meta((meta, arg) -> UUID.randomUUID().toString()));

        manager.register("mx.round", Placeholder.meta((meta, arg) -> {
            if (arg == null || arg.isBlank()) return "0";
            SkillMetadata skillMeta = meta instanceof SkillMetadata sm ? sm : null;
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(skillMeta, null);
            String[] parts = arg.split(",", 2);
            double val = variableResolver.resolveDouble(parts[0].trim(), ctx, 0.0);
            int decimals = parts.length > 1 ? Math.max(0, Math.min(10, variableResolver.resolveInt(parts[1].trim(), ctx, 0))) : 0;
            double scale = Math.pow(10.0, decimals);
            return formatNumber(Math.round(val * scale) / scale);
        }));
    }

    private static String formatNumber(double value) {
        if (Math.floor(value) == value && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }
}
