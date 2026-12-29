package dev.mythicexpansion.contract;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.debug.SkillTraceEngine;
import dev.mythicexpansion.modules.gui.GuiManager;
import dev.mythicexpansion.modules.gui.MxCommand;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCastResult;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillBinding;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.skills.SkillMetadata;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone34SkillDebugContractTest {

    private static WeaponDefinition orbWeapon() {
        var leftBinding = new WeaponSkillBinding(
                "Shadowmancer_ShadowBurst",
                Map.of("NORMAL", "Shadowmancer_ShadowBurst"),
                0.0,
                Map.of("NORMAL", 0.0),
                "Shadow Burst",
                true
        );
        return new WeaponDefinition(
                "OrbOfShadowmancer",
                Set.of("OrbOfShadowmancer"),
                Set.of(),
                "Orb",
                "ECHO_SHARD",
                "NORMAL",
                List.of("NORMAL"),
                "shadowmancer_form",
                Map.of(),
                Map.of(),
                350L,
                18,
                true,
                false,
                Map.of(WeaponTriggerType.LEFT_CLICK, leftBinding)
        );
    }

    @Test
    void skillTraceEngineTracksFirstFailureCapsHistoryExpiresAndNotifiesLateFailure() {
        AtomicLong clock = new AtomicLong(1_000L);
        SkillTraceEngine trace = new SkillTraceEngine(clock::get, 3, 4, 5_000L);
        UUID p1 = UUID.randomUUID();

        assertFalse(trace.isTracingEnabled(p1));
        trace.setTracingEnabled(p1, true);
        assertTrue(trace.isTracingEnabled(p1));
        trace.setTracingEnabled(p1, false);
        assertFalse(trace.isTracingEnabled(p1));

        List<String> lateAlerts = new ArrayList<>();
        trace.setLateFailureListener((castId, mech, detail) -> lateAlerts.add(castId + ":" + mech + ":" + detail));

        trace.beginCast("cast-1", p1, "Alice", "Orb", "ShadowBurst");
        assertEquals("cast-1", trace.getActiveCastId(p1).orElseThrow());
        trace.recordStep("cast-1", "mxSound", SkillTraceEngine.StepStatus.OK, "sound played");
        trace.recordStep("cast-1", "mxPotion", SkillTraceEngine.StepStatus.FAILED, "async effect add");
        trace.recordStep("cast-1", "mxDamage", SkillTraceEngine.StepStatus.FAILED, "secondary error");
        trace.recordStep("cast-1", "step4", SkillTraceEngine.StepStatus.OK, "ok");
        trace.recordStep("cast-1", "step5", SkillTraceEngine.StepStatus.OK, "should be capped");

        var t1 = trace.getTraceById("cast-1").orElseThrow();
        assertEquals(4, t1.steps().size(), "Steps must be capped at maxStepsPerTrace");
        assertEquals("mxPotion", t1.firstFailure().orElseThrow().mechanic());
        assertEquals(2, lateAlerts.size());
        assertTrue(lateAlerts.get(0).startsWith("cast-1:mxPotion:"));

        // TTL boundary: alive at t=5999, expired at t=6000.
        clock.set(5_999L);
        assertTrue(trace.getTraceById("cast-1").isPresent());
        clock.set(6_000L);
        assertTrue(trace.getTraceById("cast-1").isEmpty());
        assertTrue(trace.getLastTrace(p1).isEmpty());

        // Bounded per-player trace cap (max 3).
        for (int i = 1; i <= 5; i++) {
            clock.addAndGet(10L);
            trace.beginCast("c-" + i, p1, "Alice", "Orb", "Skill" + i);
        }
        assertEquals(3, trace.getRecentTraces(p1).size());
        assertTrue(trace.getTraceById("c-1").isEmpty());
        assertTrue(trace.getTraceById("c-2").isEmpty());
        assertTrue(trace.getTraceById("c-5").isPresent());

        // Formatting sanity
        String summary = trace.formatSummary(trace.getLastTrace(p1).orElseThrow());
        assertTrue(summary.contains("c-5"));
        assertTrue(summary.contains("Skill5"));
    }

    @Test
    void castIdPropagatesAcrossChildSkillMetadataAndWeaponLateFailure() {
        AtomicLong clock = new AtomicLong(2_000L);
        SkillTraceEngine trace = new SkillTraceEngine(clock::get, 10, 16, 60_000L);
        WeaponSkillEngine weaponEngine = new WeaponSkillEngine(
                new WeaponRegistry(null, null), new WeaponCooldownManager(clock::get), new VariableStore(), false);
        weaponEngine.setClockMillis(clock::get);
        weaponEngine.setSkillTraceEngine(trace);
        weaponEngine.setSkillInvoker((p, skill, castId) ->
                new WeaponSkillEngine.DispatchResult(WeaponCastResult.CastOutcome.ACCEPTED, "ok"));
        trace.setLateFailureListener(weaponEngine::recordLateFailure);

        Player player = mock(Player.class);
        UUID pid = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(pid);
        when(player.getName()).thenReturn("Bob");

        var res = weaponEngine.triggerDetailed(player, orbWeapon(), WeaponTriggerType.LEFT_CLICK);
        assertTrue(res.accepted());

        // Simulate SkillMetadata carrying castId across a child skill clone.
        SkillMetadata parent = mock(SkillMetadata.class);
        Map<String, Object> parentStore = new HashMap<>();
        parentStore.put(SkillTraceEngine.CAST_ID_METADATA_KEY, res.castId());
        when(parent.getMetadata(any(Class.class), anyString())).thenAnswer(inv -> {
            Class<?> type = inv.getArgument(0);
            Object v = parentStore.get(inv.getArgument(1));
            return (v != null && type.isInstance(v)) ? Optional.of(v) : Optional.empty();
        });
        SkillMetadata child = mock(SkillMetadata.class);
        Map<String, Object> childStore = new HashMap<>();
        when(child.getParameters()).thenReturn(new HashMap<>());
        doAnswer(inv -> { childStore.put(inv.getArgument(0), inv.getArgument(1)); return null; })
                .when(child).setMetadata(anyString(), any());
        when(child.getMetadata(any(Class.class), anyString())).thenAnswer(inv -> {
            Class<?> type = inv.getArgument(0);
            Object v = childStore.get(inv.getArgument(1));
            return (v != null && type.isInstance(v)) ? Optional.of(v) : Optional.empty();
        });
        when(parent.deepClone()).thenReturn(child);

        var paramService = new MetaSkillParameterService(
                new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null));
        paramService.setSkillTraceEngine(trace);
        SkillMetadata prepared = paramService.prepareChildMetadata(parent, null, null, Map.of(), true, null);
        assertEquals(res.castId(), childStore.get(SkillTraceEngine.CAST_ID_METADATA_KEY));

        trace.recordStepForMetadata(prepared, "mxPotion", SkillTraceEngine.StepStatus.FAILED, "Async error");
        var castState = weaponEngine.getCastById(res.castId()).orElseThrow();
        assertEquals(WeaponCastResult.CompletionState.FAILED_LATE, castState.completionState());
        assertTrue(castState.detail().contains("mxPotion"));
    }

    @Test
    void debugLastAndTraceCommandsAreAdminOnlyAndSupportToggleAndTabComplete() {
        AtomicLong clock = new AtomicLong(10_000L);
        SkillTraceEngine trace = new SkillTraceEngine(clock::get, 10, 16, 60_000L);
        UUID targetId = UUID.randomUUID();
        Player target = mock(Player.class);
        when(target.getUniqueId()).thenReturn(targetId);
        when(target.getName()).thenReturn("Hero");

        trace.beginCast("cast-77", targetId, "Hero", "OrbOfShadowmancer", "Shadowmancer_ShadowBurst");
        trace.recordStep("cast-77", "mxSound", SkillTraceEngine.StepStatus.OK, "played");
        trace.recordStep("cast-77", "mxPotion", SkillTraceEngine.StepStatus.FAILED, "async add");

        MythicExpansionPlugin plugin = mock(MythicExpansionPlugin.class);
        when(plugin.getSkillTraceEngine()).thenReturn(trace);
        MxCommand cmd = new MxCommand(plugin, mock(GuiManager.class));
        Command bukkitCmd = mock(Command.class);

        // Non-admin with mythicexpansion.debug is DENIED.
        List<String> nonAdminMsgs = new ArrayList<>();
        CommandSender nonAdmin = mock(CommandSender.class);
        when(nonAdmin.hasPermission("mythicexpansion.debug")).thenReturn(true);
        when(nonAdmin.hasPermission("mythicexpansion.admin")).thenReturn(false);
        doAnswer(inv -> {
            nonAdminMsgs.add(PlainTextComponentSerializer.plainText().serialize(inv.getArgument(0, Component.class)));
            return null;
        }).when(nonAdmin).sendMessage(any(Component.class));

        cmd.onCommand(nonAdmin, bukkitCmd, "mx", new String[]{"debug", "last", "Hero"});
        cmd.onCommand(nonAdmin, bukkitCmd, "mx", new String[]{"debug", "trace", "cast-77"});
        assertEquals(2, nonAdminMsgs.size());
        assertTrue(nonAdminMsgs.stream().allMatch(m -> m.toLowerCase(java.util.Locale.ROOT).contains("admin")));
        assertTrue(nonAdminMsgs.stream().noneMatch(m -> m.contains("cast-77") || m.contains("mxPotion")));

        // Admin can inspect last, trace, and toggle trace on/off.
        List<String> adminMsgs = new ArrayList<>();
        CommandSender admin = mock(CommandSender.class);
        when(admin.hasPermission("mythicexpansion.debug")).thenReturn(true);
        when(admin.hasPermission("mythicexpansion.admin")).thenReturn(true);
        doAnswer(inv -> {
            adminMsgs.add(PlainTextComponentSerializer.plainText().serialize(inv.getArgument(0, Component.class)));
            return null;
        }).when(admin).sendMessage(any(Component.class));

        try (var bukkitStatic = mockStatic(Bukkit.class)) {
            bukkitStatic.when(() -> Bukkit.getPlayerExact("Hero")).thenReturn(target);

            cmd.onCommand(admin, bukkitCmd, "mx", new String[]{"debug", "last", "Hero"});
            assertTrue(adminMsgs.stream().anyMatch(m -> m.contains("cast-77") && m.contains("mxPotion")));

            adminMsgs.clear();
            cmd.onCommand(admin, bukkitCmd, "mx", new String[]{"debug", "trace", "cast-77"});
            assertTrue(adminMsgs.stream().anyMatch(m -> m.contains("mxSound")));
            assertTrue(adminMsgs.stream().anyMatch(m -> m.contains("mxPotion") && m.contains("FIRST FAILURE")));

            cmd.onCommand(admin, bukkitCmd, "mx", new String[]{"debug", "trace", "on", "Hero"});
            assertTrue(trace.isTracingEnabled(targetId));
            cmd.onCommand(admin, bukkitCmd, "mx", new String[]{"debug", "trace", "off", "Hero"});
            assertFalse(trace.isTracingEnabled(targetId));
        }

        List<String> completions = cmd.onTabComplete(admin, bukkitCmd, "mx", new String[]{"debug", ""});
        assertTrue(completions.contains("last"));
        assertTrue(completions.contains("trace"));
    }
}
