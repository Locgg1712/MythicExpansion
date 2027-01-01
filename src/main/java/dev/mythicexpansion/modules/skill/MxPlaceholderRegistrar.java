package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.skill.placeholders.MxAnglePitchPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxAngleYawPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxAuraRemainingPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxAuraStacksPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxBoolPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxBossPhasePlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxBossPhaseTimePlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxBossTopThreatPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxColorPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDamageCritPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDamageElementPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDamageLastPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDamagePostPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDamageTagsPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDurationPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxIfPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxIterCountPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxIterIndexPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxMathPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxParamPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxPlaceholderServices;
import dev.mythicexpansion.modules.skill.placeholders.MxRandomUuidPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxRoundPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxSkillPowerPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxVarPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxVecForwardPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxVecRightPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxVecRotatePlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxVecUpPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxWeaponCooldownPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxWeaponFormPlaceholder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import io.lumine.mythic.api.skills.placeholders.PlaceholderManager;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;

/**
 * Registers all 30 MythicExpansion placeholders through the non-deprecated MythicMobs {@code 5.14+}
 * class-based {@code @MythicPlaceholder} / {@link PlaceholderManager#register(Class)} API.
 * Supported tags:
 * <ul>
 *     <li>{@code <mx.math.<expression>>} — evaluates math expression dynamically</li>
 *     <li>{@code <mx.param.<name>>} — reads MetaSkill parameter from isolated ParameterScope</li>
 *     <li>{@code <mx.var.<name>>} — resolves scoped variable</li>
 *     <li>{@code <mx.boss.phase>} — returns current boss phase id for the caster</li>
 *     <li>{@code <mx.boss.phase_time>} — returns elapsed seconds in the current boss phase</li>
 *     <li>{@code <mx.boss.topthreat>} — returns name/UUID of highest-threat entity on the boss</li>
 *     <li>{@code <mx.damage.last>} / {@code post} / {@code element} / {@code crit} / {@code tags}</li>
 *     <li>{@code <mx.weapon.form>} — returns active form for player's held class weapon</li>
 *     <li>{@code <mx.weapon.cooldown.<trigger>>} — returns remaining cooldown seconds for trigger</li>
 *     <li>{@code <mx.aura.stacks.<name>>} / {@code <mx.aura.remaining.<name>>} — terminable aura queries</li>
 *     <li>{@code <mx.vec.forward|right|up|rotate.*>} / {@code <mx.angle.yaw|pitch>} / {@code <mx.bool.*>}</li>
 *     <li>{@code <mx.if.*>} / {@code <mx.duration.*>} / {@code <mx.color.*>} / {@code <mx.iter.index|count>}</li>
 * </ul>
 */
public final class MxPlaceholderRegistrar {

    private static final List<Class<?>> PLACEHOLDER_CLASSES = List.of(
            MxMathPlaceholder.class,
            MxParamPlaceholder.class,
            MxVarPlaceholder.class,
            MxSkillPowerPlaceholder.class,
            MxRandomUuidPlaceholder.class,
            MxRoundPlaceholder.class,
            MxVecRotatePlaceholder.class,
            MxBoolPlaceholder.class,
            MxIfPlaceholder.class,
            MxDurationPlaceholder.class,
            MxColorPlaceholder.class,
            MxIterIndexPlaceholder.class,
            MxIterCountPlaceholder.class,
            MxBossPhasePlaceholder.class,
            MxBossPhaseTimePlaceholder.class,
            MxBossTopThreatPlaceholder.class,
            MxDamageLastPlaceholder.class,
            MxDamageElementPlaceholder.class,
            MxDamageCritPlaceholder.class,
            MxDamagePostPlaceholder.class,
            MxDamageTagsPlaceholder.class,
            MxWeaponFormPlaceholder.class,
            MxWeaponCooldownPlaceholder.class,
            MxAuraStacksPlaceholder.class,
            MxAuraRemainingPlaceholder.class,
            MxVecForwardPlaceholder.class,
            MxVecRightPlaceholder.class,
            MxVecUpPlaceholder.class,
            MxAngleYawPlaceholder.class,
            MxAnglePitchPlaceholder.class
    );

