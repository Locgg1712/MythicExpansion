package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.core.integration.ItemsAdderBridge;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.Skill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.SkillMetadataImpl;
import io.lumine.mythic.core.skills.SkillTriggers;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

/**
 * Coordinates player class weapon form switching, item_model / ItemsAdder visual swapping,
 * cooldown checks, ActionBar HUD feedback, structured cast diagnostics, and MythicMobs Free skill invocation.
 */
public final class WeaponSkillEngine {

    public static final int MAX_RECENT_CASTS_PER_PLAYER = 32;
    public static final int MAX_INDEXED_CASTS = 256;

    public record DispatchResult(WeaponCastResult.CastOutcome outcome, String detail) {}

    @FunctionalInterface
    public interface SkillInvoker {
        DispatchResult invoke(Player player, String skillName, String castId);
    }

    private record ReleaseKey(UUID playerId, String weaponId, WeaponTriggerType trigger, String cooldownGroup) {}
    private record ReleaseGrant(String castId, String releaseSkill, String releaseAura, AtomicBoolean consumed) {}

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final WeaponRegistry registry;
    private final WeaponCooldownManager cooldownManager;
    private final VariableStore variableStore;
    private final ItemsAdderBridge itemsAdderBridge;
    private boolean actionBarHudEnabled;
    private SkillInvoker skillInvoker = WeaponSkillEngine::defaultInvokeMythicSkill;
    private BiPredicate<UUID, String> auraActiveChecker = (id, aura) -> false;
    private BiConsumer<UUID, String> auraTerminator = (id, aura) -> {};
    private final Map<ReleaseKey, ReleaseGrant> activeReleases = new ConcurrentHashMap<>();
    private Logger logger;
    private LongSupplier clockMillis = System::currentTimeMillis;
    private long failureLogIntervalMillis = 5_000L;
    private dev.mythicexpansion.core.debug.SkillTraceEngine skillTraceEngine;

    // A delayed child can only finish the particular cast which opened a temporary form.
    private record FormKey(UUID owner, String variable) {}
    private record ActiveForm(String castId, String form) {}
    private final Map<UUID, DragonRide> rides = new java.util.HashMap<>();

    void mountDragon(Player player, String variable, String cast, int ticks, String model) {
        if (!(flightPlugin instanceof dev.mythicexpansion.MythicExpansionPlugin mx)) return;
        UUID id = player.getUniqueId();
        if (!ownsForm(id, variable, cast)) return;
        if (!player.isInsideVehicle() && !player.isDead() && player.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
            DragonRide ride = new DragonRide(mx, player, variable, cast, ticks);
            if (ride.start(model)) {
                rides.put(id, ride);
                return;
            }
        }
        setFormRaw(id, variable, "NORMAL");
        mx.getAuraEngine().removeAura(id, "shadow_dragon_rider", false);
        player.sendActionBar(Component.text("Not enough space to mount", NamedTextColor.RED));
    }

    DragonRide ride(UUID id) { return rides.get(id); }

    void stopRide(UUID id) {
        DragonRide ride = rides.remove(id);
        if (ride != null) ride.close();
    }

