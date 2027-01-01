package dev.mythicexpansion.modules.item;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import io.lumine.mythic.bukkit.events.MythicMobItemGenerateEvent;
import io.lumine.mythic.core.items.MythicItem;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * Listens to official {@link MythicMobItemGenerateEvent} to evaluate and apply dynamic
 * math/placeholder item attributes via {@link ItemAttributeEngine}.
 */
public final class MythicItemGenerateListener implements Listener {

    private final Plugin plugin;
    private final ItemAttributeEngine engine;

    public MythicItemGenerateListener(Plugin plugin, ItemAttributeEngine engine) {
        this.plugin = plugin;
        this.engine = engine;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onMythicItemGenerate(MythicMobItemGenerateEvent event) {
        MythicItem mythicItem = event.getItem();
        ItemStack stack = event.getItemStack();
        if (mythicItem == null || stack == null || mythicItem.getFile() == null) {
            return;
        }
        List<ItemAttributeEngine.AttributeRule> rules = engine.loadRulesFromFile(
                mythicItem.getFile(), mythicItem.getInternalName()
        );
        org.bukkit.configuration.file.YamlConfiguration yaml =
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(mythicItem.getFile());
        java.util.Map<String, String> compRules = ItemAttributeEngine.parseComponentRulesFromSection(
                yaml.getConfigurationSection(mythicItem.getInternalName())
        );
        if (rules.isEmpty() && compRules.isEmpty()) {
            return;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromDropMetadata(event.getMetadata(), mythicItem);
        ItemStack cloned = stack.clone();
        boolean modified = false;
        if (!rules.isEmpty()) {
            List<ItemAttributeEngine.EvaluatedAttribute> evaluated = engine.evaluateRules(rules, ctx);
            if (!evaluated.isEmpty()) {
                modified |= engine.applyEvaluatedAttributes(plugin, cloned, evaluated);
            }
        }
        if (!compRules.isEmpty()) {
            modified |= engine.applyComponentRules(cloned, compRules, ctx);
        }
        if (modified) {
            event.setItemStack(cloned);
        }
    }
}