    private final VariableResolver variableResolver;
    private final Function<UUID, String> bossPhaseLookup;
    private final AiAndBossEngine aiAndBossEngine;
    private final DamageEngine damageEngine;
    private final WeaponRegistry weaponRegistry;
    private final WeaponSkillEngine weaponSkillEngine;
    private final WeaponCooldownManager weaponCooldownManager;
    private final AuraEngine auraEngine;

    public MxPlaceholderRegistrar(VariableResolver variableResolver, Function<UUID, String> bossPhaseLookup) {
        this.variableResolver = variableResolver;
        this.bossPhaseLookup = bossPhaseLookup;
        this.aiAndBossEngine = null;
        this.damageEngine = null;
        this.weaponRegistry = null;
        this.weaponSkillEngine = null;
        this.weaponCooldownManager = null;
        this.auraEngine = null;
    }

    public MxPlaceholderRegistrar(
            VariableResolver variableResolver,
            AiAndBossEngine aiAndBossEngine,
            DamageEngine damageEngine
    ) {
        this(variableResolver, aiAndBossEngine, damageEngine, null, null, null, null);
    }

    public MxPlaceholderRegistrar(
            VariableResolver variableResolver,
            AiAndBossEngine aiAndBossEngine,
            DamageEngine damageEngine,
            WeaponRegistry weaponRegistry,
            WeaponSkillEngine weaponSkillEngine,
            WeaponCooldownManager weaponCooldownManager
    ) {
        this(variableResolver, aiAndBossEngine, damageEngine, weaponRegistry, weaponSkillEngine, weaponCooldownManager, null);
    }

    public MxPlaceholderRegistrar(
            VariableResolver variableResolver,
            AiAndBossEngine aiAndBossEngine,
            DamageEngine damageEngine,
            WeaponRegistry weaponRegistry,
            WeaponSkillEngine weaponSkillEngine,
            WeaponCooldownManager weaponCooldownManager,
            AuraEngine auraEngine
    ) {
        this.variableResolver = variableResolver;
        this.aiAndBossEngine = aiAndBossEngine;
        this.bossPhaseLookup = aiAndBossEngine != null ? aiAndBossEngine::getCurrentPhase : id -> "none";
        this.damageEngine = damageEngine;
        this.weaponRegistry = weaponRegistry;
        this.weaponSkillEngine = weaponSkillEngine;
        this.weaponCooldownManager = weaponCooldownManager;
        this.auraEngine = auraEngine;
    }

    public static List<Class<?>> placeholderClasses() {
        return PLACEHOLDER_CLASSES;
    }

    public void registerAll(PlaceholderManager manager) {
        MxPlaceholderServices.bind(new MxPlaceholderServices(
                variableResolver,
                bossPhaseLookup,
                aiAndBossEngine,
                damageEngine,
                weaponRegistry,
                weaponSkillEngine,
                weaponCooldownManager,
                auraEngine
        ));
        if (manager == null) {
            return;
        }
        for (Class<?> clazz : PLACEHOLDER_CLASSES) {
            manager.register(clazz);
        }
    }

    /**
     * Pure testable helper formatting Minecraft ticks into human-readable duration (e.g. {@code 100 -> 5.0s}, {@code 1300 -> 1m 5s}).
     */
    public static String formatDurationTicks(long ticks) {
        if (ticks <= 0L) {
            return "0.0s";
        }
        double totalSeconds = ticks / 20.0;
        if (totalSeconds < 60.0) {
            return String.format(Locale.ROOT, "%.1fs", totalSeconds);
        }
        long wholeSeconds = Math.round(totalSeconds);
        long hours = wholeSeconds / 3600L;
        long minutes = (wholeSeconds % 3600L) / 60L;
        long seconds = wholeSeconds % 60L;
        if (hours > 0L) {
            return hours + "h " + minutes + "m " + seconds + "s";
        }
        return minutes + "m " + seconds + "s";
    }

