package dev.mythicexpansion;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import dev.mythicexpansion.core.integration.MythicMobsComponentRegistrar;
import dev.mythicexpansion.core.integration.PlaceholderApiBridge;
import dev.mythicexpansion.core.integration.WorldEditBridge;
import dev.mythicexpansion.core.registry.ComponentRegistry;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.ai.AiAndBossEngine;
import dev.mythicexpansion.modules.ai.AsyncAiSnapshotExecutor;
import dev.mythicexpansion.modules.ai.MobAiAttachListener;
import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.cinematic.CinematicEngine;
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
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.projectile.BulletEngine;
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
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Input;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Main entrypoint for the MythicExpansion plugin.
 * Wires all independent modules cleanly against the public Paper and MythicMobs 5.14.0 APIs.
 */
public final class MythicExpansionPlugin extends JavaPlugin implements Listener {

    private PluginConfig pluginConfig;
    private dev.mythicexpansion.core.compat.ServerPlatformProfile platformProfile;
    private SchedulerAdapter schedulerAdapter;
    private dev.mythicexpansion.core.perf.EngineProfiler engineProfiler;
    private dev.mythicexpansion.core.debug.SkillTraceEngine skillTraceEngine;
    private AsyncAiSnapshotExecutor asyncAiExecutor;
    private ComponentRegistry componentRegistry;
    private PlaceholderApiBridge papiBridge;
    private WorldEditBridge worldEditBridge;
    private BetterModelBridge betterModelBridge;
    private dev.mythicexpansion.core.integration.ModelHitboxSyncEngine modelHitboxSyncEngine;
    private ItemsAdderBridge itemsAdderBridge;

    private ExpressionEngine expressionEngine;
    private VectorMathEngine vectorMathEngine;
    private VariableStore variableStore;
    private VariableResolver variableResolver;
    private MetaSkillParameterService parameterService;
    private TargeterConditionEvaluator targeterConditionEvaluator;
    private DamageEngine damageEngine;
    private ScalingEngine scalingEngine;
    private MobScalingListener mobScalingListener;
    private ItemAttributeEngine itemAttributeEngine;
    private DropAmountEngine dropAmountEngine;
    private AuraEngine auraEngine;
    private ProjectileEngine projectileEngine;
    private BulletEngine bulletEngine;
    private OrbitalEngine orbitalEngine;
    private MissileEngine missileEngine;
    private ChainMissileEngine chainMissileEngine;
    private RaytraceEngine raytraceEngine;
    private WorldEditOperationLimiter worldEditLimiter;
    private AiAndBossEngine aiAndBossEngine;
    private PackConverterEngine packConverterEngine;
    private dev.mythicexpansion.modules.converter.PackValidatorEngine packValidatorEngine;
    private dev.mythicexpansion.core.encounter.EncounterManager encounterManager;
    private CustomMenuEngine customMenuEngine;
    private DialogEngine dialogEngine;
    private CommandSkillEngine commandSkillEngine;
    private CinematicEngine cinematicEngine;
    private PinEngine pinEngine;
    private WeaponRegistry weaponRegistry;
    private WeaponCooldownManager weaponCooldownManager;
    private WeaponSkillEngine weaponSkillEngine;
    private WeaponTriggerListener weaponTriggerListener;
    private dev.mythicexpansion.modules.combat.CombatStateEngine combatStateEngine;
    private GuiManager guiManager;
    private MythicMobsComponentRegistrar registrar;
    private dev.mythicexpansion.api.MythicExpansionApi api;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.pluginConfig = PluginConfig.load(getConfig(), getLogger());
        this.platformProfile = dev.mythicexpansion.core.compat.ServerPlatformProfile.detect();
        this.schedulerAdapter = new SchedulerAdapter();
        this.engineProfiler = new dev.mythicexpansion.core.perf.EngineProfiler();
        this.skillTraceEngine = new dev.mythicexpansion.core.debug.SkillTraceEngine();
        this.asyncAiExecutor = new AsyncAiSnapshotExecutor(pluginConfig.getAiAsyncWorkerThreads());

