package dev.mythicexpansion.modules.command;

import java.util.List;
import java.util.Locale;

/**
 * Immutable definition for a custom slash command bound directly to a MythicMobs skill.
 */
public record CommandSkillDefinition(
        String id,
        String commandName,
        List<String> aliases,
        String description,
        String usage,
        String permission,
        String skill,
        long cooldownMillis,
        boolean playerOnly,
        List<String> tabCompletions,
        List<String> paramNames
) {
    public CommandSkillDefinition {
        id = (id == null || id.isBlank()) ? "cmd" : id.trim().toLowerCase(Locale.ROOT);
        commandName = (commandName == null || commandName.isBlank())
                ? id
                : commandName.trim().toLowerCase(Locale.ROOT).replaceFirst("^/+", "");
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
        description = description == null ? "" : description;
        usage = (usage == null || usage.isBlank()) ? "/" + commandName : usage;
        permission = permission == null ? "" : permission.trim();
        skill = skill == null ? "" : skill.trim();
        cooldownMillis = Math.max(0L, cooldownMillis);
        tabCompletions = tabCompletions == null ? List.of() : List.copyOf(tabCompletions);
        paramNames = paramNames == null ? List.of() : List.copyOf(paramNames);
    }
}
