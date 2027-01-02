package dev.mythicexpansion.v32;

import dev.mythicexpansion.core.compat.SafeParticleSpawner;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.projectile.ChainMissileEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuntimeHotfixTest {

    @Test
    void safeParticleSpawnerProvidesValidDefaultDataForAllTypedParticles() {
        Location loc = new Location(null, 0, 64, 0);

        Object dragonData = SafeParticleSpawner.defaultDataFor(Particle.DRAGON_BREATH, loc);
        if (Particle.DRAGON_BREATH.getDataType() == Float.class) {
            assertInstanceOf(Float.class, dragonData);
            assertEquals(1.0f, (Float) dragonData, 1e-6f);
        }

        for (Particle p : Particle.values()) {
            Class<?> dt = p.getDataType();
            if (dt == null || dt == Void.class || dt == BlockData.class || dt == ItemStack.class) {
                continue;
            }
            Object sample = SafeParticleSpawner.defaultDataFor(p, loc);
            assertNotNull(sample, "Missing default data for particle " + p.name() + " (requires " + dt.getName() + ")");
            assertTrue(dt.isInstance(sample),
                    "Default data for " + p.name() + " must be instance of " + dt.getName()
                            + " but was " + sample.getClass().getName());
        }
    }

    @Test
    void safeParticleSpawnerDispatchesDragonBreathWithFloatDataWhenRequired() {
        List<Object[]> calls = new ArrayList<>();
        World world = (World) java.lang.reflect.Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> {
                    if ("spawnParticle".equals(method.getName()) && args != null) {
                        calls.add(args);
                    }
                    return null;
                }
        );
        Location loc = new Location(world, 1, 65, 2);

        boolean spawned = SafeParticleSpawner.spawn(world, Particle.DRAGON_BREATH, loc, 1, 0, 0, 0, 0);
        assertTrue(spawned);
        assertEquals(1, calls.size());
        Object[] call = calls.get(0);
        assertEquals(Particle.DRAGON_BREATH, call[0]);
        assertEquals(loc, call[1]);
        assertEquals(1, call[2]);
        if (Particle.DRAGON_BREATH.getDataType() == Float.class) {
            assertEquals(8, call.length, "Must invoke 8-arg spawnParticle overload with Float data");
            assertEquals(1.0f, (Float) call[7], 1e-6f);
        } else {
            assertEquals(7, call.length);
        }
    }

    @Test
    void schedulerAdapterCallAtLocationSyncRunsInlineHeadlessAndHandlesErrors() {
        SchedulerAdapter adapter = new SchedulerAdapter(false);
        Location loc = new Location(null, 0, 64, 0);

        assertTrue(adapter.isOnLocationThread(loc));
        assertEquals("ok", adapter.callAtLocationSync(null, loc, () -> "ok", "fallback"));
        assertEquals("fallback", adapter.callAtLocationSync(null, loc, () -> {
            throw new IllegalStateException("boom");
        }, "fallback"));
        assertEquals("fallback", adapter.callAtLocationSync(null, loc, null, "fallback"));
    }

    @Test
    void mxSkillMechanicDeclaresSyncOnlyThreadSafety() {
        ExpressionEngine expr = new ExpressionEngine(128, 256, 32, 0.0);
        VariableResolver resolver = new VariableResolver(expr, new VariableStore(), null);
        MetaSkillParameterService svc = new MetaSkillParameterService(resolver);
        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), any())).thenReturn("");
        when(cfg.getBoolean(any(String[].class), eq(false))).thenReturn(false);
        when(cfg.getBoolean(any(String[].class), eq(true))).thenReturn(true);

        MxSkillMechanic mech = new MxSkillMechanic(svc, resolver, cfg);
        assertEquals(ThreadSafetyLevel.SYNC_ONLY, mech.getThreadSafetyLevel());
    }

    @Test
    void mxChainMissileMechanicDeclaresSyncOnlyThreadSafety() {
        ExpressionEngine expr = new ExpressionEngine(128, 256, 32, 0.0);
        VariableResolver resolver = new VariableResolver(expr, new VariableStore(), null);
        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), any())).thenReturn("");
        when(cfg.getInteger(any(String[].class), anyInt())).thenReturn(0);
        when(cfg.getDouble(any(String[].class), anyDouble())).thenReturn(0.0);
        when(cfg.getBoolean(any(String[].class), eq(false))).thenReturn(false);
        when(cfg.getBoolean(any(String[].class), eq(true))).thenReturn(true);

        ChainMissileEngine.MxChainMissileMechanic mech =
                new ChainMissileEngine.MxChainMissileMechanic(null, resolver, cfg);
        assertEquals(ThreadSafetyLevel.SYNC_ONLY, mech.getThreadSafetyLevel());
    }

    @Test
    void noDirectSpawnParticleCallsOutsideSafeParticleSpawner() throws IOException {
        Path mainSrc = Path.of("src/main/java");
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(mainSrc)) {
            for (Path file : walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java")).toList()) {
                if (file.getFileName().toString().equals("SafeParticleSpawner.java")) {
                    continue;
                }
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (line.contains(".spawnParticle(")) {
                        violations.add(mainSrc.relativize(file) + ":" + (i + 1) + " -> " + line.trim());
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "Direct spawnParticle calls found outside SafeParticleSpawner:\n" + String.join("\n", violations));
    }
}
