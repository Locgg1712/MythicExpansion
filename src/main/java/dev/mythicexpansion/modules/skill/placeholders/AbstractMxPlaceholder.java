package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.skills.placeholders.segments.PlaceholderSegmentsManager;
import io.lumine.mythic.core.skills.placeholders.segments.types.GenericPlaceholderSegment;
import io.lumine.mythic.core.skills.placeholders.types.GenericPlaceholder;
import io.lumine.mythic.core.skills.placeholders.types.GenericPlaceholderTypes.StringPlaceholder;

import java.util.List;
import java.util.Locale;

/**
 * Base class for all MythicExpansion {@code @MythicPlaceholder} implementations migrated to
 * the non-deprecated MythicMobs {@code 5.14+} {@link GenericPlaceholder} class API.
 * Preserves dotted arguments (e.g. {@code <mx.math.1.5 + 2.5>}, {@code <mx.var.caster.hp>})
 * and entity/caster scope fallback.
 */
public abstract class AbstractMxPlaceholder
        extends GenericPlaceholder<String>
        implements StringPlaceholder {

    protected final String prefix;

    protected AbstractMxPlaceholder(GenericPlaceholderArguments args, String prefix) {
        super(args);
        this.prefix = prefix == null ? "" : prefix;
    }

    protected MxPlaceholderServices services() {
        return MxPlaceholderServices.current();
    }

    protected String extractArgument() {
        GenericPlaceholderArguments data = getInstanceData();
        String unparsed = data != null ? data.unparsedPlaceholder : null;
        String[] extraArr = null;
        PlaceholderSegmentsManager segMgr = getPlaceholderSegmentsManager();
        if (segMgr != null) {
            List<GenericPlaceholderSegment> extra = segMgr.getExtraArgs();
            if (extra != null && !extra.isEmpty()) {
                extraArr = extra.stream()
                        .map(s -> s == null ? "" : s.key())
                        .toArray(String[]::new);
            }
        }
        return extractArgumentFromRaw(unparsed, extraArr, 0, prefix);
    }

    /**
     * Pure testable helper extracting the raw trailing argument after {@code prefix.} while
     * preserving internal dots (decimals, nested variable keys, ternary expressions).
     */
    public static String extractArgumentFromRaw(String unparsed, String[] args, int extraArgsStartIndex, String prefix) {
        String safePrefix = prefix == null ? "" : prefix;
        if (unparsed != null && !unparsed.isBlank()) {
            String raw = unparsed.trim();
            if (raw.startsWith("<") && raw.endsWith(">") && raw.length() >= 2) {
                raw = raw.substring(1, raw.length() - 1).trim();
            }
            String lower = raw.toLowerCase(Locale.ROOT);
            String prefixDot = safePrefix.toLowerCase(Locale.ROOT) + ".";
            if (lower.startsWith(prefixDot)) {
                return raw.substring(prefixDot.length());
            }
        }
        if (args != null && extraArgsStartIndex >= 0 && extraArgsStartIndex < args.length) {
            StringBuilder sb = new StringBuilder();
            for (int i = extraArgsStartIndex; i < args.length; i++) {
                if (i > extraArgsStartIndex) sb.append('.');
                sb.append(args[i] == null ? "" : args[i]);
            }
            return sb.toString();
        }
        return "";
    }

    protected static SkillMetadata resolveSkillMetadata(PlaceholderContext context) {
        if (context == null) {
            return null;
        }
        SkillMetadata sm = context.skillMetadata();
        if (sm != null) {
            return sm;
        }
        return context.meta() instanceof SkillMetadata metaSm ? metaSm : null;
    }

    protected static AbstractEntity resolveEntity(PlaceholderContext context) {
        if (context == null) {
            return null;
        }
        if (context.entity() != null) {
            return context.entity();
        }
        SkillMetadata sm = resolveSkillMetadata(context);
        if (sm != null) {
            SkillCaster caster = sm.getCaster();
            if (caster != null) {
                return caster.getEntity();
            }
        }
        return null;
    }

    protected static VariableContext buildVariableContext(PlaceholderContext context) {
        return MythicMobsContextBuilder.fromSkillMetadata(resolveSkillMetadata(context), null);
    }

    protected static String formatNumber(double value) {
        if (Math.floor(value) == value && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }
}
