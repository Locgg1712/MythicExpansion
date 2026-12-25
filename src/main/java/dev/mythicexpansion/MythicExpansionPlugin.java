package dev.mythicexpansion;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import dev.mythicexpansion.core.integration.MythicMobsComponentRegistrar;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.core.integration.WorldEditBridge;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.ai.MobAiAttachListener;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.command.CommandSkillEngine;
import dev.mythicexpansion.modules.converter.PackConverterEngine;
import dev.mythicexpansion.modules.damage.DamageEngine;
import dev.mythicexpansion.modules.damage.MythicDamageListener;
import dev.mythicexpansion.modules.dialog.DialogEngine;
import dev.mythicexpansion.modules.drop.DropAmountEngine;
import dev.mythicexpansion.modules.gui.GuiManager;
import dev.mythicexpansion.modules.gui.MxCommand;
import dev.mythicexpansion.modules.item.ItemAttributeEngine;
import dev.mythicexpansion.modules.item.MythicItemGenerateListener;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.math.VectorMathEngine;
import dev.mythicexpansion.modules.menu.CustomMenuEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.projectile.MissileEngine;
import dev.mythicexpansion.modules.projectile.OrbitalEngine;
import dev.mythicexpansion.modules.projectile.ProjectileEngine;
import dev.mythicexpansion.modules.raytrace.RaytraceEngine;
import dev.mythicexpansion.modules.scaling.MobScalingListener;
import dev.mythicexpansion.modules.scaling.ScalingEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerListener;
import dev.mythicexpansion.modules.worldedit.WorldEditOperationLimiter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicMobDespawnEvent;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerMoveEvent;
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
    private BetterModelBridge betterModelBridge;
    private ItemsAdderBridge itemsAdderBridge;

    private ExpressionEngine expressionEngine;
    private VectorMathEngine vectorMathEngine;
    private VariableStore variableStore;
    private VariableResolver variableResolver;
    private MetaSkillParameterService parameterService;
    private TargeterConditionEvaluator targeterConditionEvaluator;
    private DamageEngine damageEngine;
    private ScalingEngine scalingEngine;
    private ItemAttributeEngine itemAttributeEngine;
    private DropAmountEngine dropAmountEngine;
    private AuraEngine auraEngine;
    private ProjectileEngine projectileEngine;
    private OrbitalEngine orbitalEngine;
    private MissileEngine missileEngine;
    private ChainMissileEngine chainMissileEngine;
    private RaytraceEngine raytraceEngine;
    private WorldEditOperationLimiter worldEditLimiter;
    private AiAndBossEngine aiAndBossEngine;
    private PackConverterEngine packConverterEngine;
    private CustomMenuEngine customMenuEngine;
    private DialogEngine dialogEngine;
    private CommandSkillEngine commandSkillEngine;
    private WeaponRegistry weaponRegistry;
    private WeaponCooldownManager weaponCooldownManager;
    private WeaponSkillEngine weaponSkillEngine;
    private WeaponTriggerListener weaponTriggerListener;
    private GuiManager guiManager;
    private MythicMobsComponentRegistrar registrar;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.pluginConfig = PluginConfig.load(getConfig(), getLogger());

        this.componentRegistry = new ComponentRegistry(getLogger());
        this.papiBridge = new PlaceholderApiBridge();
        this.worldEditBridge = WorldEditBridge.detect(this, getLogger());
        this.betterModelBridge = BetterModelBridge.detect(this, getLogger());
        this.itemsAdderBridge = ItemsAdderBridge.detect(this, getLogger());

        this.expressionEngine = new ExpressionEngine(
                pluginConfig.getMathCacheMaxSize(),
                pluginConfig.getMaxExpressionLength(),
                pluginConfig.getMaxAstDepth(),
                pluginConfig.getDivisionByZeroFallback()
        );
        this.vectorMathEngine = new VectorMathEngine();
        this.variableStore = new VariableStore();
        this.variableResolver = new VariableResolver(expressionEngine, variableStore, papiBridge);
        this.parameterService = new MetaSkillParameterService(variableResolver);
        this.targeterConditionEvaluator = new TargeterConditionEvaluator(variableResolver);
        this.damageEngine = new DamageEngine(pluginConfig);
        this.scalingEngine = new ScalingEngine(expressionEngine, pluginConfig);
        this.itemAttributeEngine = new ItemAttributeEngine(variableResolver);
        this.dropAmountEngine = new DropAmountEngine(variableResolver);
        this.auraEngine = new AuraEngine(this, targeterConditionEvaluator, parameterService);
        this.projectileEngine = new ProjectileEngine(this, pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.orbitalEngine = new OrbitalEngine(this, betterModelBridge, targeterConditionEvaluator, parameterService);
        this.missileEngine = new MissileEngine(this, targeterConditionEvaluator, parameterService);
        this.chainMissileEngine = new ChainMissileEngine(this, pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.raytraceEngine = new RaytraceEngine(pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.worldEditLimiter = new WorldEditOperationLimiter(pluginConfig);
        this.aiAndBossEngine = new AiAndBossEngine(this, pluginConfig, targeterConditionEvaluator, parameterService);
        this.packConverterEngine = new PackConverterEngine();
        this.customMenuEngine = new CustomMenuEngine(variableResolver, targeterConditionEvaluator, parameterService, getLogger());
        this.dialogEngine = new DialogEngine(this, variableResolver, parameterService, getLogger());
        this.commandSkillEngine = new CommandSkillEngine(this, parameterService, variableResolver, getLogger());
        this.weaponRegistry = new WeaponRegistry(this, itemsAdderBridge, getLogger());
        this.weaponCooldownManager = new WeaponCooldownManager();
        this.weaponSkillEngine = new WeaponSkillEngine(
                weaponRegistry, weaponCooldownManager, variableStore, itemsAdderBridge, pluginConfig.isWeaponActionBarHud()
        );
        this.weaponTriggerListener = new WeaponTriggerListener(this, weaponRegistry, weaponCooldownManager, weaponSkillEngine);
        int loadedWeapons = loadWeapons();
        int loadedMenus = loadMenus(true);
        int loadedDialogs = loadDialogs(true);
        int loadedCmds = loadCommandSkills(true);
        this.guiManager = new GuiManager(this, pluginConfig);

        this.registrar = new MythicMobsComponentRegistrar(this);
        this.registrar.populateDescriptors(componentRegistry);

        var pm = getServer().getPluginManager();
        pm.registerEvents(registrar, this);
        pm.registerEvents(new MythicDamageListener(damageEngine, parameterService), this);
        pm.registerEvents(new MobScalingListener(scalingEngine), this);
        pm.registerEvents(new MobAiAttachListener(aiAndBossEngine, getLogger()), this);
        pm.registerEvents(new MythicItemGenerateListener(this, itemAttributeEngine), this);
        pm.registerEvents(weaponTriggerListener, this);
        pm.registerEvents(customMenuEngine, this);
        pm.registerEvents(guiManager, this);
        pm.registerEvents(this, this);
        if (pluginConfig.isWeaponsEnabled()) {
            weaponTriggerListener.startHoldTask();
        }

        // Register placeholders immediately if MythicMobs is already initialized
        try {
            if (MythicBukkit.inst() != null && MythicBukkit.inst().getPlaceholderManager() != null) {
                new MxPlaceholderRegistrar(
                        variableResolver, aiAndBossEngine, damageEngine,
                        weaponRegistry, weaponSkillEngine, weaponCooldownManager, auraEngine
                ).registerAll(MythicBukkit.inst().getPlaceholderManager());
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
                + componentRegistry.listAll().size() + " registered components; weapons=" + loadedWeapons
                + ", menus=" + loadedMenus
                + ", dialogs=" + loadedDialogs
                + ", cmdSkills=" + loadedCmds
                + ", PlaceholderAPI=" + papiBridge.isAvailable()
                + ", WorldEdit=" + worldEditBridge.isAvailable()
                + ", FAWE=" + worldEditBridge.isFawe()
                + ", BetterModel=" + betterModelBridge.isAvailable()
                + ", ItemsAdder=" + itemsAdderBridge.isAvailable() + ").");
    }

    @Override
    public void onDisable() {
        if (weaponTriggerListener != null) weaponTriggerListener.stopHoldTask();
        if (betterModelBridge != null) betterModelBridge.shutdown();
        if (weaponCooldownManager != null) weaponCooldownManager.clearAll();
        if (commandSkillEngine != null) commandSkillEngine.clearAll();
        if (customMenuEngine != null) customMenuEngine.clear();
        if (dialogEngine != null) dialogEngine.clear();
        if (auraEngine != null) auraEngine.shutdown();
        if (orbitalEngine != null) orbitalEngine.shutdown();
        if (missileEngine != null) missileEngine.shutdown();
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
        this.weaponSkillEngine.setActionBarHudEnabled(pluginConfig.isWeaponActionBarHud());
        loadWeapons();
        loadMenus(false);
        loadDialogs(false);
        loadCommandSkills(false);
        if (pluginConfig.isWeaponsEnabled()) {
            this.weaponTriggerListener.startHoldTask();
        } else {
            this.weaponTriggerListener.stopHoldTask();
        }
        this.guiManager.reload(pluginConfig);
    }

    private int loadWeapons() {
        if (!pluginConfig.isWeaponsEnabled()) {
            return 0;
        }
        return weaponRegistry.loadFromDirectory(
                getDataFolder().toPath().resolve(pluginConfig.getWeaponsDirectory()),
                pluginConfig.getDoubleShiftWindowMillis(),
                pluginConfig.getHoldShiftTicks()
        );
    }

    private int loadMenus(boolean createExample) {
        return customMenuEngine.loadFromDirectory(
                getDataFolder().toPath().resolve(pluginConfig.getMenusDirectory()),
                createExample
        );
    }

    private int loadDialogs(boolean createExample) {
        return dialogEngine.loadFromDirectory(
                getDataFolder().toPath().resolve(pluginConfig.getDialogsDirectory()),
                createExample
        );
    }

    public int loadCommandSkills(boolean createExample) {
        int loaded = commandSkillEngine.loadFromDirectory(
                getDataFolder().toPath().resolve(pluginConfig.getCommandsDirectory()),
                createExample
        );
        commandSkillEngine.registerAllOnServer();
        return loaded;
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        java.util.UUID id = event.getEntity().getUniqueId();
        if (auraEngine != null) {
            auraEngine.onEntityDeath(id);
        }
        cleanupEntityState(id);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (auraEngine != null) {
            auraEngine.onEntityDamaged(event.getEntity().getUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (auraEngine == null) return;
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }
        auraEngine.onEntityAttack(damager.getUniqueId(), event.getEntity());
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (auraEngine == null) return;
        if (event.getEntity().getShooter() instanceof Entity shooter) {
            auraEngine.onEntityShoot(shooter.getUniqueId(), event.getEntity());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (auraEngine == null || event.getHitEntity() == null) return;
        if (auraEngine.tryReboundProjectile(event.getHitEntity().getUniqueId(), event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (auraEngine != null && event.hasChangedPosition()) {
            auraEngine.onEntityMoved(event.getPlayer().getUniqueId(), event.getTo());
        }
    }

    @EventHandler
    public void onMythicMobDespawn(MythicMobDespawnEvent event) {
        if (event.getEntity() != null) {
            cleanupEntityState(event.getEntity().getUniqueId());
        }
    }

    private void cleanupEntityState(java.util.UUID id) {
        if (id == null) return;
        if (auraEngine != null) auraEngine.clearEntity(id);
        variableStore.clearEntity(id);
        damageEngine.clearEntity(id);
        aiAndBossEngine.clearEntity(id);
    }

    public PluginConfig getPluginConfig() { return pluginConfig; }
    public ComponentRegistry getComponentRegistry() { return componentRegistry; }
    public PlaceholderApiBridge getPapiBridge() { return papiBridge; }
    public WorldEditBridge getWorldEditBridge() { return worldEditBridge; }
    public BetterModelBridge getBetterModelBridge() { return betterModelBridge; }
    public ItemsAdderBridge getItemsAdderBridge() { return itemsAdderBridge; }
    public ExpressionEngine getExpressionEngine() { return expressionEngine; }
    public VectorMathEngine getVectorMathEngine() { return vectorMathEngine; }
    public VariableStore getVariableStore() { return variableStore; }
    public VariableResolver getVariableResolver() { return variableResolver; }
    public MetaSkillParameterService getParameterService() { return parameterService; }
    public TargeterConditionEvaluator getTargeterConditionEvaluator() { return targeterConditionEvaluator; }
    public DamageEngine getDamageEngine() { return damageEngine; }
    public ScalingEngine getScalingEngine() { return scalingEngine; }
    public ItemAttributeEngine getItemAttributeEngine() { return itemAttributeEngine; }
    public DropAmountEngine getDropAmountEngine() { return dropAmountEngine; }
    public AuraEngine getAuraEngine() { return auraEngine; }
    public ProjectileEngine getProjectileEngine() { return projectileEngine; }
    public OrbitalEngine getOrbitalEngine() { return orbitalEngine; }
    public MissileEngine getMissileEngine() { return missileEngine; }
    public ChainMissileEngine getChainMissileEngine() { return chainMissileEngine; }
    public RaytraceEngine getRaytraceEngine() { return raytraceEngine; }
    public WorldEditOperationLimiter getWorldEditLimiter() { return worldEditLimiter; }
    public AiAndBossEngine getAiAndBossEngine() { return aiAndBossEngine; }
    public PackConverterEngine getPackConverterEngine() { return packConverterEngine; }
    public CustomMenuEngine getCustomMenuEngine() { return customMenuEngine; }
    public DialogEngine getDialogEngine() { return dialogEngine; }
    public CommandSkillEngine getCommandSkillEngine() { return commandSkillEngine; }
    public WeaponRegistry getWeaponRegistry() { return weaponRegistry; }
    public WeaponCooldownManager getWeaponCooldownManager() { return weaponCooldownManager; }
    public WeaponSkillEngine getWeaponSkillEngine() { return weaponSkillEngine; }
    public GuiManager getGuiManager() { return guiManager; }
}
