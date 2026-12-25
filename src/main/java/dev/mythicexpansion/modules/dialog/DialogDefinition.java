package dev.mythicexpansion.modules.dialog;

import java.util.List;
import java.util.Locale;

/**
 * Immutable definition for a native Paper/Minecraft 26.3 Dialog loaded from YAML.
 */
public record DialogDefinition(
        String id,
        DialogKind kind,
        String title,
        String externalTitle,
        List<String> bodyLines,
        boolean canCloseWithEscape,
        boolean pause,
        int columns,
        List<DialogInputDef> inputs,
        List<DialogButtonDef> buttons,
        DialogButtonDef exitButton
) {
    public enum DialogKind {
        NOTICE,
        CONFIRMATION,
        MULTI_ACTION;

        public static DialogKind parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return NOTICE;
            }
            return switch (raw.trim().toUpperCase(Locale.ROOT).replace('-', '_')) {
                case "CONFIRMATION", "CONFIRM" -> CONFIRMATION;
                case "MULTI_ACTION", "MULTIACTION", "MULTI", "LIST" -> MULTI_ACTION;
                default -> NOTICE;
            };
        }
    }

    public record DialogInputDef(
            String key,
            String kind,
            String label,
            String initial,
            float min,
            float max
    ) {
        public DialogInputDef {
            key = (key == null || key.isBlank()) ? "input" : key.trim();
            kind = (kind == null || kind.isBlank()) ? "TEXT" : kind.trim().toUpperCase(Locale.ROOT);
            label = label == null ? key : label;
            initial = initial == null ? "" : initial;
            if (!Float.isFinite(min)) min = 0.0f;
            if (!Float.isFinite(max) || max <= min) max = min + 100.0f;
        }
    }

    public record DialogButtonDef(
            String id,
            String label,
            String tooltip,
            int width,
            String onClickSkill,
            List<String> commands
    ) {
        public DialogButtonDef {
            id = (id == null || id.isBlank()) ? "button" : id.trim();
            label = label == null ? id : label;
            tooltip = tooltip == null ? "" : tooltip;
            width = Math.max(40, Math.min(310, width <= 0 ? 150 : width));
            onClickSkill = onClickSkill == null ? "" : onClickSkill.trim();
            commands = commands == null ? List.of() : List.copyOf(commands);
        }
    }

    public DialogDefinition {
        id = (id == null || id.isBlank()) ? "dialog" : id.trim().toLowerCase(Locale.ROOT);
        kind = kind == null ? DialogKind.NOTICE : kind;
        title = title == null ? id : title;
        externalTitle = externalTitle == null ? "" : externalTitle;
        bodyLines = bodyLines == null ? List.of() : List.copyOf(bodyLines);
        columns = Math.max(1, Math.min(4, columns <= 0 ? 2 : columns));
        inputs = inputs == null ? List.of() : List.copyOf(inputs);
        buttons = buttons == null ? List.of() : List.copyOf(buttons);
    }
}