    private record Flight(Player player, String variable, boolean allowed, boolean flying, SchedulerAdapter.CancellableTask timeout) {
        void restore() {
            timeout.cancel();
            if (!flying) player.setFlying(false);
            if (!allowed) {
                player.setAllowFlight(false);
                if (!player.isDead() && !player.isOnGround()) {
                    player.setFallDistance(0);
                    player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                            org.bukkit.potion.PotionEffectType.SLOW_FALLING, 80, 0, true, false));
                }
            }
        }
    }
    private final Map<UUID, Flight> flights = new java.util.HashMap<>();
    private org.bukkit.plugin.Plugin flightPlugin;

    private SchedulerAdapter flightScheduler;

    public void configureFlight(org.bukkit.plugin.Plugin plugin, SchedulerAdapter scheduler) {
        this.flightPlugin = plugin;
        this.flightScheduler = scheduler;
    }

    // A second deadline releases flight even if a delayed Mythic skill is cancelled on reload.
    void startFlight(Player player, String variable, String castId, int ticks) {
        UUID owner = player.getUniqueId();
        if (flightPlugin == null || ticks <= 0 || !ownsForm(owner, variable, castId)
                || player.isDead() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        endFlight(owner);
        var timeout = flightScheduler.runAtEntityDelayed(flightPlugin, player,
                () -> {
                    if (ownsForm(owner, variable, castId)) {
                        activeForms.remove(new FormKey(owner, variable.toLowerCase(Locale.ROOT)));
                        variableStore.setEntity(owner, variable, null);
                    }
                    endFlight(owner);
                }, Math.min(ticks, 600) + 4L);
        flights.put(owner, new Flight(player, variable, player.getAllowFlight(), player.isFlying(), timeout));
        player.setAllowFlight(true);
        player.setFlying(true);
    }

    private void endFlight(UUID id) {
        Flight old = flights.remove(id);
        if (old != null) old.restore();
    }
    private final Map<FormKey, ActiveForm> activeForms = new ConcurrentHashMap<>();

    void trackForm(UUID owner, String variable, String form, String castId) {
        activeForms.put(new FormKey(owner, variable.toLowerCase(Locale.ROOT)), new ActiveForm(castId, form));
    }

    public boolean ownsForm(UUID owner, String variable, String castId) {
        ActiveForm active = activeForms.get(new FormKey(owner, variable.toLowerCase(Locale.ROOT)));
        return active != null && active.castId().equals(castId)
                && active.form().equals(getForm(owner, variable, ""));
    }

    public void clearTemporaryForms(UUID owner) {
        if (owner != null) stopRide(owner);
        else java.util.Set.copyOf(rides.keySet()).forEach(this::stopRide);
        if (owner != null) endFlight(owner);
        else java.util.Set.copyOf(flights.keySet()).forEach(this::endFlight);
        activeForms.forEach((key, active) -> {
            if ((owner == null || owner.equals(key.owner())) && activeForms.remove(key, active)
                    && active.form().equals(getForm(key.owner(), key.variable(), ""))) {
                variableStore.setEntity(key.owner(), key.variable(), null);
            }
        });
    }

    private final AtomicLong castSequence = new AtomicLong(0L);
    private final Map<UUID, Deque<String>> playerCastOrder = new ConcurrentHashMap<>();
    private final Map<String, WeaponCastResult.CastAttemptResult> castsById = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, WeaponCastResult.CastAttemptResult> eldest) {
            return size() > MAX_INDEXED_CASTS;
        }
    };
    private final Map<String, Long> lastFailureLogMillis = new ConcurrentHashMap<>();

    public WeaponSkillEngine(
            WeaponRegistry registry,
            WeaponCooldownManager cooldownManager,
            VariableStore variableStore,
            boolean actionBarHudEnabled
    ) {
        this(registry, cooldownManager, variableStore, ItemsAdderBridge.disabled(null), actionBarHudEnabled);
    }

    public WeaponSkillEngine(
            WeaponRegistry registry,
            WeaponCooldownManager cooldownManager,
            VariableStore variableStore,
            ItemsAdderBridge itemsAdderBridge,
            boolean actionBarHudEnabled
    ) {
        this.registry = registry;
        this.cooldownManager = cooldownManager;
        this.variableStore = variableStore;
        this.itemsAdderBridge = itemsAdderBridge != null ? itemsAdderBridge : ItemsAdderBridge.disabled(null);
        this.actionBarHudEnabled = actionBarHudEnabled;
    }

    boolean hudEnabled() { return actionBarHudEnabled; }
    private boolean usesShadowHud(WeaponDefinition weapon) {
        var passive = registry == null || weapon == null ? null : registry.passive(weapon);
        return passive != null && passive.hasHud();
    }

    public int getIntVar(UUID playerId, String varName) {
        if (playerId == null || varName == null || varName.isBlank() || variableStore == null) {
            return 0;
        }
        return variableStore.getEntity(playerId, varName)
                .map(val -> {
                    if (val instanceof Number n) return n.intValue();
                    try {
                        return (int) Math.round(Double.parseDouble(val.toString().trim()));
                    } catch (NumberFormatException ignored) {
                        return 0;
                    }
                })
                .orElse(0);
    }

    public void setActionBarHudEnabled(boolean enabled) {
        this.actionBarHudEnabled = enabled;
    }

    public void setSkillInvoker(SkillInvoker skillInvoker) {
        this.skillInvoker = skillInvoker != null ? skillInvoker : WeaponSkillEngine::defaultInvokeMythicSkill;
    }

    public void setLogger(Logger logger) {
        this.logger = logger;
    }

    public void setClockMillis(LongSupplier clockMillis) {
        this.clockMillis = clockMillis != null ? clockMillis : System::currentTimeMillis;
    }

    public void setFailureLogIntervalMillis(long intervalMillis) {
        this.failureLogIntervalMillis = Math.max(0L, intervalMillis);
    }

    public void setSkillTraceEngine(dev.mythicexpansion.core.debug.SkillTraceEngine skillTraceEngine) {
        this.skillTraceEngine = skillTraceEngine;
    }

    public void setAuraActiveChecker(BiPredicate<UUID, String> auraActiveChecker) {
        this.auraActiveChecker = auraActiveChecker != null ? auraActiveChecker : (id, aura) -> false;
    }

    public void setAuraTerminator(BiConsumer<UUID, String> auraTerminator) {
        this.auraTerminator = auraTerminator != null ? auraTerminator : (id, aura) -> {};
    }

    public void cancelActiveReleases(UUID playerId) {
        if (playerId == null) {
            return;
        }
        cancelActiveReleasesExceptWeapon(playerId, null);
    }

    public void cancelActiveReleasesExceptWeapon(UUID playerId, String heldWeaponId) {
        if (playerId == null) {
            return;
        }
        String keep = heldWeaponId == null ? "" : heldWeaponId.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<ReleaseKey, ReleaseGrant> entry : activeReleases.entrySet()) {
            ReleaseKey key = entry.getKey();
            if (!playerId.equals(key.playerId())) {
                continue;
            }
            if (!keep.isEmpty() && keep.equals(key.weaponId())) {
                continue;
            }
            ReleaseGrant grant = entry.getValue();
            if (activeReleases.remove(key, grant) && grant.consumed().compareAndSet(false, true)) {
                if (auraActiveChecker.test(playerId, grant.releaseAura())) {
                    auraTerminator.accept(playerId, grant.releaseAura());
                }
            }
        }
    }

    public void cancelAllActiveReleases() {
        for (Map.Entry<ReleaseKey, ReleaseGrant> entry : activeReleases.entrySet()) {
            ReleaseKey key = entry.getKey();
            ReleaseGrant grant = entry.getValue();
            if (activeReleases.remove(key, grant) && grant.consumed().compareAndSet(false, true)) {
                if (auraActiveChecker.test(key.playerId(), grant.releaseAura())) {
                    auraTerminator.accept(key.playerId(), grant.releaseAura());
                }
            }
        }
    }

    public String getForm(UUID playerId, WeaponDefinition weapon) {
        if (playerId == null || weapon == null) {
            return "DEFAULT";
        }
        return getForm(playerId, weapon.formVariable(), weapon.defaultForm());
    }

    public String getForm(UUID playerId, String varName, String defaultForm) {
        if (playerId == null || varName == null || varName.isBlank()) {
            return defaultForm != null ? defaultForm.toUpperCase(Locale.ROOT) : "DEFAULT";
        }
        return variableStore.getEntity(playerId, varName)
                .map(Object::toString)
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .orElse(defaultForm != null ? defaultForm.toUpperCase(Locale.ROOT) : "DEFAULT");
    }

    public String toggleForm(
            Player player,
            WeaponDefinition weapon,
            boolean updateItemModel,
            boolean notify
    ) {
        if (player == null || weapon == null) {
            return "DEFAULT";
        }
        String current = getForm(player.getUniqueId(), weapon);
        String next = weapon.nextForm(current);
        return setForm(player, weapon, next, updateItemModel, notify);
    }

    public String setForm(
            Player player,
            WeaponDefinition weapon,
            String targetForm,
            boolean updateItemModel,
            boolean notify
    ) {
        String normalized = targetForm == null || targetForm.isBlank()
                ? (weapon != null ? weapon.defaultForm() : "DEFAULT")
                : targetForm.trim().toUpperCase(Locale.ROOT);
        String varName = weapon != null ? weapon.formVariable() : "weapon_form";
        setFormRaw(player.getUniqueId(), varName, normalized);

        if (updateItemModel && weapon != null) {
            ItemStack held = player.getInventory().getItemInMainHand();
            boolean iaApplied = false;
            if (itemsAdderBridge.isAvailable()) {
                String iaId = weapon.getItemsAdderIdForForm(normalized);
                if (iaId != null && !iaId.isBlank()) {
                    iaApplied = itemsAdderBridge.applyVisualFromCustomStack(held, iaId);
                }
            }
            if (!iaApplied) {
                String modelKeyStr = weapon.getItemModelForForm(normalized);
                applyItemModel(held, modelKeyStr);
            }
        }
        if (notify && !usesShadowHud(weapon) && actionBarHudEnabled && (weapon == null || weapon.actionBarEnabled())) {
            NamedTextColor col = normalized.equals("RANGED") ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.AQUA;
            player.sendActionBar(Component.text()
                    .append(Component.text("✦ Form: ", NamedTextColor.GRAY))
                    .append(Component.text(normalized, col))
                    .build());
        }
        return normalized;
    }

    public void setFormRaw(UUID playerId, String varName, String form) {
        if (playerId == null || varName == null || varName.isBlank() || form == null || form.isBlank()) {
            return;
        }
        if (activeForms.remove(new FormKey(playerId, varName.toLowerCase(Locale.ROOT))) != null) {
            DragonRide ride = rides.get(playerId);
            if (ride != null && ride.variable.equalsIgnoreCase(varName)) stopRide(playerId);
            Flight flight = flights.get(playerId);
            if (flight != null && flight.variable().equalsIgnoreCase(varName)) endFlight(playerId);
        }
        variableStore.setEntity(playerId, varName, form.trim().toUpperCase(Locale.ROOT));
    }

    public String toggleFormRaw(UUID playerId, String varName, List<String> forms) {
        List<String> valid = (forms == null || forms.isEmpty()) ? List.of("MELEE", "RANGED") : forms.stream()
                .filter(f -> f != null && !f.isBlank())
                .map(f -> f.trim().toUpperCase(Locale.ROOT))
                .toList();
        String current = getForm(playerId, varName, valid.get(0));
        int idx = valid.indexOf(current);
        String next = valid.get(idx < 0 ? 0 : (idx + 1) % valid.size());
        setFormRaw(playerId, varName, next);
        return next;
    }

    boolean activatePassive(Player player, String skill) {
        var result = skillInvoker.invoke(player, skill, "passive-" + castSequence.incrementAndGet());
        return result != null && result.outcome() == WeaponCastResult.CastOutcome.ACCEPTED;
    }

    public boolean trigger(Player player, WeaponDefinition weapon, WeaponTriggerType trigger) {
        return triggerDetailed(player, weapon, trigger).accepted();
    }

    public WeaponCastResult.CastAttemptResult triggerDetailed(
            Player player,
            WeaponDefinition weapon,
            WeaponTriggerType trigger
    ) {
        long now = clockMillis.getAsLong();
        String castId = "cast-" + castSequence.incrementAndGet();
        UUID playerId = player != null ? player.getUniqueId() : null;
        String weaponId = weapon != null ? weapon.id() : "<none>";
        if (player == null || weapon == null || trigger == null) {
            return new WeaponCastResult.CastAttemptResult(
                    castId, playerId, weaponId, trigger, "DEFAULT", "",
                    WeaponCastResult.CastOutcome.MISSING_BINDING,
                    WeaponCastResult.CompletionState.NOT_STARTED,
                    "Missing player, weapon, or trigger", now
            );
        }
        String form = getForm(playerId, weapon);
        WeaponSkillBinding binding = weapon.getBinding(trigger);
        if (binding == null) {
            return recordAttempt(new WeaponCastResult.CastAttemptResult(
                    castId, playerId, weaponId, trigger, form, "",
                    WeaponCastResult.CastOutcome.MISSING_BINDING,
                    WeaponCastResult.CompletionState.NOT_STARTED,
                    "No binding for trigger " + trigger.name(), now
            ));
        }
        String skillName = binding.resolveSkill(form);
        if (skillName == null || skillName.isBlank()) {
            return recordAttempt(new WeaponCastResult.CastAttemptResult(
                    castId, playerId, weaponId, trigger, form, "",
                    WeaponCastResult.CastOutcome.MISSING_BINDING,
                    WeaponCastResult.CompletionState.NOT_STARTED,
                    "No skill bound for form " + form, now
            ));
        }

        double cooldown = weapon.noCooldown() ? 0.0 : binding.resolveCooldown(form);
        String group = binding.cooldownGroup(form);
        ReleaseKey releaseKey = new ReleaseKey(
                playerId,
                weaponId.toLowerCase(Locale.ROOT),
                trigger,
                group == null ? "" : group.toLowerCase(Locale.ROOT)
        );
        if (binding.hasEarlyRelease()) {
            ReleaseGrant grant = activeReleases.get(releaseKey);
            if (grant != null) {
                if (auraActiveChecker.test(playerId, grant.releaseAura())) {
                    if (grant.consumed().compareAndSet(false, true)) {
                        activeReleases.remove(releaseKey, grant);
                        if (skillTraceEngine != null) {
                            skillTraceEngine.beginCast(castId, playerId, player.getName(), weaponId, grant.releaseSkill());
                        }
                        DispatchResult releaseDispatch;
                        try {
                            releaseDispatch = skillInvoker.invoke(player, grant.releaseSkill(), castId);
                            if (releaseDispatch == null || releaseDispatch.outcome() == null) {
                                releaseDispatch = new DispatchResult(
                                        WeaponCastResult.CastOutcome.API_UNAVAILABLE, "Skill invoker returned null");
                            }
                        } catch (Exception ex) {
                            releaseDispatch = new DispatchResult(
                                    WeaponCastResult.CastOutcome.EXCEPTION_BEFORE_ACCEPT,
                                    ex.getClass().getSimpleName() + (ex.getMessage() != null ? ": " + ex.getMessage() : "")
                            );
                        }
                        String detail = "early-release from " + grant.castId()
                                + (releaseDispatch.detail() != null ? " (" + releaseDispatch.detail() + ")" : "");
                        if (skillTraceEngine != null) {
                            skillTraceEngine.recordStep(
                                    castId,
                                    "dispatch",
                                    releaseDispatch.outcome() == WeaponCastResult.CastOutcome.ACCEPTED
                                            ? dev.mythicexpansion.core.debug.SkillTraceEngine.StepStatus.OK
                                            : dev.mythicexpansion.core.debug.SkillTraceEngine.StepStatus.FAILED,
                                    detail
                            );
                        }
                        return recordAttempt(new WeaponCastResult.CastAttemptResult(
                                castId, playerId, weaponId, trigger, form, grant.releaseSkill(),
                                releaseDispatch.outcome(),
                                releaseDispatch.outcome() == WeaponCastResult.CastOutcome.ACCEPTED
                                        ? WeaponCastResult.CompletionState.UNKNOWN
                                        : WeaponCastResult.CompletionState.NOT_STARTED,
                                detail, now
                        ));
                    }
                    return recordAttempt(new WeaponCastResult.CastAttemptResult(
                            castId, playerId, weaponId, trigger, form, grant.releaseSkill(),
                            WeaponCastResult.CastOutcome.ON_COOLDOWN,
                            WeaponCastResult.CompletionState.NOT_STARTED,
                            "Early release already consumed for " + grant.castId(), now
                    ));
                } else {
                    activeReleases.remove(releaseKey, grant);
                }
            }
        }
        double rem = cooldown > 0 ? cooldownManager.getRemainingSeconds(playerId, weaponId, trigger, group) : 0;
        if (rem > 0) {
            if (actionBarHudEnabled && weapon.actionBarEnabled() && !usesShadowHud(weapon)) {
                player.sendActionBar(Component.text()
                        .append(Component.text("[" + form + "] ", NamedTextColor.DARK_PURPLE))
                        .append(Component.text(binding.displayName(form) + " ", NamedTextColor.GRAY))
                        .append(Component.text(String.format(Locale.ROOT, "%.1fs", rem), NamedTextColor.RED))
                        .build());
            }
            return recordAttempt(new WeaponCastResult.CastAttemptResult(
                    castId, playerId, weaponId, trigger, form, skillName,
                    WeaponCastResult.CastOutcome.ON_COOLDOWN,
                    WeaponCastResult.CompletionState.NOT_STARTED,
                    String.format(Locale.ROOT, "On cooldown (%.2fs remaining)", rem), now
            ));
        }

        if (skillTraceEngine != null) {
            skillTraceEngine.beginCast(castId, playerId, player.getName(), weaponId, skillName);
        }
        DispatchResult dispatch;
        try {
            dispatch = skillInvoker.invoke(player, skillName, castId);
            if (dispatch == null || dispatch.outcome() == null) {
                dispatch = new DispatchResult(WeaponCastResult.CastOutcome.API_UNAVAILABLE, "Skill invoker returned null");
            }
        } catch (Exception ex) {
            dispatch = new DispatchResult(
                    WeaponCastResult.CastOutcome.EXCEPTION_BEFORE_ACCEPT,
                    ex.getClass().getSimpleName() + (ex.getMessage() != null ? ": " + ex.getMessage() : "")
            );
        }

        if (dispatch.outcome() == WeaponCastResult.CastOutcome.ACCEPTED) {
            if (cooldown > 0.0) {
                cooldownManager.setCooldown(playerId, weaponId, trigger, group, cooldown);
            }
            if (binding.hasEarlyRelease()) {
                activeReleases.put(releaseKey, new ReleaseGrant(
                        castId, binding.releaseSkill(), binding.releaseAura(), new AtomicBoolean(false)));
            }
            if (skillTraceEngine != null) {
                skillTraceEngine.recordStep(castId, "dispatch",
                        dev.mythicexpansion.core.debug.SkillTraceEngine.StepStatus.OK,
                        dispatch.detail() != null ? dispatch.detail() : "accepted");
            }
            if (actionBarHudEnabled && weapon.actionBarEnabled() && !usesShadowHud(weapon)) {
                String after = getForm(playerId, weapon);
                NamedTextColor fCol = after.equals("RANGED") ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.AQUA;
                player.sendActionBar(Component.text()
                        .append(Component.text("[" + after + "] ", fCol))
                        .append(Component.text(binding.displayName(form), NamedTextColor.WHITE))
                        .build());
            }
            return recordAttempt(new WeaponCastResult.CastAttemptResult(
                    castId, playerId, weaponId, trigger, form, skillName,
                    WeaponCastResult.CastOutcome.ACCEPTED,
                    WeaponCastResult.CompletionState.UNKNOWN,
                    dispatch.detail() != null ? dispatch.detail() : "accepted", now
            ));
        }

        if (skillTraceEngine != null) {
            skillTraceEngine.recordStep(castId, "dispatch", dev.mythicexpansion.core.debug.SkillTraceEngine.StepStatus.FAILED,
                    dispatch.outcome().name());
        }
        logFailureRateLimited(weaponId, trigger, skillName, dispatch.outcome(), dispatch.detail(), now);
        return recordAttempt(new WeaponCastResult.CastAttemptResult(
                castId, playerId, weaponId, trigger, form, skillName,
                dispatch.outcome(),
                WeaponCastResult.CompletionState.NOT_STARTED,
                dispatch.detail() != null ? dispatch.detail() : dispatch.outcome().name(), now
        ));
    }

    public synchronized Optional<WeaponCastResult.CastAttemptResult> getLastCast(UUID playerId) {
        if (playerId == null) {
            return Optional.empty();
        }
        Deque<String> deque = playerCastOrder.get(playerId);
        if (deque == null || deque.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(castsById.get(deque.peekLast()));
    }

    public synchronized List<WeaponCastResult.CastAttemptResult> getRecentCasts(UUID playerId) {
        if (playerId == null) {
            return List.of();
        }
        Deque<String> deque = playerCastOrder.get(playerId);
        if (deque == null || deque.isEmpty()) {
            return List.of();
        }
        List<WeaponCastResult.CastAttemptResult> out = new ArrayList<>(deque.size());
        for (String id : deque) {
            WeaponCastResult.CastAttemptResult entry = castsById.get(id);
            if (entry != null) {
                out.add(entry);
            }
        }
        return List.copyOf(out);
    }

    public synchronized Optional<WeaponCastResult.CastAttemptResult> getCastById(String castId) {
        if (castId == null || castId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(castsById.get(castId));
    }

    public synchronized boolean recordCompletion(String castId) {
        if (castId == null || castId.isBlank()) {
            return false;
        }
        WeaponCastResult.CastAttemptResult existing = castsById.get(castId);
        if (existing == null || !existing.accepted()) {
            return false;
        }
        castsById.put(castId, existing.withCompletion(WeaponCastResult.CompletionState.COMPLETED, "completed"));
        return true;
    }

    public synchronized boolean recordLateFailure(String castId, String mechanic, String reason) {
        if (castId == null || castId.isBlank()) {
            return false;
        }
        WeaponCastResult.CastAttemptResult existing = castsById.get(castId);
        if (existing == null || !existing.accepted()) {
            return false;
        }
        String detail = "Late failure in " + (mechanic != null ? mechanic : "<unknown>")
                + ": " + (reason != null ? reason : "error");
        castsById.put(castId, existing.withCompletion(WeaponCastResult.CompletionState.FAILED_LATE, detail));
        logFailureRateLimited(existing.weaponId(), existing.trigger(), existing.skillName(),
                WeaponCastResult.CastOutcome.ACCEPTED, detail, clockMillis.getAsLong());
        return true;
    }

    public synchronized void clearPlayerDiagnostics(UUID playerId) {
        if (playerId == null) {
            return;
        }
        playerCastOrder.remove(playerId);
        // The global index can still contain older casts outside the player's last 32.
        castsById.values().removeIf(attempt -> playerId.equals(attempt.playerId()));
    }

    public synchronized void clearAllDiagnostics() {
        playerCastOrder.clear();
        castsById.clear();
        lastFailureLogMillis.clear();
    }

    private synchronized WeaponCastResult.CastAttemptResult recordAttempt(WeaponCastResult.CastAttemptResult attempt) {
        castsById.put(attempt.castId(), attempt);
        if (attempt.playerId() != null) {
            Deque<String> deque = playerCastOrder.computeIfAbsent(attempt.playerId(), k -> new ArrayDeque<>());
            deque.addLast(attempt.castId());
            while (deque.size() > MAX_RECENT_CASTS_PER_PLAYER) {
                deque.removeFirst();
            }
        }
        return attempt;
    }

    private void logFailureRateLimited(
            String weaponId,
            WeaponTriggerType trigger,
            String skillName,
            WeaponCastResult.CastOutcome outcome,
            String detail,
            long nowMillis
    ) {
        if (logger == null) {
            return;
        }
        String key = weaponId + "|" + (trigger != null ? trigger.name() : "NONE") + "|" + skillName;
        Long last = lastFailureLogMillis.get(key);
        if (last != null && nowMillis - last < failureLogIntervalMillis) {
            return;
        }
        lastFailureLogMillis.put(key, nowMillis);
        logger.warning("[WeaponSkillEngine] Cast issue weapon='" + weaponId + "' trigger=" + trigger
                + " skill='" + skillName + "' outcome=" + outcome + " detail=" + detail);
    }

    public void showHoldProgress(Player player, WeaponDefinition weapon, double progress) {
        if (!actionBarHudEnabled || !weapon.actionBarEnabled() || usesShadowHud(weapon)) {
            return;
        }
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, progress)) * 10.0);
        String bar = "█".repeat(filled) + "░".repeat(10 - filled);
        String current = getForm(player.getUniqueId(), weapon);
        var binding = weapon.getBinding(WeaponTriggerType.HOLD_SHIFT);
        String label = binding == null ? "" : binding.displayName(current);
        if (label == null || label.isBlank()) label = weapon.nextForm(current);
        player.sendActionBar(Component.text()
                .append(Component.text("Shift ", NamedTextColor.LIGHT_PURPLE))
                .append(Component.text("[" + bar + "] ", NamedTextColor.DARK_PURPLE))
                .append(Component.text("→ " + label, NamedTextColor.WHITE))
                .build());
    }

    /**
     * Gives a weapon by MythicExpansion ID. Priority:
     * 1. ItemsAdder CustomStack (when installed & configured)
     * 2. MythicMobs ItemExecutor template (when installed)
     * 3. Fallback Paper ItemStack with item_model + PDC tag so {@code /mx weapon give} always works.
     */
    public Optional<ItemStack> createWeaponStack(String weaponId) {
        Optional<WeaponDefinition> defOpt = registry.getById(weaponId);
        if (defOpt.isEmpty()) {
            return Optional.empty();
        }
        WeaponDefinition def = defOpt.get();
        ItemStack stack = null;

        // 1. Try ItemsAdder CustomStack first if available
        if (itemsAdderBridge.isAvailable()) {
            for (String iaId : def.itemsAdderIds()) {
                Optional<ItemStack> candidate = itemsAdderBridge.createItemStack(iaId);
                if (candidate.isPresent()) {
                    stack = candidate.get();
                    break;
                }
            }
            if (stack == null) {
                String defaultIa = def.getItemsAdderIdForForm(def.defaultForm());
                if (defaultIa != null) {
                    stack = itemsAdderBridge.createItemStack(defaultIa).orElse(null);
                }
            }
        }

        // 2. Try official MythicMobs ItemExecutor
        if (stack == null) {
            try {
                if (MythicBukkit.inst() != null && MythicBukkit.inst().getItemManager() != null) {
                    for (String mythicId : def.mythicItemIds()) {
                        ItemStack candidate = MythicBukkit.inst().getItemManager().getItemStack(mythicId);
                        if (candidate != null && !candidate.getType().isAir()) {
                            stack = candidate;
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 3. Clean Paper fallback ItemStack
        if (stack == null) {
            Material mat = Material.matchMaterial(def.fallbackMaterial());
            if (mat == null || !mat.isItem()) {
                mat = Material.NETHERITE_SWORD;
            }
            stack = new ItemStack(mat);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.displayName(LEGACY.deserialize(def.displayName()));
                meta.setUnbreakable(true);
                meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
                meta.lore(List.of(
                        Component.text("Hold Shift (1s): Switch Melee / Ranged Form", NamedTextColor.LIGHT_PURPLE),
                        Component.text("LMB / RMB / Double Shift / Shift+LMB / Shift+RMB", NamedTextColor.GRAY),
                        Component.text("MythicExpansion • BetterModel & ItemsAdder Ready", NamedTextColor.DARK_PURPLE)
                ));
                stack.setItemMeta(meta);
            }
        }

        // Tag with weapon_id PDC + default item_model for reliable detection and form swapping
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (registry.getWeaponIdKey() != null) {
                meta.getPersistentDataContainer().set(registry.getWeaponIdKey(), PersistentDataType.STRING, def.id());
            }
            if (!itemsAdderBridge.isAvailable() || !meta.hasCustomModelData()) {
                String defaultModel = def.getItemModelForForm(def.defaultForm());
                if (defaultModel != null && !defaultModel.isBlank()) {
                    NamespacedKey key = NamespacedKey.fromString(defaultModel);
                    if (key != null) {
                        meta.setItemModel(key);
                    }
                }
            }
            stack.setItemMeta(meta);
        }
        return Optional.of(stack);
    }

    public static void applyItemModel(ItemStack stack, String modelKeyStr) {
        if (stack == null || stack.getType().isAir() || modelKeyStr == null || modelKeyStr.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(modelKeyStr.trim());
        if (key == null) {
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setItemModel(key);
            stack.setItemMeta(meta);
        }
    }

    private static DispatchResult defaultInvokeMythicSkill(Player player, String skillName, String castId) {
        try {
            MythicBukkit mythic = MythicBukkit.inst();
            if (mythic == null || mythic.getSkillManager() == null) {
                return new DispatchResult(WeaponCastResult.CastOutcome.API_UNAVAILABLE, "MythicMobs SkillManager unavailable");
            }
            Optional<Skill> skillOpt = mythic.getSkillManager().getSkill(skillName);
            if (skillOpt.isEmpty()) {
                return new DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "Skill not found: " + skillName);
            }
            Skill skill = skillOpt.get();
            AbstractEntity absPlayer = BukkitAdapter.adapt(player);
            var caster = mythic.getSkillManager().getCaster(absPlayer);
            SkillMetadata meta = new SkillMetadataImpl(
                    SkillTriggers.API,
                    caster,
                    absPlayer,
                    absPlayer.getLocation(),
                    List.of(absPlayer),
                    List.of(absPlayer.getLocation()),
                    1.0f
            );
            meta.setMetadata(dev.mythicexpansion.core.debug.SkillTraceEngine.CAST_ID_METADATA_KEY, castId);
            if (!skill.isUsable(meta)) {
                return new DispatchResult(WeaponCastResult.CastOutcome.REJECTED_BY_API, "Skill conditions not met: " + skillName);
            }
            skill.execute(meta);
            return new DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "castId=" + castId + " accepted");
        } catch (Exception ex) {
            return new DispatchResult(
                    WeaponCastResult.CastOutcome.EXCEPTION_BEFORE_ACCEPT,
                    ex.getClass().getSimpleName() + (ex.getMessage() != null ? ": " + ex.getMessage() : "")
            );
        }
    }
}
