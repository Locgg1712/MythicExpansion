package dev.mythicexpansion.modules.weapon;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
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
    private record Equipped(WeaponRegistry.Passive passive, long untilTick) {}
    private final java.util.Map<UUID, Equipped> equipped = new java.util.HashMap<>();
    private long tick;
    private final Set<UUID> activeHolders = ConcurrentHashMap.newKeySet();
    private final java.util.Map<UUID, Long> lastLeftTriggerMs = new ConcurrentHashMap<>();
    private long leftDedupMillis = 50L;
    private java.util.function.LongSupplier clockMillis = System::currentTimeMillis;

    void setClockMillis(java.util.function.LongSupplier clockMillis) {
        if (clockMillis != null) this.clockMillis = clockMillis;
    }
    private SchedulerAdapter.CancellableTask holdTask;
    private SchedulerAdapter schedulerAdapter = new SchedulerAdapter();
    private CombatStateEngine combatStateEngine;
    private dev.mythicexpansion.modules.damage.DamageEventGuard damageEventGuard;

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

    public void setDamageEventGuard(dev.mythicexpansion.modules.damage.DamageEventGuard damageEventGuard) {
        this.damageEventGuard = damageEventGuard;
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
        lastLeftTriggerMs.clear();
        Set.copyOf(equipped.keySet()).forEach(this::endPassive);
        cooldownManager.clearGestures();
        if (engine != null) engine.clearTemporaryForms(null);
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
        if (sneaking && player.getUniqueId() != null) {
            cooldownManager.cancelGestures(player.getUniqueId());
            activeHolders.remove(player.getUniqueId());
        }
        if (trigger == WeaponTriggerType.SHIFT_LEFT_CLICK && player.isInsideVehicle()) {
            DragonRide ride = engine.ride(player.getUniqueId());
            if (ride != null && ride.summoning) return;
        }
        if (isLeft && !claimLeftClick(player.getUniqueId())) {
            return;
        }
        engine.trigger(player, weapon, trigger);
    }

    // Close-range melee swings fire EntityDamageByEntityEvent instead of LEFT_CLICK_AIR; intercept them too.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        dev.mythicexpansion.modules.damage.DamageEventGuard guard = this.damageEventGuard;
        if (guard == null && plugin instanceof dev.mythicexpansion.MythicExpansionPlugin mx && mx.getDamageEngine() != null) {
            guard = mx.getDamageEngine().getGuard();
        }
        if (guard != null && guard.isGuarded(event.getEntity().getUniqueId())) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) {
            return;
        }
        Optional<WeaponDefinition> weaponOpt = registry.resolveItem(player.getInventory().getItemInMainHand());
        if (weaponOpt.isEmpty()) {
            return;
        }
        WeaponDefinition weapon = weaponOpt.get();
        boolean sneaking = player.isSneaking();
        WeaponTriggerType trigger = sneaking ? WeaponTriggerType.SHIFT_LEFT_CLICK : WeaponTriggerType.LEFT_CLICK;
        WeaponSkillBinding binding = weapon.getBinding(trigger);
        if (binding == null || !binding.cancelVanillaInteract()) {
            return;
        }
        event.setCancelled(true);
        UUID pid = player.getUniqueId();
        if (!claimLeftClick(pid)) {
            return;
        }
        if (sneaking && pid != null) {
            cooldownManager.cancelGestures(pid);
            activeHolders.remove(pid);
        }
        engine.trigger(player, weapon, trigger);
    }

    private boolean claimLeftClick(UUID pid) {
        if (pid == null) {
            return true;
        }
        long now = clockMillis.getAsLong();
        Long prev = lastLeftTriggerMs.get(pid);
        if (prev != null && now - prev < leftDedupMillis) {
            return false;
        }
        lastLeftTriggerMs.put(pid, now);
        return true;
    }

    // Shift is still held when Shift + left click mounts the dragon.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDismount(org.bukkit.event.entity.EntityDismountEvent event) {
        if (!event.isCancellable() || !(event.getEntity() instanceof Player player)) return;
        DragonRide ride = engine.ride(player.getUniqueId());
        if (ride != null && ride.summoning && event.getDismounted() == ride.body) {
            event.setCancelled(true);
        }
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
            cooldownManager.cancelGestures(pid);
            return;
        }
        WeaponDefinition weapon = weaponOpt.get();

        // Check Double Shift first
        if (weapon.getBinding(WeaponTriggerType.DOUBLE_SHIFT) != null
                && cooldownManager.recordSneakPress(pid, weapon.id(), weapon.doubleShiftWindowMillis())) {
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
        cooldownManager.cancelGestures(pid);
        activeHolders.remove(pid);
        endPassive(pid);
        String newWeaponId = registry.resolveItem(player.getInventory().getItem(event.getNewSlot()))
                .map(WeaponDefinition::id)
                .orElse("");
        engine.cancelActiveReleasesExceptWeapon(pid, newWeaponId);
        if (combatStateEngine != null) {
            combatStateEngine.onWeaponSwap(pid, newWeaponId);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDropItem(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        UUID pid = player.getUniqueId();
        Optional<WeaponDefinition> dropped = registry.resolveItem(event.getItemDrop().getItemStack());
        String heldId = registry.resolveItem(player.getInventory().getItemInMainHand())
                .map(WeaponDefinition::id)
                .orElse("");
        if (dropped.isPresent() && !dropped.get().id().equalsIgnoreCase(heldId)) {
            engine.cancelActiveReleasesExceptWeapon(pid, heldId);
        } else if (heldId.isEmpty()) {
            engine.cancelActiveReleases(pid);
        }
    }

    private void clearTransientState(UUID pid) {
        activeHolders.remove(pid);
        cooldownManager.cancelGestures(pid);
        engine.cancelActiveReleases(pid);
        engine.clearTemporaryForms(pid);
        endPassive(pid);
        if (plugin instanceof dev.mythicexpansion.MythicExpansionPlugin mx) {
            mx.getBetterModelBridge().closeSlots(pid);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(org.bukkit.event.player.PlayerGameModeChangeEvent event) {
        clearTransientState(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        clearTransientState(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        clearTransientState(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID pid = event.getPlayer().getUniqueId();
        lastLeftTriggerMs.remove(pid);
        cooldownManager.clearPlayer(pid);
        engine.clearPlayerDiagnostics(pid);
        clearTransientState(pid);
        if (combatStateEngine != null) {
            combatStateEngine.clearPlayer(pid);
        }
    }

    private void endPassive(UUID id) {
        Equipped old = equipped.remove(id);
        if (old != null && plugin instanceof dev.mythicexpansion.MythicExpansionPlugin mx) {
            String key = old.passive().id();
            mx.getOrbitalEngine().endSlot(id, key);
            mx.getDamageEngine().removeAura(id, key);
        }
    }

    // Poll at 5 Hz to cover equipment changes inside the selected slot, including commands.
    void checkEquipped(Player player, long now) {
        UUID id = player.getUniqueId();
        var weapon = player.isDead() ? null : registry.resolveItem(player.getInventory().getItemInMainHand()).orElse(null);
        var passive = weapon == null ? null : registry.passive(weapon);
        if (passive != null && passive.hasHud() && weapon.actionBarEnabled() && engine.hudEnabled()) {
            player.sendActionBar(ShadowHud.render(id, weapon, engine, cooldownManager, passive));
        }
        var old = equipped.get(id);
        if (old != null && old.passive().equals(passive) && now < old.untilTick()) return;
        endPassive(id);
        if (passive != null && engine.activatePassive(player, passive.skill())) {
            equipped.put(id, new Equipped(passive, now + passive.durationTicks()));
        }
    }

    private void tickHolders() {
        tick += HOLD_TICK_INTERVAL;
        if (tick % 4 == 0 && registry.hasPassives()) {
            for (Player player : Bukkit.getOnlinePlayers()) checkEquipped(player, tick);
        }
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
