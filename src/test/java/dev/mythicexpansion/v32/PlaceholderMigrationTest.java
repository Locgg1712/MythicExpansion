package dev.mythicexpansion.v32;

import dev.mythicexpansion.modules.aura.AuraEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.skill.MxPlaceholderRegistrar;
import dev.mythicexpansion.modules.skill.placeholders.AbstractMxPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxAuraStacksPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxBoolPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxBossPhasePlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxColorPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxDurationPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxIfPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxMathPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxParamPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxPlaceholderServices;
import dev.mythicexpansion.modules.skill.placeholders.MxRandomUuidPlaceholder;
import dev.mythicexpansion.modules.skill.placeholders.MxRoundPlaceholder;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.placeholders.PlaceholderManager;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.skills.placeholders.types.GenericPlaceholder;
import io.lumine.mythic.core.skills.placeholders.types.GenericPlaceholderTypes.StringPlaceholder;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlaceholderMigrationTest {

    @Test
    void all30PlaceholderClassesMeetMythicMobs514Contract() throws Exception {
        List<Class<?>> classes = MxPlaceholderRegistrar.placeholderClasses();
        assertEquals(30, classes.size(), "Must register all 30 migrated placeholders");

        Set<Class<?>> uniqueClasses = new HashSet<>(classes);
        assertEquals(30, uniqueClasses.size(), "Placeholder class list must have no duplicates");

        Set<String> keys = new HashSet<>();
        for (Class<?> clazz : classes) {
            MythicPlaceholder ann = clazz.getAnnotation(MythicPlaceholder.class);
            assertNotNull(ann, clazz.getSimpleName() + " must carry @MythicPlaceholder");
            assertTrue(ann.placeholder().startsWith("mx."), clazz.getSimpleName() + " must use mx.* key");
            assertTrue(keys.add(ann.placeholder()), "Duplicate placeholder key: " + ann.placeholder());
            assertTrue(GenericPlaceholder.class.isAssignableFrom(clazz),
                    clazz.getSimpleName() + " must extend GenericPlaceholder");
            assertTrue(StringPlaceholder.class.isAssignableFrom(clazz),
                    clazz.getSimpleName() + " must implement StringPlaceholder");
            Constructor<?> ctor = clazz.getConstructor(GenericPlaceholder.GenericPlaceholderArguments.class);
            assertNotNull(ctor, clazz.getSimpleName() + " must expose public (GenericPlaceholderArguments) constructor");
        }
    }

    @Test
    @SuppressWarnings("removal")
    void registrarUsesRegisterClassOnlyAndZeroLegacyCalls() {
        PlaceholderManager mockManager = mock(PlaceholderManager.class);
        ExpressionEngine expr = new ExpressionEngine(128, 256, 32, 0.0);
        VariableResolver resolver = new VariableResolver(expr, new VariableStore(), null);
        MxPlaceholderRegistrar registrar = new MxPlaceholderRegistrar(resolver, id -> "phase_1");

        try {
            registrar.registerAll(mockManager);
            verify(mockManager, times(30)).register(any(Class.class));
            verify(mockManager, never()).register(anyString(), any());
            verify(mockManager, never()).register(any(String[].class), any());
        } finally {
            MxPlaceholderServices.clear();
        }
    }

    @Test
    void extractArgumentPreservesDotsDecimalsAndExpressions() {
        assertEquals("1.5 + 2.5",
                AbstractMxPlaceholder.extractArgumentFromRaw("<mx.math.1.5 + 2.5>", null, 0, "mx.math"));
        assertEquals("1.5 + 2.5",
                AbstractMxPlaceholder.extractArgumentFromRaw("mx.math.1.5 + 2.5", null, 0, "mx.math"));
        assertEquals("caster.hp",
                AbstractMxPlaceholder.extractArgumentFromRaw("<mx.var.caster.hp>", null, 0, "mx.var"));
        assertEquals("1<2?yes:no",
                AbstractMxPlaceholder.extractArgumentFromRaw("mx.if.1<2?yes:no", null, 0, "mx.if"));
        assertEquals("1.5.2",
                AbstractMxPlaceholder.extractArgumentFromRaw("", new String[]{"mx", "math", "1", "5", "2"}, 2, "mx.math"));
        assertEquals("",
                AbstractMxPlaceholder.extractArgumentFromRaw("mx.boss.phase", new String[]{"mx", "boss", "phase"}, 3, "mx.boss.phase"));
    }

    @Test
    void migratedPlaceholdersEvaluateAccuratelyViaServices() {
        ExpressionEngine expr = new ExpressionEngine(128, 256, 32, 0.0);
        VariableResolver resolver = new VariableResolver(expr, new VariableStore(), null);
        UUID bossId = UUID.randomUUID();
        AuraEngine auraEngine = new AuraEngine(null, null, null);
        auraEngine.applyAura(bossId, new AuraEngine.AuraConfig(
                "shield", 200, 20, 5, 0, "", "", "", "", "", false, false, false, "", "", "", false
        ), null, null);
        auraEngine.applyAura(bossId, new AuraEngine.AuraConfig(
                "shield", 200, 20, 5, 0, "", "", "", "", "", false, false, false, "", "", "", false
        ), null, null);

        MxPlaceholderServices.bind(new MxPlaceholderServices(
                resolver, id -> bossId.equals(id) ? "enraged" : "none",
                null, null, null, null, null, auraEngine
        ));
        try {
            PlaceholderContext emptyCtx = PlaceholderContext.builder().build();

            assertEquals("4", MxMathPlaceholder.evaluate(emptyCtx, "1.5 + 2.5"));
            assertEquals("", MxParamPlaceholder.evaluate(emptyCtx, "missing"));
            assertEquals("3.14", MxRoundPlaceholder.evaluate(emptyCtx, "3.14159,2"));
            assertEquals("yes", MxIfPlaceholder.evaluate(emptyCtx, "5>2?yes:no"));
            assertEquals("5.0s", MxDurationPlaceholder.evaluate(emptyCtx, "100"));
            assertEquals("#FF0080", MxColorPlaceholder.evaluate(emptyCtx, "255,0,128"));
            assertEquals("true", MxBoolPlaceholder.evaluate(emptyCtx, "42"));
            assertEquals("false", MxBoolPlaceholder.evaluate(emptyCtx, "0"));
            String uuid = MxRandomUuidPlaceholder.evaluate(emptyCtx);
            assertEquals(uuid, UUID.fromString(uuid).toString());

            AbstractEntity mockEntity = mock(AbstractEntity.class);
            when(mockEntity.getUniqueId()).thenReturn(bossId);
            PlaceholderContext entityCtx = PlaceholderContext.ofEntity(mockEntity);
            assertEquals("enraged", MxBossPhasePlaceholder.evaluate(entityCtx));
            assertEquals("2", MxAuraStacksPlaceholder.evaluate(entityCtx, "shield"));
        } finally {
            MxPlaceholderServices.clear();
        }
    }

    @Test
    void noDeprecatedPlaceholderFactoryOrRemovalSuppressionInMainSources() throws IOException {
        Path mainSrc = Path.of("src/main/java");
        List<String> forbidden = List.of(
                "Placeholder.meta(",
                "Placeholder.entity(",
                "Placeholder.general(",
                "Placeholder.location(",
                "Placeholder.parent(",
                "Placeholder.spawner(",
                "Placeholder.target(",
                "Placeholder.world(",
                "@SuppressWarnings(\"removal\")"
        );
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(mainSrc)) {
            for (Path file : walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    for (String token : forbidden) {
                        if (line.contains(token)) {
                            violations.add(mainSrc.relativize(file) + ":" + (i + 1) + " contains " + token);
                        }
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "Deprecated MythicMobs Placeholder API usage found:\n" + String.join("\n", violations));
        assertFalse(MxPlaceholderRegistrar.placeholderClasses().isEmpty());
    }
}
