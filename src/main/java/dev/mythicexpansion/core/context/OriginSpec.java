package dev.mythicexpansion.core.context;

import java.util.Locale;

/**
 * Specification for custom skill execution origin resolution, including
 * {@code origin=@targeter} expressions, multi-location selection modes,
 * empty-result fallback policies, world-mismatch validation, and directional offsets.
 */
public record OriginSpec(
        OriginType type,
        String worldName,
        double x,
        double y,
        double z,
        double forward,
        double side,
        double up,
        Float yaw,
        Float pitch,
        String targeterExpression,
        SelectionMode selectionMode,
        EmptyPolicy emptyPolicy,
        boolean requireSameWorld
) {
    public enum OriginType {
        CASTER,
        CASTER_EYE,
        TARGET,
        TARGET_EYE,
        EXPLICIT,
        CURRENT,
        TARGETER,
        PIN
    }

    public enum AnchorMissingPolicy {
        CANCEL,
        FALLBACK_LAST_KNOWN,
        FALLBACK_CASTER;

        public static AnchorMissingPolicy parse(String raw) {
            if (raw == null || raw.isBlank()) return CANCEL;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "LAST_KNOWN", "FALLBACK_LAST_KNOWN", "LAST" -> FALLBACK_LAST_KNOWN;
                case "CASTER", "FALLBACK_CASTER" -> FALLBACK_CASTER;
                default -> CANCEL;
            };
        }
    }

    public enum SelectionMode {
        FIRST,
        NEAREST,
        FARTHEST,
        RANDOM,
        ALL;

        public static SelectionMode parse(String raw) {
            if (raw == null || raw.isBlank()) return FIRST;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "NEAREST", "CLOSEST" -> NEAREST;
                case "FARTHEST", "FURTHEST" -> FARTHEST;
                case "RANDOM", "RAND" -> RANDOM;
                case "ALL", "MULTI", "EACH" -> ALL;
                default -> FIRST;
            };
        }
    }

    public enum EmptyPolicy {
        FALLBACK_CURRENT,
        FALLBACK_CASTER,
        CANCEL;

        public static EmptyPolicy parse(String raw) {
            if (raw == null || raw.isBlank()) return FALLBACK_CURRENT;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "CASTER", "FALLBACK_CASTER" -> FALLBACK_CASTER;
                case "CANCEL", "NONE", "ABORT", "SKIP" -> CANCEL;
                default -> FALLBACK_CURRENT;
            };
        }
    }

    public OriginSpec(
            OriginType type,
            String worldName,
            double x,
            double y,
            double z,
            double forward,
            double side,
            double up,
            Float yaw,
            Float pitch
    ) {
        this(type, worldName, x, y, z, forward, side, up, yaw, pitch,
                null, SelectionMode.FIRST, EmptyPolicy.FALLBACK_CURRENT, false);
    }

    public OriginSpec {
        type = type != null ? type : OriginType.CASTER;
        selectionMode = selectionMode != null ? selectionMode : SelectionMode.FIRST;
        emptyPolicy = emptyPolicy != null ? emptyPolicy : EmptyPolicy.FALLBACK_CURRENT;
    }

    public static OriginSpec defaultCaster() {
        return new OriginSpec(OriginType.CASTER, null, 0, 0, 0, 0, 0, 0, null, null);
    }

    public static OriginSpec fromTargeter(
            String targeterExpression,
            SelectionMode selectionMode,
            EmptyPolicy emptyPolicy,
            boolean requireSameWorld
    ) {
        return new OriginSpec(
                OriginType.TARGETER, null, 0, 0, 0, 0, 0, 0, null, null,
                targeterExpression, selectionMode, emptyPolicy, requireSameWorld
        );
    }

    public static OriginSpec fromPin(String pinId, AnchorMissingPolicy missingPolicy) {
        EmptyPolicy empty = missingPolicy == AnchorMissingPolicy.FALLBACK_CASTER
                ? EmptyPolicy.FALLBACK_CASTER
                : EmptyPolicy.CANCEL;
        return new OriginSpec(
                OriginType.PIN, null, 0, 0, 0, 0, 0, 0, null, null,
                pinId, SelectionMode.FIRST, empty, false
        );
    }

    public static String unquoteSinglePair(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() >= 2) {
            char first = trimmed.charAt(0);
            char last = trimmed.charAt(trimmed.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return trimmed.substring(1, trimmed.length() - 1).trim();
            }
        }
        return trimmed;
    }

    public static boolean hasMalformedQuotes(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        boolean startsQuote = trimmed.charAt(0) == '"' || trimmed.charAt(0) == '\'';
        boolean endsQuote = trimmed.charAt(trimmed.length() - 1) == '"' || trimmed.charAt(trimmed.length() - 1) == '\'';
        if (!startsQuote && !endsQuote) {
            return false;
        }
        if (startsQuote != endsQuote || trimmed.length() < 2 || trimmed.charAt(0) != trimmed.charAt(trimmed.length() - 1)) {
            return true;
        }
        String inner = trimmed.substring(1, trimmed.length() - 1).trim();
        if (!inner.isEmpty()) {
            char innerFirst = inner.charAt(0);
            char innerLast = inner.charAt(inner.length() - 1);
            return innerFirst == '"' || innerFirst == '\'' || innerLast == '"' || innerLast == '\'';
        }
        return false;
    }

    public static boolean isTargeterExpression(String raw) {
        if (raw == null || hasMalformedQuotes(raw)) return false;
        return unquoteSinglePair(raw).startsWith("@");
    }

    public static boolean isPinExpression(String raw) {
        if (raw == null || hasMalformedQuotes(raw)) return false;
        String lower = unquoteSinglePair(raw).toLowerCase(Locale.ROOT);
        return lower.startsWith("pin:") || lower.startsWith("anchor:");
    }

    public static String extractPinId(String raw) {
        if (!isPinExpression(raw)) return null;
        String unquoted = unquoteSinglePair(raw);
        int colon = unquoted.indexOf(':');
        if (colon < 0) return null;
        String id = unquoted.substring(colon + 1).trim();
        if (hasMalformedQuotes(id)) {
            return null;
        }
        return unquoteSinglePair(id);
    }

    /**
     * Shared parser preserving targeter expressions ({@code @...}), pin/anchor IDs
     * ({@code pin:<id>} / {@code anchor:<id>}), offsets, selection mode, and fallback policy.
     */
    public static OriginSpec parse(
            String rawOrigin,
            String worldName,
            double x,
            double y,
            double z,
            double forward,
            double side,
            double up,
            String selectionModeRaw,
            String emptyPolicyRaw,
            boolean requireSameWorld
    ) {
        if (hasMalformedQuotes(rawOrigin)) {
            throw new IllegalArgumentException("Malformed quotes in origin: " + rawOrigin);
        }
        String normalized = unquoteSinglePair(rawOrigin);
        OriginType type = parseType(normalized);
        String expr = null;
        if (isTargeterExpression(normalized)) {
            expr = normalized;
        } else if (isPinExpression(normalized)) {
            expr = extractPinId(normalized);
            if (expr == null || expr.isBlank()) {
                throw new IllegalArgumentException("Blank or malformed PIN ID in origin: " + rawOrigin);
            }
        }
        return new OriginSpec(
                type,
                worldName != null && !worldName.isBlank() ? worldName : null,
                x, y, z, forward, side, up, null, null,
                expr,
                SelectionMode.parse(selectionModeRaw),
                EmptyPolicy.parse(emptyPolicyRaw),
                requireSameWorld
        );
    }

    public static OriginType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return OriginType.CASTER;
        }
        if (hasMalformedQuotes(raw)) {
            throw new IllegalArgumentException("Malformed quotes in origin: " + raw);
        }
        String trimmed = unquoteSinglePair(raw);
        if (trimmed.isEmpty()) {
            return OriginType.CASTER;
        }
        if (trimmed.startsWith("@")) {
            return OriginType.TARGETER;
        }
        if (isPinExpression(trimmed)) {
            return OriginType.PIN;
        }
        return switch (trimmed.toUpperCase(Locale.ROOT)) {
            case "CASTER", "SELF" -> OriginType.CASTER;
            case "CASTER_EYE", "CASTEREYE", "EYE" -> OriginType.CASTER_EYE;
            case "TARGET" -> OriginType.TARGET;
            case "TARGET_EYE", "TARGETEYE" -> OriginType.TARGET_EYE;
            case "EXPLICIT", "LOCATION", "LOC", "COORDS" -> OriginType.EXPLICIT;
            case "CURRENT", "ORIGIN" -> OriginType.CURRENT;
            case "TARGETER" -> OriginType.TARGETER;
            case "PIN", "ANCHOR" -> OriginType.PIN;
            default -> throw new IllegalArgumentException("Unknown origin type: " + raw);
        };
    }
}
