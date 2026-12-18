package dev.mythicexpansion;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.MythicMobsComponentRegistrar;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.core.integration.WorldEditBridge;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.damage.MythicDamageListener;
import dev.mythicexpansion.modules.drop.DropAmountEngine;
import dev.mythicexpansion.modules.gui.GuiManager;
import dev.mythicexpansion.modules.gui.MxCommand;
import dev.mythicexpansion.modules.item.ItemAttributeEngine;
import dev.mythicexpansion.modules.item.MythicItemGenerateListener;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.ProjectileEngine;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.scaling.MobScalingListener;
import dev.mythicexpansion.modules.scaling.ScalingEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.worldedit.WorldEditOperationLimiter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicMobDespawnEvent;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main entrypoint for the MythicExpansion plugin.
 * Wires all independent modules cleanly against the public Paper and MythicMobs 5.14.0 APIs.
 */
public final class MythicExpansionPlugin extends JavaPlugin implements Listener {

    private PluginConfig pluginConfig;
    private ComponentRegistry componentRegistry;
    private PlaceholderApiBridge papiBridge;
    private WorldEditBridge worldEditBridge;

    private ExpressionEngine expressionEngine;
    private VariableStore variableStore;
    private VariableResolver variableResolver;
    private MetaSkillParameterService parameterService;
    private TargeterConditionEvaluator targeterConditionEvaluator;
    private DamageEngine damageEngine;
    private ScalingEngine scalingEngine;
    private ItemAttributeEngine itemAttributeEngine;
    private DropAmountEngine dropAmountEngine;
    private ProjectileEngine projectileEngine;
    private ChainMissileEngine chainMissileEngine;
    private RaytraceEngine raytraceEngine;
    private WorldEditOperationLimiter worldEditLimiter;
    private AiAndBossEngine aiAndBossEngine;
    private GuiManager guiManager;
    private MythicMobsComponentRegistrar registrar;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.pluginConfig = PluginConfig.load(getConfig(), getLogger());

        this.componentRegistry = new ComponentRegistry(getLogger());
        this.papiBridge = new PlaceholderApiBridge();
        this.worldEditBridge = WorldEditBridge.detect(this, getLogger());

