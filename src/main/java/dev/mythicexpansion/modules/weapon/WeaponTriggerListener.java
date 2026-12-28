package dev.mythicexpansion.modules.weapon;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.combat.CombatStateEngine;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Listens for player clicks and sneak gestures to trigger RPG class weapon skills.
 */
public final class WeaponTriggerListener implements Listener {

    private static final int HOLD_TICK_INTERVAL = 2;

    private final Plugin plugin;
    private final WeaponRegistry registry;
    private final WeaponCooldownManager cooldownManager;
    private final WeaponSkillEngine engine;
    private final Set<UUID> activeHolders = ConcurrentHashMap.newKeySet();
    private SchedulerAdapter.CancellableTask holdTask;
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();
    private CombatStateEngine combatStateEngine;

    public WeaponTriggerListener(
            Plugin plugin,
            WeaponRegistry registry,
            WeaponCooldownManager cooldownManager,
            WeaponSkillEngine engine
    ) {
        this.plugin = plugin;
        this.registry = registry;
        this.cooldownManager = cooldownManager;
        this.engine = engine;
    }

    public void setSchedulerAdapter(SchedulerAdapter schedulerAdapter) {
        if (schedulerAdapter != null) this.schedulerAdapter = schedulerAdapter;
    }

    public void setCombatStateEngine(CombatStateEngine combatStateEngine) {
        this.combatStateEngine = combatStateEngine;
    }

    public void startHoldTask() {
        stopHoldTask();
        this.holdTask = schedulerAdapter.runGlobalRepeating(plugin, this::tickHolders, HOLD_TICK_INTERVAL, HOLD_TICK_INTERVAL);
    }

    public void stopHoldTask() {
        if (holdTask != null) {
            holdTask.cancel();
            holdTask = null;
        }
        activeHolders.clear();
        cooldownManager.clearGestures();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action == Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        Optional<WeaponDefinition> weaponOpt = registry.resolveItem(player.getInventory().getItemInMainHand());
        if (weaponOpt.isEmpty()) {
            return;
        }
        WeaponDefinition weapon = weaponOpt.get();
        boolean isLeft = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean isRight = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!isLeft && !isRight) {
            return;
        }
        boolean sneaking = player.isSneaking();
        WeaponTriggerType trigger = isLeft
                ? (sneaking ? WeaponTriggerType.SHIFT_LEFT_CLICK : WeaponTriggerType.LEFT_CLICK)
                : (sneaking ? WeaponTriggerType.SHIFT_RIGHT_CLICK : WeaponTriggerType.RIGHT_CLICK);

        WeaponSkillBinding binding = weapon.getBinding(trigger);
        if (binding == null) {
            return;
        }
        if (binding.cancelVanillaInteract()) {
            event.setCancelled(true);
        }
        engine.trigger(player, weapon, trigger);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        UUID pid = player.getUniqueId();
        if (!event.isSneaking()) {
            cooldownManager.cancelHoldShift(pid);
            activeHolders.remove(pid);
            return;
        }

        Optional<WeaponDefinition> weaponOpt = registry.resolveItem(player.getInventory().getItemInMainHand());
        if (weaponOpt.isEmpty()) {
            return;
        }
        WeaponDefinition weapon = weaponOpt.get();

        // Check Double Shift first
        if (weapon.getBinding(WeaponTriggerType.DOUBLE_SHIFT) != null
                && cooldownManager.recordSneakPress(pid, weapon.doubleShiftWindowMillis())) {
            cooldownManager.cancelHoldShift(pid);
            activeHolders.remove(pid);
            engine.trigger(player, weapon, WeaponTriggerType.DOUBLE_SHIFT);
            return;
        }

        // Otherwise begin Hold Shift timer (for passive form switch)
        if (weapon.getBinding(WeaponTriggerType.HOLD_SHIFT) != null) {
            cooldownManager.startHoldShift(pid, weapon.id());
            activeHolders.add(pid);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        if (event.getNewSlot() == event.getPreviousSlot()) {
            return;
        }
        Player player = event.getPlayer();
        UUID pid = player.getUniqueId();
        cooldownManager.cancelHoldShift(pid);
        activeHolders.remove(pid);
        if (combatStateEngine != null) {
            String newWeaponId = registry.resolveItem(player.getInventory().getItem(event.getNewSlot()))
                    .map(WeaponDefinition::id)
                    .orElse("");
            combatStateEngine.onWeaponSwap(pid, newWeaponId);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID pid = event.getPlayer().getUniqueId();
        cooldownManager.clearPlayer(pid);
        activeHolders.remove(pid);
        if (combatStateEngine != null) {
            combatStateEngine.clearPlayer(pid);
        }
    }

    private void tickHolders() {
        if (activeHolders.isEmpty()) {
            return;
        }
        for (UUID pid : activeHolders.toArray(new UUID[0])) {
            Player player = Bukkit.getPlayer(pid);
            if (player == null || !player.isOnline() || !player.isSneaking()) {
                cooldownManager.cancelHoldShift(pid);
                activeHolders.remove(pid);
                continue;
            }
            Optional<WeaponDefinition> weaponOpt = registry.resolveItem(player.getInventory().getItemInMainHand());
            WeaponCooldownManager.HoldShiftState state = cooldownManager.getHoldState(pid);
            if (weaponOpt.isEmpty() || state == null || !weaponOpt.get().id().equals(state.weaponId())) {
                cooldownManager.cancelHoldShift(pid);
                activeHolders.remove(pid);
                continue;
            }
            WeaponDefinition weapon = weaponOpt.get();
            double progress = cooldownManager.tickHoldShift(pid, HOLD_TICK_INTERVAL, weapon.holdShiftTicks());
            if (progress < 0.0) {
                activeHolders.remove(pid);
                continue;
            }
            if (progress >= 1.0) {
                activeHolders.remove(pid);
                cooldownManager.cancelHoldShift(pid);
                engine.trigger(player, weapon, WeaponTriggerType.HOLD_SHIFT);
            } else {
                engine.showHoldProgress(player, weapon, progress);
            }
        }
    }
}
