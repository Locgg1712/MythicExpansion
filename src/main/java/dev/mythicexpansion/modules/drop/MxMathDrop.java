package dev.mythicexpansion.modules.drop;

import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractItemStack;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.drops.DropMetadata;
import io.lumine.mythic.api.drops.IItemDrop;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.items.MythicItem;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/**
 * Custom MythicMobs drop ({@code mxDrop} / {@code mxMathDrop}) registered via
 * {@link io.lumine.mythic.bukkit.events.MythicDropLoadEvent} supporting math expressions
 * and placeholders in drop amounts and drop chances.
 *
 * <p>Example drop table usage:
 * <pre>
 * - mxDrop{item=TempestBlade;amount="1 + floor(<caster.level|1> / 5)";min=1;max=5;chance="min(1, 0.25 + <drop.level|1>*0.05)"}
 * - mxDrop{material=DIAMOND;amount="<drop.level|1> * 2 + rand(1, 3)";min=1;max=64}
 * </pre>
 */
public final class MxMathDrop implements IItemDrop {

    private final DropAmountEngine dropAmountEngine;
    private final VariableResolver variableResolver;
    private final String itemNameExpr;
    private final String materialNameExpr;
    private final String amountExpr;
    private final String chanceExpr;
    private final int minAmount;
    private final int maxAmount;

    public MxMathDrop(
            DropAmountEngine dropAmountEngine,
            VariableResolver variableResolver,
            MythicLineConfig config,
            String argument
    ) {
        this.dropAmountEngine = dropAmountEngine;
        this.variableResolver = variableResolver;
        String fallbackItem = (argument != null && !argument.isBlank()) ? argument.trim() : "";
        this.itemNameExpr = config.getString(new String[]{"item", "mythicitem", "i"}, fallbackItem);
        this.materialNameExpr = config.getString(new String[]{"material", "mat", "m"}, "");
        this.amountExpr = config.getString(new String[]{"amount", "a", "count", "expr"}, "1");
        this.chanceExpr = config.getString(new String[]{"chance", "c", "prob"}, "1.0");
        this.minAmount = Math.max(0, config.getInteger(new String[]{"min", "minAmount"}, 0));
        this.maxAmount = Math.max(1, config.getInteger(new String[]{"max", "maxAmount"}, 64));
    }

    @Override
    public AbstractItemStack getDrop(DropMetadata data, double amountMultiplier) {
        VariableContext ctx = MythicMobsContextBuilder.fromDropMetadata(data, null);
        if (!dropAmountEngine.rollChance(chanceExpr, ctx, Math::random)) {
            return null;
        }
        int baseCount = dropAmountEngine.evaluateAmount(amountExpr, ctx, minAmount, maxAmount, 1.0);
        double scaled = baseCount * (Double.isFinite(amountMultiplier) && amountMultiplier > 0.0 ? amountMultiplier : 1.0);
        int finalAmount = Math.max(minAmount, Math.min(maxAmount, (int) Math.round(scaled)));
        if (finalAmount <= 0) {
            return null;
        }

        String resolvedItem = variableResolver.resolveString(itemNameExpr, ctx).trim();
        if (!resolvedItem.isEmpty() && MythicBukkit.inst() != null && MythicBukkit.inst().getItemManager() != null) {
            Optional<MythicItem> opt = MythicBukkit.inst().getItemManager().getItem(resolvedItem);
            if (opt.isPresent()) {
                return opt.get().generateItemStack(data, finalAmount);
            }
        }

        String resolvedMat = variableResolver.resolveString(materialNameExpr, ctx).trim();
        String candidateMat = !resolvedMat.isEmpty() ? resolvedMat : resolvedItem;
        if (!candidateMat.isEmpty()) {
            Material mat = Material.matchMaterial(candidateMat);
            if (mat != null && !mat.isAir()) {
                return BukkitAdapter.adapt(new ItemStack(mat, finalAmount));
            }
        }
        return null;
    }

    public String getAmountExpr() {
        return amountExpr;
    }

    public String getChanceExpr() {
        return chanceExpr;
    }

    public int getMinAmount() {
        return minAmount;
    }

    public int getMaxAmount() {
        return maxAmount;
    }
}