        this.expressionEngine = new ExpressionEngine(
                pluginConfig.getMathCacheMaxSize(),
                pluginConfig.getMaxExpressionLength(),
                pluginConfig.getMaxAstDepth(),
                pluginConfig.getDivisionByZeroFallback()
        );
        this.variableStore = new VariableStore();
        this.variableResolver = new VariableResolver(expressionEngine, variableStore, papiBridge);
        this.parameterService = new MetaSkillParameterService(variableResolver);
        this.targeterConditionEvaluator = new TargeterConditionEvaluator(variableResolver);
        this.damageEngine = new DamageEngine(pluginConfig);
        this.scalingEngine = new ScalingEngine(expressionEngine, pluginConfig);
        this.itemAttributeEngine = new ItemAttributeEngine(variableResolver);
        this.dropAmountEngine = new DropAmountEngine(variableResolver);
        this.projectileEngine = new ProjectileEngine(this, pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.chainMissileEngine = new ChainMissileEngine(this, pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.raytraceEngine = new RaytraceEngine(pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.worldEditLimiter = new WorldEditOperationLimiter(pluginConfig);
        this.aiAndBossEngine = new AiAndBossEngine(this, pluginConfig, targeterConditionEvaluator, parameterService);
        this.guiManager = new GuiManager(this, pluginConfig);

        this.registrar = new MythicMobsComponentRegistrar(this);
        this.registrar.populateDescriptors(componentRegistry);

        var pm = getServer().getPluginManager();
        pm.registerEvents(registrar, this);
        pm.registerEvents(new MythicDamageListener(damageEngine, parameterService), this);
        pm.registerEvents(new MobScalingListener(scalingEngine), this);
        pm.registerEvents(new MythicItemGenerateListener(this, itemAttributeEngine), this);
        pm.registerEvents(guiManager, this);
        pm.registerEvents(this, this);

        // Register placeholders immediately if MythicMobs is already initialized
        try {
            if (MythicBukkit.inst() != null && MythicBukkit.inst().getPlaceholderManager() != null) {
                new MxPlaceholderRegistrar(variableResolver, aiAndBossEngine, damageEngine)
                        .registerAll(MythicBukkit.inst().getPlaceholderManager());
            }
        } catch (Throwable ex) {
            getLogger().warning("Deferred placeholder registration until MythicPlaceholdersLoadEvent: " + ex.getMessage());
        }

        PluginCommand mxCmd = getCommand("mx");
        if (mxCmd != null) {
            MxCommand handler = new MxCommand(this, guiManager);
            mxCmd.setExecutor(handler);
            mxCmd.setTabCompleter(handler);
        }

        getLogger().info("MythicExpansion v" + getPluginMeta().getVersion() + " enabled ("
                + componentRegistry.listAll().size() + " registered components; PlaceholderAPI="
                + papiBridge.isAvailable() + ", WorldEdit=" + worldEditBridge.isAvailable()
                + ", FAWE=" + worldEditBridge.isFawe() + ").");
    }

    @Override
    public void onDisable() {
        if (projectileEngine != null) projectileEngine.shutdown();
        if (chainMissileEngine != null) chainMissileEngine.shutdown();
        if (guiManager != null) guiManager.shutdown();
        if (aiAndBossEngine != null) aiAndBossEngine.clearAll();
        if (damageEngine != null) damageEngine.clearAllRuntimeState();
        if (itemAttributeEngine != null) itemAttributeEngine.clearCache();
        if (variableStore != null) variableStore.clearAll();
        if (expressionEngine != null) expressionEngine.clearCache();
        getLogger().info("MythicExpansion disabled cleanly.");
    }

    public void reloadPluginConfig() {
        reloadConfig();
        this.pluginConfig = PluginConfig.load(getConfig(), getLogger());
        this.expressionEngine.clearCache();
        this.itemAttributeEngine.clearCache();
        this.damageEngine.reload(pluginConfig);
        this.scalingEngine.reload(pluginConfig);
        this.projectileEngine.reload(pluginConfig);
        this.chainMissileEngine.reload(pluginConfig);
        this.raytraceEngine.reload(pluginConfig);
        this.worldEditLimiter.reload(pluginConfig);
        this.aiAndBossEngine.reload(pluginConfig);
        this.guiManager.reload(pluginConfig);
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        cleanupEntityState(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onMythicMobDespawn(MythicMobDespawnEvent event) {
        if (event.getEntity() != null) {
            cleanupEntityState(event.getEntity().getUniqueId());
        }
    }

    private void cleanupEntityState(java.util.UUID id) {
        if (id == null) return;
        variableStore.clearEntity(id);
        damageEngine.clearEntity(id);
        aiAndBossEngine.clearEntity(id);
    }

    public PluginConfig getPluginConfig() { return pluginConfig; }
    public ComponentRegistry getComponentRegistry() { return componentRegistry; }
    public PlaceholderApiBridge getPapiBridge() { return papiBridge; }
    public WorldEditBridge getWorldEditBridge() { return worldEditBridge; }
    public ExpressionEngine getExpressionEngine() { return expressionEngine; }
    public VariableStore getVariableStore() { return variableStore; }
    public VariableResolver getVariableResolver() { return variableResolver; }
    public MetaSkillParameterService getParameterService() { return parameterService; }
    public TargeterConditionEvaluator getTargeterConditionEvaluator() { return targeterConditionEvaluator; }
    public DamageEngine getDamageEngine() { return damageEngine; }
    public ScalingEngine getScalingEngine() { return scalingEngine; }
    public ItemAttributeEngine getItemAttributeEngine() { return itemAttributeEngine; }
    public DropAmountEngine getDropAmountEngine() { return dropAmountEngine; }
    public ProjectileEngine getProjectileEngine() { return projectileEngine; }
    public ChainMissileEngine getChainMissileEngine() { return chainMissileEngine; }
    public RaytraceEngine getRaytraceEngine() { return raytraceEngine; }
    public WorldEditOperationLimiter getWorldEditLimiter() { return worldEditLimiter; }
    public AiAndBossEngine getAiAndBossEngine() { return aiAndBossEngine; }
    public GuiManager getGuiManager() { return guiManager; }
}
