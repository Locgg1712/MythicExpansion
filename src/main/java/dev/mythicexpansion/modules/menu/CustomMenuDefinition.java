package dev.mythicexpansion.modules.menu;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Immutable definition of a user-declared YAML custom menu loaded by {@link CustomMenuEngine}.
 */
public record CustomMenuDefinition(
        String id,
        String title,
        int rows,
        String fillMaterial,
        String fillName,
        Map<Integer, MenuButton> buttons,
        int refreshIntervalTicks
) {
    public CustomMenuDefinition {
        id = (id == null || id.isBlank()) ? "menu" : id.trim().toLowerCase(Locale.ROOT);
        title = title == null ? id : title;
        rows = Math.max(1, Math.min(6, rows));
        fillMaterial = fillMaterial == null ? "" : fillMaterial.trim();
        fillName = fillName == null ? " " : fillName;
        buttons = buttons == null ? Map.of() : Map.copyOf(buttons);
        refreshIntervalTicks = Math.max(0, Math.min(6000, refreshIntervalTicks));
    }

    public CustomMenuDefinition(
            String id,
            String title,
            int rows,
            String fillMaterial,
            String fillName,
            Map<Integer, MenuButton> buttons
    ) {
        this(id, title, rows, fillMaterial, fillName, buttons, 0);
    }

    public int size() {
        return rows * 9;
    }

    public record ConditionalLoreLine(String condition, String text) {
        public ConditionalLoreLine {
            condition = condition == null ? "" : condition.trim();
            text = text == null ? "" : text;
        }
    }

    public record MenuButton(
            int slot,
            String material,
            int amount,
            String name,
            List<String> lore,
            int customModelData,
            boolean enchanted,
            String viewConditions,
            String clickConditions,
            String onClickSkill,
            String onRightClickSkill,
            List<String> commands,
            boolean closeOnClick,
            List<ConditionalLoreLine> conditionalLore,
            int page,
            List<String> frames,
            String clickSound,
            String pageAction
    ) {
        public MenuButton {
            material = (material == null || material.isBlank()) ? "STONE" : material.trim().toUpperCase(Locale.ROOT);
            amount = Math.max(1, Math.min(64, amount));
            name = name == null ? "" : name;
            lore = lore == null ? List.of() : List.copyOf(lore);
            viewConditions = viewConditions == null ? "" : viewConditions.trim();
            clickConditions = clickConditions == null ? "" : clickConditions.trim();
            onClickSkill = onClickSkill == null ? "" : onClickSkill.trim();
            onRightClickSkill = onRightClickSkill == null ? "" : onRightClickSkill.trim();
            commands = commands == null ? List.of() : List.copyOf(commands);
            conditionalLore = conditionalLore == null ? List.of() : List.copyOf(conditionalLore);
            frames = frames == null ? List.of() : List.copyOf(frames);
            clickSound = clickSound == null ? "" : clickSound.trim();
            pageAction = pageAction == null ? "" : pageAction.trim().toLowerCase(Locale.ROOT);
        }

        public MenuButton(
                int slot,
                String material,
                int amount,
                String name,
                List<String> lore,
                int customModelData,
                boolean enchanted,
                String viewConditions,
                String clickConditions,
                String onClickSkill,
                String onRightClickSkill,
                List<String> commands,
                boolean closeOnClick,
                List<ConditionalLoreLine> conditionalLore
        ) {
            this(slot, material, amount, name, lore, customModelData, enchanted,
                    viewConditions, clickConditions, onClickSkill, onRightClickSkill,
                    commands, closeOnClick, conditionalLore, 0, List.of(), "", "");
        }

        public MenuButton(
                int slot,
                String material,
                int amount,
                String name,
                List<String> lore,
                int customModelData,
                boolean enchanted,
                String viewConditions,
                String clickConditions,
                String onClickSkill,
                String onRightClickSkill,
                List<String> commands,
                boolean closeOnClick
        ) {
            this(slot, material, amount, name, lore, customModelData, enchanted,
                    viewConditions, clickConditions, onClickSkill, onRightClickSkill,
                    commands, closeOnClick, List.of());
        }
    }
}
