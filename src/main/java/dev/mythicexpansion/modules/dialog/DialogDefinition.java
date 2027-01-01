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
        DialogButtonDef exitButton,
        List<DialogBodyItemDef> bodyItems,
        List<String> dialogListIds
) {
    public enum DialogKind {
        NOTICE,
        CONFIRMATION,
        MULTI_ACTION,
        DIALOG_LIST,
        SERVER_LINKS;

        public static DialogKind parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return NOTICE;
            }
            return switch (raw.trim().toUpperCase(Locale.ROOT).replace('-', '_')) {
                case "CONFIRMATION", "CONFIRM" -> CONFIRMATION;
                case "MULTI_ACTION", "MULTIACTION", "MULTI", "LIST" -> MULTI_ACTION;
                case "DIALOG_LIST", "DIALOGLIST" -> DIALOG_LIST;
                case "SERVER_LINKS", "SERVERLINKS", "LINKS" -> SERVER_LINKS;
                default -> NOTICE;
            };
        }
    }

    public record DialogBodyItemDef(
            String material,
            String description,
            boolean showDecorations,
            boolean showTooltip,
            int width,
            int height
    ) {
        public DialogBodyItemDef {
            material = (material == null || material.isBlank()) ? "STONE" : material.trim().toUpperCase(Locale.ROOT);
            description = description == null ? "" : description;
            width = Math.max(8, Math.min(256, width <= 0 ? 16 : width));
            height = Math.max(8, Math.min(256, height <= 0 ? 16 : height));
        }
    }

    public record DialogInputDef(
            String key,
            String kind,
            String label,
            String initial,
            float min,
            float max,
            List<String> options,
            int minLength,
            int maxLength,
            String regex
    ) {
        public DialogInputDef {
            key = (key == null || key.isBlank()) ? "input" : key.trim();
            kind = (kind == null || kind.isBlank()) ? "TEXT" : kind.trim().toUpperCase(Locale.ROOT);
            label = label == null ? key : label;
            initial = initial == null ? "" : initial;
            if (!Float.isFinite(min)) min = 0.0f;
            if (!Float.isFinite(max) || max <= min) max = min + 100.0f;
            options = options == null ? List.of() : List.copyOf(options);
            minLength = Math.max(0, minLength);
            maxLength = Math.max(0, maxLength);
            regex = regex == null ? "" : regex;
        }

        public DialogInputDef(String key, String kind, String label, String initial, float min, float max, List<String> options) {
            this(key, kind, label, initial, min, max, options, 0, 0, "");
        }

        public DialogInputDef(String key, String kind, String label, String initial, float min, float max) {
            this(key, kind, label, initial, min, max, List.of(), 0, 0, "");
        }
    }

    public record DialogButtonDef(
            String id,
            String label,
            String tooltip,
            int width,
            String onClickSkill,
            List<String> commands,
            String nextDialog
    ) {
        public DialogButtonDef {
            id = (id == null || id.isBlank()) ? "button" : id.trim();
            label = label == null ? id : label;
            tooltip = tooltip == null ? "" : tooltip;
            width = Math.max(40, Math.min(310, width <= 0 ? 150 : width));
            onClickSkill = onClickSkill == null ? "" : onClickSkill.trim();
            commands = commands == null ? List.of() : List.copyOf(commands);
            nextDialog = nextDialog == null ? "" : nextDialog.trim().toLowerCase(Locale.ROOT);
        }

        public DialogButtonDef(String id, String label, String tooltip, int width, String onClickSkill, List<String> commands) {
            this(id, label, tooltip, width, onClickSkill, commands, "");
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
        bodyItems = bodyItems == null ? List.of() : List.copyOf(bodyItems);
        dialogListIds = dialogListIds == null ? List.of() : List.copyOf(dialogListIds);
    }

    public DialogDefinition(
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
        this(id, kind, title, externalTitle, bodyLines, canCloseWithEscape, pause, columns,
                inputs, buttons, exitButton, List.of(), List.of());
    }
}