        this.componentRegistry = new ComponentRegistry(getLogger());
        this.papiBridge = new PlaceholderApiBridge();
        this.worldEditBridge = WorldEditBridge.detect(this, getLogger());
        this.worldEditBridge.setSchedulerAdapter(schedulerAdapter);
        this.betterModelBridge = BetterModelBridge.detect(this, getLogger());
        this.betterModelBridge.setSchedulerAdapter(schedulerAdapter);
        this.modelHitboxSyncEngine = new dev.mythicexpansion.core.integration.ModelHitboxSyncEngine(getLogger());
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
        this.parameterService.setSkillTraceEngine(skillTraceEngine);
        this.parameterService.setEngineProfiler(engineProfiler);
        this.targeterConditionEvaluator = new TargeterConditionEvaluator(variableResolver);
        this.damageEngine = new DamageEngine(pluginConfig);
        this.scalingEngine = new ScalingEngine(expressionEngine, pluginConfig);
        this.mobScalingListener = new MobScalingListener(scalingEngine, expressionEngine);
        this.itemAttributeEngine = new ItemAttributeEngine(variableResolver);
        this.dropAmountEngine = new DropAmountEngine(variableResolver);
        this.auraEngine = new AuraEngine(this, targeterConditionEvaluator, parameterService);
        this.auraEngine.setSchedulerAdapter(schedulerAdapter);
        this.auraEngine.setProfiler(engineProfiler);
        this.variableResolver.setAuraEngine(this.auraEngine);
        this.projectileEngine = new ProjectileEngine(this, pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.projectileEngine.setSchedulerAdapter(schedulerAdapter);
        this.projectileEngine.setProfiler(engineProfiler);
        this.projectileEngine.setBetterModelBridge(betterModelBridge);
        this.bulletEngine = new BulletEngine(this, parameterService);
        this.bulletEngine.setSchedulerAdapter(schedulerAdapter);
        this.bulletEngine.setConditionEvaluator(targeterConditionEvaluator);
        this.bulletEngine.setBetterModelBridge(betterModelBridge);
        this.bulletEngine.setProfiler(engineProfiler);
        this.bulletEngine.setMaxActiveBullets(pluginConfig.getMaxActiveProjectiles());
        this.orbitalEngine = new OrbitalEngine(this, betterModelBridge, targeterConditionEvaluator, parameterService);
        this.orbitalEngine.setSchedulerAdapter(schedulerAdapter);
        this.orbitalEngine.setProfiler(engineProfiler);
        this.missileEngine = new MissileEngine(this, targeterConditionEvaluator, parameterService);
        this.missileEngine.setSchedulerAdapter(schedulerAdapter);
        this.missileEngine.setProfiler(engineProfiler);
        this.chainMissileEngine = new ChainMissileEngine(this, pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.chainMissileEngine.setSchedulerAdapter(schedulerAdapter);
        this.raytraceEngine = new RaytraceEngine(pluginConfig, damageEngine, targeterConditionEvaluator, parameterService);
        this.raytraceEngine.setSchedulerAdapter(this, schedulerAdapter);
        this.worldEditLimiter = new WorldEditOperationLimiter(pluginConfig);
        this.aiAndBossEngine = new AiAndBossEngine(this, pluginConfig, targeterConditionEvaluator, parameterService);
        this.packConverterEngine = new PackConverterEngine();
        this.packValidatorEngine = new dev.mythicexpansion.modules.converter.PackValidatorEngine(expressionEngine, targeterConditionEvaluator);
        this.encounterManager = new dev.mythicexpansion.core.encounter.EncounterManager();
        this.customMenuEngine = new CustomMenuEngine(variableResolver, targeterConditionEvaluator, parameterService, getLogger());
        this.customMenuEngine.setSchedulerAdapter(this, schedulerAdapter);
        this.dialogEngine = new DialogEngine(this, variableResolver, parameterService, getLogger());
        this.dialogEngine.setSchedulerAdapter(schedulerAdapter);
        this.dialogEngine.setPlatformProfile(platformProfile);
        this.commandSkillEngine = new CommandSkillEngine(this, parameterService, variableResolver, getLogger());
        this.cinematicEngine = new CinematicEngine(this, getLogger());
        this.cinematicEngine.setSchedulerAdapter(schedulerAdapter);
        this.cinematicEngine.setSkillService(parameterService);
        this.pinEngine = new PinEngine(getLogger());
        this.parameterService.setPinEngine(pinEngine);
        this.weaponRegistry = new WeaponRegistry(this, itemsAdderBridge, getLogger());
        this.weaponCooldownManager = new WeaponCooldownManager();
        this.weaponSkillEngine = new WeaponSkillEngine(
                weaponRegistry, weaponCooldownManager, variableStore, itemsAdderBridge, pluginConfig.isWeaponActionBarHud()
        );
        this.weaponSkillEngine.setLogger(getLogger());
        this.weaponSkillEngine.configureFlight(this, schedulerAdapter);
        this.weaponSkillEngine.setSkillTraceEngine(skillTraceEngine);
        this.weaponSkillEngine.setAuraActiveChecker(auraEngine::hasAura);
        this.weaponSkillEngine.setAuraTerminator((pid, aura) -> auraEngine.removeAura(pid, aura, true));
        this.skillTraceEngine.setLateFailureListener(weaponSkillEngine::recordLateFailure);
        this.combatStateEngine = new dev.mythicexpansion.modules.combat.CombatStateEngine();
        this.weaponTriggerListener = new WeaponTriggerListener(this, weaponRegistry, weaponCooldownManager, weaponSkillEngine);
        this.weaponTriggerListener.setSchedulerAdapter(schedulerAdapter);
        this.weaponTriggerListener.setCombatStateEngine(combatStateEngine);
        int loadedWeapons = loadWeapons();
        int loadedMenus = loadMenus(true);
        int loadedDialogs = loadDialogs(true);
        int loadedCmds = loadCommandSkills(true);
        int loadedCinematics = loadCinematics(true);
        int loadedPins = loadPins();
        this.guiManager = new GuiManager(this, pluginConfig);
        this.guiManager.setSchedulerAdapter(schedulerAdapter);
        this.engineProfiler.setResourceSnapshotSupplier(() -> new dev.mythicexpansion.core.perf.EngineProfiler.ResourceSnapshot(
                projectileEngine != null ? projectileEngine.activeCount() : 0,
                bulletEngine != null ? bulletEngine.getActiveCount() : 0,
                (auraEngine != null ? auraEngine.getActiveCount() : 0)
                        + (cinematicEngine != null ? cinematicEngine.getActiveCount() : 0),
                betterModelBridge != null ? betterModelBridge.getActiveTrackerCount() : 0,
                modelHitboxSyncEngine != null ? modelHitboxSyncEngine.activeSessionCount() : 0
        ));

        this.registrar = new MythicMobsComponentRegistrar(this);
        this.registrar.populateDescriptors(componentRegistry);
        this.api = new dev.mythicexpansion.api.DefaultMythicExpansionApi(
                getPluginMeta().getVersion(),
                componentRegistry,
                packValidatorEngine,
                weaponRegistry,
                weaponSkillEngine,
                pinEngine,
                combatStateEngine,
                skillTraceEngine,
                engineProfiler,
                modelHitboxSyncEngine
        );

        var pm = getServer().getPluginManager();
        pm.registerEvents(registrar, this);
        pm.registerEvents(new MythicDamageListener(damageEngine, parameterService), this);
        pm.registerEvents(mobScalingListener, this);
        pm.registerEvents(new MobAiAttachListener(aiAndBossEngine, getLogger()), this);
        pm.registerEvents(new MythicItemGenerateListener(this, itemAttributeEngine), this);
        pm.registerEvents(weaponTriggerListener, this);
        pm.registerEvents(customMenuEngine, this);
        pm.registerEvents(cinematicEngine, this);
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

        getLogger().info("MythicExpansion v" + getPluginMeta().getVersion() + " enabled ["
                + platformProfile.shortSummary() + "; DataComponents="
                + platformProfile.supportedDataComponentCount() + "/" + platformProfile.dataComponents().size() + "] ("
                + componentRegistry.listAll().size() + " registered components; scheduler=" + schedulerAdapter.modeName()
                + ", weapons=" + loadedWeapons
                + ", menus=" + loadedMenus
                + ", dialogs=" + loadedDialogs
                + ", cmdSkills=" + loadedCmds
                + ", cinematics=" + loadedCinematics
                + ", pins=" + loadedPins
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
        if (modelHitboxSyncEngine != null) modelHitboxSyncEngine.shutdown();
        if (weaponCooldownManager != null) weaponCooldownManager.clearAll();
        if (weaponSkillEngine != null) {
            weaponSkillEngine.cancelAllActiveReleases();
            weaponSkillEngine.clearAllDiagnostics();
        }
        if (skillTraceEngine != null) skillTraceEngine.clearAll();
        if (combatStateEngine != null) combatStateEngine.clearAll();
        if (commandSkillEngine != null) commandSkillEngine.clearAll();
        if (customMenuEngine != null) {
            customMenuEngine.shutdown();
            customMenuEngine.clear();
        }
        if (dialogEngine != null) dialogEngine.clear();
        if (cinematicEngine != null) cinematicEngine.shutdown();
        if (pinEngine != null) pinEngine.save();
        if (auraEngine != null) auraEngine.shutdown();
        if (bulletEngine != null) bulletEngine.shutdown();
        if (orbitalEngine != null) orbitalEngine.shutdown();
        if (missileEngine != null) missileEngine.shutdown();
        if (projectileEngine != null) projectileEngine.shutdown();
        if (chainMissileEngine != null) chainMissileEngine.shutdown();
        if (asyncAiExecutor != null) asyncAiExecutor.shutdown();
        if (guiManager != null) guiManager.shutdown();
        if (aiAndBossEngine != null) aiAndBossEngine.clearAll();
        if (encounterManager != null) encounterManager.endAll();
        if (mobScalingListener != null) mobScalingListener.clearCache();
        if (damageEngine != null) damageEngine.clearAllRuntimeState();
        if (itemAttributeEngine != null) itemAttributeEngine.clearCache();
        if (variableStore != null) variableStore.clearAll();
        if (expressionEngine != null) expressionEngine.clearCache();
        dev.mythicexpansion.modules.skill.placeholders.MxPlaceholderServices.clear();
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
        this.weaponSkillEngine.cancelAllActiveReleases();
        this.weaponSkillEngine.setActionBarHudEnabled(pluginConfig.isWeaponActionBarHud());
        loadWeapons();
        loadMenus(false);
        loadDialogs(false);
        loadCommandSkills(false);
        loadCinematics(false);
        loadPins();
        if (pluginConfig.isWeaponsEnabled()) {
            this.weaponTriggerListener.startHoldTask();
        } else {
            this.weaponTriggerListener.stopHoldTask();
        }
        this.guiManager.reload(pluginConfig);
    }

    private int loadWeapons() {
        if (!pluginConfig.isWeaponsEnabled()) {
            weaponRegistry.clear();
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

    public int loadCinematics(boolean createExample) {
        return cinematicEngine.loadFromDirectory(
                getDataFolder().toPath().resolve(pluginConfig.getCinematicsDirectory()),
                createExample
        );
    }

    public int loadPins() {
        return pinEngine.load(getDataFolder().toPath().resolve("pins.yml"));
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        java.util.UUID id = event.getEntity().getUniqueId();
        if (auraEngine != null) {
            auraEngine.onEntityDeath(id);
        }
        cleanupEntityState(id);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (auraEngine == null) return;
        java.util.UUID id = event.getEntity().getUniqueId();
        AuraEngine.DamageOutcome outcome = auraEngine.handleIncomingDamage(id, event.getDamage());
        if (outcome.cancelled()) {
            event.setDamage(0.0);
            event.setCancelled(true);
            return;
        }
        if (Math.abs(outcome.remainingDamage() - outcome.originalDamage()) > 1e-6) {
            event.setDamage(outcome.remainingDamage());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (auraEngine == null) return;
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }
        if (auraEngine.isStunned(damager.getUniqueId())) {
            event.setCancelled(true);
            return;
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
        if (auraEngine == null || !event.hasChangedPosition()) return;
        java.util.UUID playerId = event.getPlayer().getUniqueId();
        if (auraEngine.isStunned(playerId)) {
            event.setCancelled(true);
            return;
        }
        auraEngine.onEntityMoved(playerId, event.getTo());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (auraEngine != null) {
            auraEngine.onBlockBreak(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (auraEngine != null) {
            auraEngine.onBlockPlace(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (auraEngine == null) return;
        java.util.UUID playerId = event.getPlayer().getUniqueId();
        Action action = event.getAction();
        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            auraEngine.onLeftClick(playerId);
        }
        auraEngine.onInteract(playerId);
    }

    @EventHandler
    public void onPlayerInput(PlayerInputEvent event) {
        if (auraEngine == null) return;
        Input input = event.getInput();
        List<String> keys = new ArrayList<>(4);
        if (input.isForward()) keys.add("forward");
        if (input.isBackward()) keys.add("backward");
        if (input.isLeft()) keys.add("left");
        if (input.isRight()) keys.add("right");
        if (input.isJump()) keys.add("jump");
        if (input.isSneak()) keys.add("sneak");
        if (input.isSprint()) keys.add("sprint");
        if (!keys.isEmpty()) {
            auraEngine.onPlayerInput(event.getPlayer().getUniqueId(), String.join(",", keys));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        if (auraEngine == null || schedulerAdapter == null) return;
        String msg = PlainTextComponentSerializer.plainText().serialize(event.message());
        var player = event.getPlayer();
        schedulerAdapter.runAtEntity(this, player, () -> auraEngine.onChat(player.getUniqueId(), msg));
    }

    @EventHandler
    public void onMythicMobDespawn(MythicMobDespawnEvent event) {
        if (event.getEntity() != null) {
            cleanupEntityState(event.getEntity().getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            java.util.UUID pid = event.getPlayer().getUniqueId();
            if (pinEngine != null) {
                pinEngine.clearOwner(pid);
            }
            if (skillTraceEngine != null) {
                skillTraceEngine.clearPlayer(pid);
            }
            if (modelHitboxSyncEngine != null) {
                modelHitboxSyncEngine.cancelForOwner(pid);
            }
            if (encounterManager != null) {
                encounterManager.onEntityLeave(pid,
                        dev.mythicexpansion.core.encounter.EncounterManager.LeaveReason.QUIT);
            }
        }
    }

    @EventHandler
    public void onPlayerChangedWorld(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        if (event.getPlayer() != null) {
            java.util.UUID pid = event.getPlayer().getUniqueId();
            if (modelHitboxSyncEngine != null) {
                modelHitboxSyncEngine.cancelForOwner(pid);
            }
            if (encounterManager != null) {
                encounterManager.onEntityLeave(pid,
                        dev.mythicexpansion.core.encounter.EncounterManager.LeaveReason.WORLD_CHANGE);
            }
        }
    }

    private void cleanupEntityState(java.util.UUID id) {
        if (id == null) return;
        if (encounterManager != null) {
            encounterManager.onEntityLeave(id, dev.mythicexpansion.core.encounter.EncounterManager.LeaveReason.DEATH);
        }
        if (pinEngine != null) pinEngine.clearOwner(id);
        if (skillTraceEngine != null) skillTraceEngine.clearPlayer(id);
        if (combatStateEngine != null) combatStateEngine.clearPlayer(id);
        if (modelHitboxSyncEngine != null) modelHitboxSyncEngine.cancelForOwner(id);
        if (auraEngine != null) auraEngine.clearEntity(id);
        if (mobScalingListener != null) mobScalingListener.removeEntity(id);
        variableStore.clearEntity(id);
        damageEngine.clearEntity(id);
        aiAndBossEngine.clearEntity(id);
    }

    public PluginConfig getPluginConfig() { return pluginConfig; }
    public dev.mythicexpansion.core.compat.ServerPlatformProfile getPlatformProfile() { return platformProfile; }
    public SchedulerAdapter getSchedulerAdapter() { return schedulerAdapter; }
    public dev.mythicexpansion.core.perf.EngineProfiler getEngineProfiler() { return engineProfiler; }
    public dev.mythicexpansion.core.debug.SkillTraceEngine getSkillTraceEngine() { return skillTraceEngine; }
    public dev.mythicexpansion.modules.combat.CombatStateEngine getCombatStateEngine() { return combatStateEngine; }
    public AsyncAiSnapshotExecutor getAsyncAiExecutor() { return asyncAiExecutor; }
    public ComponentRegistry getComponentRegistry() { return componentRegistry; }
    public PlaceholderApiBridge getPapiBridge() { return papiBridge; }
    public WorldEditBridge getWorldEditBridge() { return worldEditBridge; }
    public BetterModelBridge getBetterModelBridge() { return betterModelBridge; }
    public dev.mythicexpansion.core.integration.ModelHitboxSyncEngine getModelHitboxSyncEngine() { return modelHitboxSyncEngine; }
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
    public BulletEngine getBulletEngine() { return bulletEngine; }
    public OrbitalEngine getOrbitalEngine() { return orbitalEngine; }
    public MissileEngine getMissileEngine() { return missileEngine; }
    public ChainMissileEngine getChainMissileEngine() { return chainMissileEngine; }
    public RaytraceEngine getRaytraceEngine() { return raytraceEngine; }
    public WorldEditOperationLimiter getWorldEditLimiter() { return worldEditLimiter; }
    public AiAndBossEngine getAiAndBossEngine() { return aiAndBossEngine; }
    public PackConverterEngine getPackConverterEngine() { return packConverterEngine; }
    public dev.mythicexpansion.modules.converter.PackValidatorEngine getPackValidatorEngine() { return packValidatorEngine; }
    public dev.mythicexpansion.core.encounter.EncounterManager getEncounterManager() { return encounterManager; }
    public CustomMenuEngine getCustomMenuEngine() { return customMenuEngine; }
    public DialogEngine getDialogEngine() { return dialogEngine; }
    public CommandSkillEngine getCommandSkillEngine() { return commandSkillEngine; }
    public CinematicEngine getCinematicEngine() { return cinematicEngine; }
    public PinEngine getPinEngine() { return pinEngine; }
    public WeaponRegistry getWeaponRegistry() { return weaponRegistry; }
    public WeaponCooldownManager getWeaponCooldownManager() { return weaponCooldownManager; }
    public WeaponSkillEngine getWeaponSkillEngine() { return weaponSkillEngine; }
    public GuiManager getGuiManager() { return guiManager; }
    public dev.mythicexpansion.api.MythicExpansionApi getApi() { return api; }
}
