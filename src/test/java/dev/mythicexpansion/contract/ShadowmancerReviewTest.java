package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.debug.SkillTraceEngine;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.MxFormMechanic;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerListener;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAPIHelper;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static dev.mythicexpansion.modules.weapon.WeaponCastResult.CastOutcome.ACCEPTED;
import static dev.mythicexpansion.modules.weapon.WeaponCastResult.CastOutcome.ON_COOLDOWN;
import static dev.mythicexpansion.modules.weapon.WeaponTriggerType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Run via test, quickCheck or the focused shadowmancerReview task. */
@Tag("contract")
class ShadowmancerReviewTest {
    private static final Path PACK = Path.of("packs/shadowmancer");
    private static final String ORB = "OrbOfShadowmancer";
    private static final String NO_COOL = "OrbOfShadowmancer_NoCool";
    private static final String CAST = "Shadowmancer_ShadowTeleport_Cast";
    private static final String MOUNT = "Shadowmancer_ShadowDragon_Mount";
    private static final String BREATH = "Shadowmancer_DragonFireBreath";
    private static final String EXPIRE = "Shadowmancer_ShadowTeleport_Expire";

    private final AtomicLong clock = new AtomicLong(10_000);
    private final WeaponCooldownManager cooldowns = new WeaponCooldownManager(clock::get);
    private final WeaponRegistry weapons = new WeaponRegistry(null, null);
    private final WeaponRegistry inventory = mock(WeaponRegistry.class);
    private final WeaponSkillEngine engine = new WeaponSkillEngine(weapons, cooldowns, new VariableStore(), false);
    private final WeaponTriggerListener listener = new WeaponTriggerListener(null, inventory, cooldowns, engine);
    private final UUID id = UUID.randomUUID();
    private final Player player = mock(Player.class);
    private final PlayerInventory hotbar = mock(PlayerInventory.class);
    private final ItemStack mainHand = mock(ItemStack.class);
    private final AbstractEntity target = mock(AbstractEntity.class);
    private final List<String> calls = new ArrayList<>();
    private final YamlConfiguration skills = new YamlConfiguration();
    private WeaponDefinition held;

