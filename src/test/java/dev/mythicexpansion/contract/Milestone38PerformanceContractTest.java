package dev.mythicexpansion.contract;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.perf.EngineProfiler;
import dev.mythicexpansion.modules.gui.GuiManager;
import dev.mythicexpansion.modules.gui.MxCommand;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone38PerformanceContractTest {

    @Test
    void recordsPerSkillTimingTargetsMsptAndActiveResourceCounts() {
        EngineProfiler profiler = new EngineProfiler();
        for (int i = 1; i <= 20; i++) {
            profiler.recordSkillExecution("ShadowBurst", i * 2_000L, 3L);
            profiler.recordTickDurationNanos(i * 1_000_000L);
        }
        profiler.setResourceSnapshotSupplier(() -> new EngineProfiler.ResourceSnapshot(4, 2, 7, 3, 1));

        EngineProfiler.EngineMetrics skill = profiler.snapshotSkill("ShadowBurst");
        assertEquals(20L, skill.totalSamples());
        assertEquals(20.0, skill.p50Micros(), 1e-6);
        assertEquals(38.0, skill.p95Micros(), 1e-6);
        assertEquals(40.0, skill.p99Micros(), 1e-6);
        assertEquals(40.0, skill.maxMicros(), 1e-6);
        assertEquals(60L, skill.targetsScanned());

        EngineProfiler.MsptSnapshot mspt = profiler.snapshotMspt();
        assertEquals(20L, mspt.samples());
        assertEquals(10.5, mspt.avgMspt(), 1e-6);
        assertEquals(10.0, mspt.p50Mspt(), 1e-6);
        assertEquals(19.0, mspt.p95Mspt(), 1e-6);
        assertEquals(20.0, mspt.p99Mspt(), 1e-6);
        assertEquals(20.0, mspt.maxMspt(), 1e-6);

        EngineProfiler.ResourceSnapshot res = profiler.snapshotResources();
        assertEquals(4, res.activeProjectiles());
        assertEquals(2, res.activeBullets());
        assertEquals(7, res.activeTasks());
        assertEquals(3, res.activeModels());
        assertEquals(1, res.activeHitboxSessions());

        profiler.reset();
        assertEquals(0L, profiler.snapshotSkill("ShadowBurst").totalSamples());
        assertEquals(0L, profiler.snapshotMspt().samples());
    }

    @Test
    void benchmarkComparisonFormatsDeltasOnSameJdkAndWorkload() {
        EngineProfiler p1 = new EngineProfiler();
        for (int i = 1; i <= 10; i++) {
            p1.recordNanos("projectile", 20_000L);
            p1.recordSkillExecution("DragonBreath", 50_000L, 4L);
            p1.recordTickDurationNanos(12_000_000L);
        }
        p1.setResourceSnapshotSupplier(() -> new EngineProfiler.ResourceSnapshot(5, 0, 3, 1, 1));
        EngineProfiler.BenchmarkReport before = p1.captureBenchmarkReport("before");

        EngineProfiler p2 = new EngineProfiler();
        for (int i = 1; i <= 10; i++) {
            p2.recordNanos("projectile", 12_000L);
            p2.recordSkillExecution("DragonBreath", 30_000L, 4L);
            p2.recordTickDurationNanos(8_000_000L);
        }
        p2.setResourceSnapshotSupplier(() -> new EngineProfiler.ResourceSnapshot(5, 0, 3, 1, 1));
        EngineProfiler.BenchmarkReport after = p2.captureBenchmarkReport("after");

        assertEquals(System.getProperty("java.version", "unknown"), before.jdkVersion());
        String report = EngineProfiler.formatBenchmarkComparison(before, after);
        assertTrue(report.contains("JDK="));
        assertTrue(report.contains("MSPT"));
        assertTrue(report.contains("before"));
        assertTrue(report.contains("after"));
        assertTrue(report.contains("-4.00ms"));
        assertTrue(report.contains("projectile"));
        assertTrue(report.contains("DragonBreath"));
        assertTrue(report.contains("-20.0us"));
    }

    @Test
    void disabledModeRecordsZeroSamplesAndHasMinimalOverhead() {
        EngineProfiler profiler = new EngineProfiler();
        profiler.setEnabled(false);
        assertFalse(profiler.isEnabled());

        long start = System.nanoTime();
        for (int i = 0; i < 10_000; i++) {
            profiler.recordNanos("projectile", 500L);
            profiler.recordSkillExecution("ShadowBurst", 1_000L, 5L);
            profiler.recordTargetsScanned("projectile", 3L);
            profiler.recordAllocatedBytes("projectile", 64L);
            profiler.recordTickDurationNanos(2_000_000L);
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;

        assertTrue(profiler.snapshotAll().isEmpty());
        assertTrue(profiler.snapshotSkills().isEmpty());
        assertEquals(0L, profiler.snapshotMspt().samples());
        assertTrue(elapsedMs < 500L, "Disabled profiling fast-path was unexpectedly slow: " + elapsedMs + "ms");
    }

    @Test
    void mxCommandDebugPerfSupportsToggleResetAndSkillsSubcommands() {
        MythicExpansionPlugin plugin = mock(MythicExpansionPlugin.class);
        GuiManager guiManager = mock(GuiManager.class);
        EngineProfiler profiler = new EngineProfiler();
        profiler.recordSkillExecution("ShadowBurst", 15_000L, 2L);
        profiler.recordTickDurationNanos(5_000_000L);
        profiler.setResourceSnapshotSupplier(() -> new EngineProfiler.ResourceSnapshot(2, 1, 3, 4, 1));
        when(plugin.getEngineProfiler()).thenReturn(profiler);

        List<String> sent = new ArrayList<>();
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission("mythicexpansion.debug")).thenReturn(true);
        doAnswer(inv -> {
            Component c = inv.getArgument(0);
            sent.add(PlainTextComponentSerializer.plainText().serialize(c));
            return null;
        }).when(sender).sendMessage(any(Component.class));

        MxCommand cmd = new MxCommand(plugin, guiManager);
        Command bukkitCmd = mock(Command.class);

        cmd.onCommand(sender, bukkitCmd, "mx", new String[]{"debug", "perf"});
        assertTrue(sent.stream().anyMatch(s -> s.contains("MSPT") && s.contains("5.00")));
        assertTrue(sent.stream().anyMatch(s -> s.contains("projectiles=2") && s.contains("models=4")));

        sent.clear();
        cmd.onCommand(sender, bukkitCmd, "mx", new String[]{"debug", "perf", "skills"});
        assertTrue(sent.stream().anyMatch(s -> s.contains("ShadowBurst")));

        sent.clear();
        cmd.onCommand(sender, bukkitCmd, "mx", new String[]{"debug", "perf", "off"});
        assertFalse(profiler.isEnabled());
        assertTrue(sent.stream().anyMatch(s -> s.toLowerCase().contains("disabled")));

        sent.clear();
        cmd.onCommand(sender, bukkitCmd, "mx", new String[]{"debug", "perf", "on"});
        assertTrue(profiler.isEnabled());
        assertTrue(sent.stream().anyMatch(s -> s.toLowerCase().contains("enabled")));

        sent.clear();
        cmd.onCommand(sender, bukkitCmd, "mx", new String[]{"debug", "perf", "reset"});
        assertEquals(0L, profiler.snapshotSkills().size());
        assertEquals(0L, profiler.snapshotMspt().samples());
    }
}