    /**
     * Pure testable helper normalizing {@code r,g,b} or {@code #rgb}/{@code #rrggbb} strings into uppercase {@code #RRGGBB}.
     */
    public static String normalizeColor(String raw) {
        if (raw == null || raw.isBlank()) {
            return "#FFFFFF";
        }
        String s = raw.trim();
        if (s.startsWith("#")) {
            String hex = s.substring(1).trim();
            if (hex.length() == 3 && hex.matches("[0-9a-fA-F]{3}")) {
                char r = hex.charAt(0), g = hex.charAt(1), b = hex.charAt(2);
                return ("#" + r + r + g + g + b + b).toUpperCase(Locale.ROOT);
            }
            if (hex.length() == 6 && hex.matches("[0-9a-fA-F]{6}")) {
                return "#" + hex.toUpperCase(Locale.ROOT);
            }
            return "#FFFFFF";
        }
        if (s.contains(",")) {
            String[] parts = s.split(",");
            if (parts.length == 3) {
                try {
                    int r = Math.max(0, Math.min(255, Integer.parseInt(parts[0].trim())));
                    int g = Math.max(0, Math.min(255, Integer.parseInt(parts[1].trim())));
                    int b = Math.max(0, Math.min(255, Integer.parseInt(parts[2].trim())));
                    return String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b);
                } catch (NumberFormatException ignored) {
                    return "#FFFFFF";
                }
            }
        }
        if (s.length() == 6 && s.matches("[0-9a-fA-F]{6}")) {
            return "#" + s.toUpperCase(Locale.ROOT);
        }
        return "#FFFFFF";
    }

    /**
     * Pure testable helper evaluating polymorphic ternary expressions {@code cond?thenVal:elseVal}.
     */
    public static String evaluateTernary(String raw, VariableResolver resolver, VariableContext ctx) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        int q = raw.indexOf('?');
        int c = raw.lastIndexOf(':');
        if (q <= 0 || c <= q) {
            return resolver != null ? resolver.resolveString(raw, ctx) : raw;
        }
        String condRaw = raw.substring(0, q).trim();
        String thenRaw = raw.substring(q + 1, c).trim();
        String elseRaw = raw.substring(c + 1).trim();
        boolean truthy = isTruthyCondition(condRaw, resolver, ctx);
        String chosen = truthy ? thenRaw : elseRaw;
        return resolver != null ? resolver.resolveString(chosen, ctx) : chosen;
    }

    private static boolean isTruthyCondition(String condRaw, VariableResolver resolver, VariableContext ctx) {
        if (condRaw.equalsIgnoreCase("true")) return true;
        if (condRaw.equalsIgnoreCase("false") || condRaw.equals("0")) return false;
        if (resolver == null) return !condRaw.isBlank();
        String resolved = resolver.resolveString(condRaw, ctx).trim();
        if (resolved.equalsIgnoreCase("true")) return true;
        if (resolved.equalsIgnoreCase("false") || resolved.isEmpty()) return false;
        String[] ops = {"==", "!=", ">=", "<=", ">", "<"};
        for (String op : ops) {
            int idx = resolved.indexOf(op);
            if (idx > 0) {
                String left = resolved.substring(0, idx).trim();
                String right = resolved.substring(idx + op.length()).trim();
                try {
                    double l = resolver.resolveDouble(left, ctx, Double.NaN);
                    double r = resolver.resolveDouble(right, ctx, Double.NaN);
                    if (Double.isFinite(l) && Double.isFinite(r)) {
                        return switch (op) {
                            case "==" -> Math.abs(l - r) < 1e-9;
                            case "!=" -> Math.abs(l - r) >= 1e-9;
                            case ">=" -> l >= r;
                            case "<=" -> l <= r;
                            case ">" -> l > r;
                            case "<" -> l < r;
                            default -> false;
                        };
                    }
                } catch (Exception ignored) {
                    // fall through to string equality
                }
                return switch (op) {
                    case "==" -> left.equalsIgnoreCase(right);
                    case "!=" -> !left.equalsIgnoreCase(right);
                    default -> false;
                };
            }
        }
        double num = resolver.resolveDouble(resolved, ctx, Double.NaN);
        if (Double.isFinite(num)) {
            return Math.abs(num) > 1e-9;
        }
        return !resolved.equalsIgnoreCase("false") && !resolved.equals("0");
    }

    private static String formatNumber(double value) {
        if (Math.floor(value) == value && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }
}
