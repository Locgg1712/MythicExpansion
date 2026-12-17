package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.placeholders.PlaceholderManager;
import io.lumine.mythic.core.skills.placeholders.Placeholder;

import java.util.function.Function;
import java.util.UUID;

/**
 * Registers MythicExpansion placeholders through the official MythicMobs {@link PlaceholderManager}.
 * Supported tags:
 * <ul>
 *     <li>{@code <mx.math.<expression>>} — evaluates math expression dynamically</li>
 *     <li>{@code <mx.param.<name>>} — reads MetaSkill parameter from isolated ParameterScope</li>
 *     <li>{@code <mx.var.<name>>} — resolves scoped variable</li>
 *     <li>{@code <mx.boss.phase>} — returns current boss phase id for the caster</li>
 * </ul>
 */
public final class MxPlaceholderRegistrar {

    private final VariableResolver variableResolver;
    private final Function<UUID, String> bossPhaseLookup;

    public MxPlaceholderRegistrar(VariableResolver variableResolver, Function<UUID, String> bossPhaseLookup) {
        this.variableResolver = variableResolver;
        this.bossPhaseLookup = bossPhaseLookup;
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
    }

    private static String formatNumber(double value) {
        if (Math.floor(value) == value && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }
}