    @BeforeEach void load() throws Exception {
        assertEquals(3, weapons.loadFromFile(PACK.resolve("MythicExpansion/weapons/shadowmancer.yml"), 350, 18));
        assertEquals(2, weapons.loadFromFile(Path.of("packs/amethyst-spear/MythicExpansion/weapons/amethyst_spear.yml"), 350, 20));
        skills.load(PACK.resolve("MythicMobs/Skills/ShadowmancerSkills.yml").toFile());
        held = weapons.getById(ORB).orElseThrow();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getInventory()).thenReturn(hotbar);
        when(hotbar.getItemInMainHand()).thenReturn(mainHand);
        when(target.getBukkitEntity()).thenReturn(player);
        when(target.getUniqueId()).thenReturn(id);
        when(inventory.resolveItem(mainHand)).thenAnswer(inv -> Optional.of(held));
        engine.setClockMillis(clock::get);
        engine.setSkillInvoker((p, skill, castId) -> {
            calls.add(skill);
            return new WeaponSkillEngine.DispatchResult(ACCEPTED, "accepted by test adapter");
        });
    }

    // Replay just the fixture's flat mxForm line. MythicMobs scheduling, PINs, visuals
    // and conditions are outside this JVM test and require the documented Paper run.
    private void applyForm(String skill) {
        applyForm(skill, "current-cast");
    }

    private void applyForm(String skill, String castId) {
        var lines = skills.getStringList(skill + ".Skills").stream()
                .filter(s -> s.startsWith("mxForm{")).toList();
        assertEquals(1, lines.size(), "Expected one mxForm in " + skill);
        String line = lines.getFirst();
        var fields = new HashMap<String, String>();
        for (String field : line.substring("mxForm{".length(), line.indexOf('}')).split(";")) {
            String[] pair = field.split("=", 2);
            fields.put(pair[0].trim(), pair[1].trim().replaceAll("^\"|\"$", ""));
        }
        var config = mock(MythicLineConfig.class);
        when(config.getString(any(String[].class), anyString())).thenAnswer(inv -> {
            for (String key : (String[]) inv.getArgument(0)) {
                if (fields.containsKey(key)) return fields.get(key);
            }
            return inv.getArgument(1);
        });
        // Exercise cast ownership while leaving HUD and item updates to Paper.
        when(config.getBoolean(any(String[].class), anyBoolean())).thenAnswer(inv ->
                "trackCast".equals(((String[]) inv.getArgument(0))[0]) && Boolean.parseBoolean(fields.get("trackCast")));
        when(config.getInteger(any(String[].class), anyInt())).thenAnswer(inv ->
                Integer.parseInt(fields.getOrDefault(((String[]) inv.getArgument(0))[0], "0")));
        var data = mock(SkillMetadata.class);
        when(data.getMetadata(String.class, SkillTraceEngine.CAST_ID_METADATA_KEY)).thenReturn(Optional.of(castId));
        assertEquals(SkillResult.SUCCESS, new MxFormMechanic(inventory, engine, config).castAtEntity(data, target));
    }

    private void dispatch(WeaponTriggerType trigger, String expected) {
        int count = calls.size();
        var result = engine.triggerDetailed(player, held, trigger);
        assertEquals(expected, result.skillName(), result::toString);
        assertEquals(ACCEPTED, result.outcome(), result::toString);
        assertEquals(List.of(expected), calls.subList(count, calls.size()), "Exactly one dispatch");
    }

    @ParameterizedTest(name = "{0} {1} {2}")
    @CsvSource({
        "A1, OrbOfShadowmancer,        RIGHT_CLICK,      MARKED, ShadowTeleport_Recall, 5000",
        "A2, ShinyOrbOfShadowmancer,   RIGHT_CLICK,      MARKED, ShadowTeleport_Recall, 4500",
        "A3, OrbOfShadowmancer,        SHIFT_LEFT_CLICK, DRAGON, ShadowDragon_Dismount, 24000",
        "A4, ShinyOrbOfShadowmancer,   SHIFT_LEFT_CLICK, DRAGON, ShadowDragon_Dismount, 21000",
        "A5, OrbOfShadowmancer_NoCool, RIGHT_CLICK,      MARKED, ShadowTeleport_Recall, 0",
        "A6, OrbOfShadowmancer_NoCool, SHIFT_LEFT_CLICK, DRAGON, ShadowDragon_Dismount, 0"
    })
    void recastAtTwoSeconds(String scenario, String weaponId, WeaponTriggerType trigger,
                            String nextForm, String second, long openerMillis) {
        held = weapons.getById(weaponId).orElseThrow();
        String first = trigger == RIGHT_CLICK ? CAST : MOUNT;
        assertEquals("NORMAL", engine.getForm(id, held), scenario);
        dispatch(trigger, first);
        applyForm(first);
        assertEquals(nextForm, engine.getForm(id, held));
        clock.addAndGet(2_000);
        dispatch(trigger, "Shadowmancer_" + second);
        applyForm(trigger == RIGHT_CLICK ? "Shadowmancer_ShadowTeleport_Return" : "Shadowmancer_ShadowDragon_Dismount");
        assertEquals("NORMAL", engine.getForm(id, held));
        if (openerMillis > 0) {
            // An early return must not erase the original cooldown or restart its clock.
            clock.addAndGet(openerMillis - 2_001);
            assertEquals(ON_COOLDOWN, engine.triggerDetailed(player, held, trigger).outcome());
            assertEquals(2, calls.size());
            clock.incrementAndGet();
            dispatch(trigger, first);
        }
    }

    @Test void B1_expiringMarkMustNotOverwriteNewWeaponForm() {
        var orb = held;
        dispatch(RIGHT_CLICK, CAST);
        applyForm(CAST);
        assertEquals("MARKED", engine.getForm(id, orb));
        held = weapons.getById("AmethystSpear").orElseThrow();
        engine.setForm(player, held, "RANGED", false, false);
        clock.addAndGet(expiryTick() * 50);
        applyForm(EXPIRE);
        assertAll(
                () -> assertEquals("RANGED", engine.getForm(id, held), "amethyst_form"),
                () -> assertEquals("NORMAL", engine.getForm(id, orb), "shadowmancer_form"));
    }

    // Keep the test clock tied to the pack instead of silently replaying a stale deadline.
    private long expiryTick() {
        long ticks = 0;
        for (String line : skills.getStringList(CAST + ".Skills")) {
            if (line.startsWith("delay ")) ticks += Long.parseLong(line.substring(6).trim());
            if (line.startsWith("mxSkill{skill=" + EXPIRE + ";")) return ticks;
        }
        return fail("Cannot find the delayed mark expiry in " + CAST);
    }

    @ParameterizedTest(name = "B3 mark before dragon = {0}")
    @CsvSource({"true", "false"})
    void dragonBreathSurvivesMarkDeadline(boolean markFirst) {
        held = weapons.getById(NO_COOL).orElseThrow();
        if (markFirst) {
            dispatch(RIGHT_CLICK, CAST);
            applyForm(CAST);
            assertEquals("MARKED", engine.getForm(id, held));
        }
        long deadline = clock.get() + expiryTick() * 50;
        clock.addAndGet(1_000);
        dispatch(SHIFT_LEFT_CLICK, MOUNT);
        applyForm(MOUNT);
        assertEquals("DRAGON", engine.getForm(id, held));
        clock.set(deadline - 50);
        dispatch(RIGHT_CLICK, BREATH); // tick 99
        clock.addAndGet(50);
        if (markFirst) applyForm(EXPIRE);
        clock.addAndGet(50);
        dispatch(RIGHT_CLICK, BREATH); // tick 101, well before the dragon ends
    }

    @Test void ordinaryMarkStillExpires() {
        dispatch(RIGHT_CLICK, CAST);
        applyForm(CAST);
        assertEquals("MARKED", engine.getForm(id, held));
        clock.addAndGet(expiryTick() * 50);
        applyForm(EXPIRE);
        assertEquals("NORMAL", engine.getForm(id, held));
        dispatch(RIGHT_CLICK, CAST);
    }

    private void sneak(boolean down) {
        var event = mock(PlayerToggleSneakEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.isSneaking()).thenReturn(down);
        listener.onToggleSneak(event);
    }

    private void switchSlot(int previous, int next, WeaponDefinition nextWeapon) {
        ItemStack nextItem = mock(ItemStack.class);
        when(hotbar.getItem(next)).thenReturn(nextItem);
        when(inventory.resolveItem(nextItem)).thenReturn(Optional.of(nextWeapon));
        listener.onItemHeld(new PlayerItemHeldEvent(player, previous, next));
        held = nextWeapon;
    }

    @ParameterizedTest(name = "C1 {0}")
    @CsvSource({"sameSlot", "newSlot", "roundTrip"})
    void doubleShiftDoesNotCrossWeapons(String scenario) {
        var orb = held;
        var spear = weapons.getById("AmethystSpear").orElseThrow();
        if (!scenario.equals("roundTrip")) held = spear;
        assertNotNull(held.getBinding(DOUBLE_SHIFT));
        sneak(true);
        sneak(false);
        clock.addAndGet(200);
        switch (scenario) {
            case "sameSlot" -> held = orb;
            case "newSlot" -> switchSlot(0, 1, orb);
            case "roundTrip" -> {
                switchSlot(0, 1, spear);
                switchSlot(1, 0, orb);
            }
            default -> fail(scenario);
        }
        sneak(true);
        assertTrue(calls.isEmpty(), () -> "Spurious dispatch: " + calls);
        sneak(false);
        clock.addAndGet(100);
        sneak(true);
        assertEquals(List.of("Shadowmancer_ShadowKnight"), calls);
    }

    @ParameterizedTest
    @CsvSource({"349,true", "350,true", "351,false"})
    void doubleShiftWindow(long millis, boolean shouldFire) {
        sneak(true);
        sneak(false);
        clock.addAndGet(millis);
        sneak(true);
        assertEquals(shouldFire ? List.of("Shadowmancer_ShadowKnight") : List.of(), calls);
    }

    @Test void D1_defaultDispatchLinksSynchronousStepToRootCast() {
        var trace = new SkillTraceEngine(clock::get, 8, 8, 5_000);
        trace.setTracingEnabled(id, true);
        engine.setSkillTraceEngine(trace);
        engine.setSkillInvoker(null); // Exercise the production BukkitAPIHelper adapter.
        var metadata = mock(SkillMetadata.class);
        var values = new HashMap<String, Object>();
        doAnswer(inv -> {
            values.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(metadata).setMetadata(anyString(), any());
        when(metadata.getMetadata(String.class, SkillTraceEngine.CAST_ID_METADATA_KEY))
                .thenAnswer(inv -> Optional.ofNullable(values.get(SkillTraceEngine.CAST_ID_METADATA_KEY)));
        var api = mock(BukkitAPIHelper.class, inv -> {
            if (!inv.getMethod().getName().equals("castSkill")) return RETURNS_DEFAULTS.answer(inv);
            for (Object arg : inv.getArguments()) {
                if (arg instanceof Consumer<?> hook) {
                    @SuppressWarnings("unchecked")
                    var initializer = (Consumer<SkillMetadata>) hook;
                    initializer.accept(metadata);
                }
            }
            trace.recordStepForMetadata(metadata, "mxSkill:child", SkillTraceEngine.StepStatus.OK, "sync");
            return true;
        });
        var mythic = mock(MythicBukkit.class);
        when(mythic.getAPIHelper()).thenReturn(api);
        try (var scope = mockStatic(MythicBukkit.class)) {
            scope.when(MythicBukkit::inst).thenReturn(mythic);
            var result = engine.triggerDetailed(player, held, RIGHT_CLICK);
            assertTrue(result.accepted(), result::toString);
            var steps = trace.getTraceById(result.castId()).orElseThrow().steps();
            assertTrue(steps.stream().anyMatch(s -> s.mechanic().equals("mxSkill:child")), steps::toString);
        }
    }

    @Test void D2_quitClearsPlayerDiagnosticsThroughListener() {
        held = weapons.getById(NO_COOL).orElseThrow();
        dispatch(RIGHT_CLICK, CAST);
        var first = engine.getLastCast(id).orElseThrow();
        for (int i = 0; i < WeaponSkillEngine.MAX_RECENT_CASTS_PER_PLAYER; i++) {
            dispatch(RIGHT_CLICK, CAST);
        }
        var last = engine.getLastCast(id).orElseThrow();
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        listener.onQuit(quit);
        assertAll(() -> assertTrue(engine.getRecentCasts(id).isEmpty(), "Per-player history after quit"),
                () -> assertTrue(engine.getCastById(first.castId()).isEmpty(), "Old ID beyond per-player limit"),
                () -> assertTrue(engine.getCastById(last.castId()).isEmpty(), "Latest ID after quit"));
    }

    @Test void recastingTheSameFormInvalidatesTheFirstDeadline() {
        applyForm(CAST, "first");
        assertTrue(engine.ownsForm(id, held.formVariable(), "first"));
        applyForm(CAST, "second");
        assertFalse(engine.ownsForm(id, held.formVariable(), "first"));
        assertTrue(engine.ownsForm(id, held.formVariable(), "second"));
        assertFalse(engine.ownsForm(UUID.randomUUID(), held.formVariable(), "second"));
        listener.stopHoldTask();
        assertFalse(engine.ownsForm(id, held.formVariable(), "second"));
        assertEquals("NORMAL", engine.getForm(id, held));
    }

    @Test void holdDoesNotFireAfterShiftClick() {
        sneak(true);
        assertNotNull(cooldowns.getHoldState(id));
        var event = mock(org.bukkit.event.player.PlayerInteractEvent.class);
        when(event.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.HAND);
        when(event.getPlayer()).thenReturn(player);
        when(player.isSneaking()).thenReturn(true);
        when(event.getAction()).thenReturn(org.bukkit.event.block.Action.RIGHT_CLICK_AIR);
        listener.onInteract(event);
        assertNull(cooldowns.getHoldState(id));
        assertEquals(List.of("Shadowmancer_ShadowArcher"), calls);
    }

    @Test void delayedBukkitEffectsStayOnServerThread() {
        var sound = new dev.mythicexpansion.modules.skill.MxCommonMechanics.MxSoundMechanic(
                null, mock(MythicLineConfig.class));
        assertEquals(io.lumine.mythic.api.skills.ThreadSafetyLevel.SYNC_ONLY, sound.getThreadSafetyLevel());
    }

    @Test void spiritContactUsesTheMonsterThatWasActuallyTouched() {
        var orbit = skills.getStringList("Shadowmancer_DarkMonarchPassive.Skills").getFirst();
        assertTrue(orbit.contains("hitAsTrigger=true"));
        assertTrue(orbit.contains("hitConditions=isMonster"));
        assertTrue(orbit.contains("onHitSkill=Shadowmancer_SpiritFear"));
        var fear = skills.getStringList("Shadowmancer_SpiritFear.Skills");
        assertTrue(fear.stream().allMatch(line -> line.endsWith(" @trigger")));
        assertTrue(fear.stream().anyMatch(line -> line.startsWith("mxVfx{") && line.contains("follow=true")));
        assertTrue(fear.stream().anyMatch(line -> line.startsWith("mxVelocity{") && line.contains("mode=AWAY")));
    }

    @Test void packUsesFiveDistinctSimultaneousOriginsAndThreeTimedShots() {
        var blades = skills.getStringList("Shadowmancer_BladesOfShadow.Skills");
        assertEquals(5, blades.size());
        assertEquals(5, blades.stream().distinct().count());
        assertTrue(blades.stream().allMatch(s -> s.startsWith("mxSkill{skill=Shadowmancer_ShadowBladeStrike;origin=caster;horizontal=true;")));
        var volley = skills.getStringList("Shadowmancer_ShadowArcher.Skills");
        assertEquals(3, volley.stream().filter(s -> s.startsWith("mxSkill{skill=Shadowmancer_ShadowArcherShot}")).count());
        assertEquals(3, volley.stream().filter("delay 6"::equals).count());
        assertEquals("dark_monarch", weapons.passive(held).id());
        assertEquals("Recall", held.getBinding(RIGHT_CLICK).displayName("MARKED"));
        assertEquals("Dragon Fire Breath", held.getBinding(RIGHT_CLICK).displayName("DRAGON"));
        assertEquals("Mounted", held.getBinding(HOLD_SHIFT).displayName("DRAGON"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void legacyFlightWithoutMountPreservesExistingRights(boolean allowed) {
        skills.set(MOUNT + ".Skills", skills.getStringList(MOUNT + ".Skills").stream()
                .map(line -> line.replace("mountModel=shadow_dragon_fx;", "")).toList());
        var scheduler = mock(dev.mythicexpansion.core.scheduler.SchedulerAdapter.class);
        var plugin = mock(org.bukkit.plugin.Plugin.class);
        var task = mock(dev.mythicexpansion.core.scheduler.SchedulerAdapter.CancellableTask.class);
        when(scheduler.runAtEntityDelayed(eq(plugin), eq(player), any(Runnable.class), eq(244L))).thenReturn(task);
        engine.configureFlight(plugin, scheduler);
        when(player.getAllowFlight()).thenReturn(allowed);
        when(player.isOnGround()).thenReturn(true);
        applyForm(MOUNT);
        verify(player).setFlying(true);
        applyForm("Shadowmancer_ShadowDragon_Dismount");
        verify(task).cancel();
        verify(player).setFlying(false);
        verify(player, times(allowed ? 0 : 1)).setAllowFlight(false);
    }

    @Test void activePackPassesValidationAndQuotedFieldsAreExecutable() {
        var math = dev.mythicexpansion.modules.math.ExpressionEngine.defaultEngine();
        var variables = new dev.mythicexpansion.modules.variable.VariableResolver(math, new VariableStore(), null);
        var validator = new dev.mythicexpansion.modules.converter.PackValidatorEngine(math,
                new dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator(variables));
        var report = validator.validateDirectory(PACK);
        assertFalse(report.hasErrors(), () -> report.errors().toString());
        assertTrue(report.discoveredSkills().contains("Shadowmancer_KnightCombo"));
        assertEquals(13.9, variables.resolveDouble("\"13 + 1 * 0.9\"",
                dev.mythicexpansion.modules.variable.VariableContext.empty(), 0), 1e-6);
        var conditions = dev.mythicexpansion.modules.targeter.ConditionExpressionParser.parse("\"isLiving AND !isCaster\"");
        assertTrue(conditions.evaluate(false, a -> a.atom().equalsIgnoreCase("isLiving")));
        assertFalse(conditions.evaluate(true, a -> true));
    }

    @Test void archerAndEmptyWavesCannotTargetTheCaster() {
        String shot = String.join(" ", skills.getStringList("Shadowmancer_ShadowArcherShot.Skills"));
        assertTrue(shot.contains("useEyeDirection=true"));
        assertTrue(shot.contains("model=shadow_arrow_fx"));
        assertFalse(shot.contains("startYOffset=1.3"));
        var cfg = mock(MythicLineConfig.class);
        when(cfg.getBoolean(any(String[].class), anyBoolean())).thenAnswer(inv ->
                "excludeCaster".equals(((String[]) inv.getArgument(0))[0]));
        var data = mock(SkillMetadata.class, RETURNS_DEEP_STUBS);
        when(data.getCaster().getEntity()).thenReturn(target);
        assertEquals(SkillResult.INVALID_TARGET, new dev.mythicexpansion.modules.skill.MxCommonMechanics
                .MxVelocityMechanic(null, cfg).cast(data));
        assertEquals(SkillResult.INVALID_TARGET, new dev.mythicexpansion.modules.skill.MxCommonMechanics
                .MxPotionMechanic(null, cfg).cast(data));
        verify(player, never()).setVelocity(any());
    }

    @Test void dragonUsesAPassengerAndConeInsteadOfPlayerFlightAndRay() {
        String mount = String.join(" ", skills.getStringList(MOUNT + ".Skills"));
        assertTrue(mount.contains("mountModel=shadow_dragon_fx"));
        assertFalse(mount.contains("mxDash"));
        applyForm(MOUNT);
        verify(player, never()).setAllowFlight(anyBoolean());
        verify(player, never()).setFlying(anyBoolean());
        String breath = String.join(" ", skills.getStringList(BREATH + ".Skills"));
        assertTrue(breath.contains("mxDragonBreath{range=16;angle=54;"));
        assertFalse(breath.contains("mxRaytrace"));
    }
}
