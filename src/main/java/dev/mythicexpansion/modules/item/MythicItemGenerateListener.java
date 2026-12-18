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
        if (rules.isEmpty()) {
            return;
        }
        VariableContext ctx = MythicMobsContextBuilder.fromDropMetadata(event.getMetadata(), mythicItem);
        List<ItemAttributeEngine.EvaluatedAttribute> evaluated = engine.evaluateRules(rules, ctx);
        if (!evaluated.isEmpty()) {
            ItemStack cloned = stack.clone();
            if (engine.applyEvaluatedAttributes(plugin, cloned, evaluated)) {
                event.setItemStack(cloned);
            }
        }
    }
}
