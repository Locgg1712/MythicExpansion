package dev.mythicexpansion.contract;

import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import org.junit.jupiter.api.*;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@Tag("contract")
class PackContractTest {
    private static final Pattern FILTER = Pattern.compile(
            "(?i)\\b(?:cond|(?:hit|stop|block|terminate|self)?conditions)\\s*=\\s*\\x22([^\\x22]*)\\x22");

    private static void validate(String text) {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        var root = new Yaml(new SafeConstructor(options)).load(text);
        assertInstanceOf(Map.class, root, "Expected a YAML mapping");
        int number = 0;
        for (String line : text.lines().toList()) {
            number++;
            if (line.stripLeading().startsWith("#")) continue;
            var matcher = FILTER.matcher(line);
            while (matcher.find()) {
                if (ConditionExpressionParser.parse(matcher.group(1)) instanceof ConditionExpressionParser.ConditionNode.Invalid error) {
                    fail("Line " + number + ": " + error.reason() + " in " + matcher.group());
                }
            }
        }
    }

    @TestFactory
    List<DynamicTest> shippedYamlIsParseable() throws IOException {
        var tests = new java.util.ArrayList<DynamicTest>();
        for (String dir : List.of("src/main/resources", "examples",
                "packs/amethyst-spear/MythicExpansion", "packs/amethyst-spear/MythicMobs",
                "packs/raikou/MythicExpansion", "packs/raikou/MythicMobs")) {
            try (Stream<Path> paths = Files.walk(Path.of(dir))) {
                var yaml = paths.filter(Files::isRegularFile)
                        .filter(p -> p.toString().matches("(?i).*\\.ya?ml")).sorted().toList();
                assertFalse(yaml.isEmpty(), dir);
                for (Path path : yaml) {
                    tests.add(DynamicTest.dynamicTest(path.toString(), () -> validate(Files.readString(path))));
                }
            }
        }
        return tests;
    }

    @Test
    void duplicateKeysCannotSilentlyReplaceAnEarlierBinding() {
        assertThrows(YAMLException.class, () -> validate("triggers:\n  LEFT: first\n  LEFT: second\n"));
    }
}
