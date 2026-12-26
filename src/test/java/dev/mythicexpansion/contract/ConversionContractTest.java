package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.converter.PackConverterEngine;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class ConversionContractTest {
    @Test
    void previewAndConversionMatchReviewedGoldenFile(@TempDir Path tmp) throws Exception {
        Path fixtures = Path.of("src/test/resources/converter");
        Path input = Files.createDirectory(tmp.resolve("input"));
        Path output = tmp.resolve("output");
        Path source = Files.copy(fixtures.resolve("input.yml"), input.resolve("skills.yml"));
        var converter = new PackConverterEngine();
        var preview = converter.previewDirectory(input);
        assertFalse(Files.exists(output));
        assertEquals(-1, Files.mismatch(fixtures.resolve("input.yml"), source));
        var result = converter.convertDirectory(input, output);
        assertEquals(-1, Files.mismatch(fixtures.resolve("input.yml"), source));
        var actual = Files.readAllLines(output.resolve("skills.yml"));
        assertEquals(Files.readAllLines(fixtures.resolve("expected.yml")), actual);
        assertEquals(5, result.linesConverted());
        assertEquals(6, result.manualReviewCount());
        assertEquals(result.linesConverted(), preview.totalLinesChanged());
        assertEquals(result.manualReviewCount(), preview.manualReviews());
        String report = Files.readString(result.reportPath());
        for (int line : List.of(3, 4, 5, 6, 8, 12)) {
            assertTrue(report.lines().anyMatch(s -> s.contains("skills.yml` | " + line + " |")
                    && s.contains("MANUAL REVIEW")), "Missing warning for line " + line);
        }
        for (String line : actual) assertEquals(line, PackConverterEngine.convertLine(line).convertedLine());
    }

    @Test
    void rayDistanceDoesNotOverwriteDamageOrTargeterArguments() {
        String raw = "  - raytraceto{rw=1;D=18;damage=3} @target{d=1} ~onTimer:20";
        assertEquals("  - mxRaytraceTo{rw=1;maxDistance=18;damage=3} @target{d=1} ~onTimer:20",
                PackConverterEngine.convertLine(raw).convertedLine());
        for (String unchanged : List.of("- mxRaytrace{d=5}", "# - raytrace{d=42}", "- message{m=d=4}"))
            assertFalse(PackConverterEngine.convertLine(unchanged).changed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"- raytrace{d=8;md=20}", "- raytrace{entitySkill=[ - damage{d=4} ];d=8}",
            "- raytrace{d=12;", "- damage{a=1} @PIR{r=20} ?@!health{h=>10}"})
    void riskyInputIsPreservedAndReported(String raw) {
        var result = PackConverterEngine.convertLine(raw);
        assertEquals(raw, result.convertedLine());
        assertNotNull(result.note());
        assertTrue(result.note().contains("MANUAL REVIEW"));
    }

    @Test
    void targetConditionPrecedenceMatchesTruthTable() {
        for (int mask = 0; mask < 8; mask++) {
            boolean a = (mask & 1) != 0, b = (mask & 2) != 0, c = (mask & 4) != 0;
            var flags = Map.of("a", a, "b", b, "c", c);
            assertEquals(a || b && !c, ConditionExpressionParser.parse("a OR b AND !c")
                    .evaluate(flags, e -> e.context().get(e.atom())));
            assertEquals((a || b) && !c, ConditionExpressionParser.parse("(a || b) && NOT c")
                    .evaluate(flags, e -> e.context().get(e.atom())));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"false OR", "true AND", "()", "(true", "true)", "true false", "!", "true && || false"})
    void brokenFiltersCannotSelectEveryTarget(String expr) {
        var node = ConditionExpressionParser.parse(expr);
        assertInstanceOf(ConditionExpressionParser.ConditionNode.Invalid.class, node);
        assertFalse(node.evaluate(null, ignored -> true));
    }
}
