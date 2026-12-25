package dev.mythicexpansion.v31;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Architectural guardrail enforcing 100% Folia scheduler routing through {@code SchedulerAdapter}
 * and {@code folia-supported: true} in {@code plugin.yml}.
 */
class ArchitectureGuardTest {

    @Test
    void noDirectBukkitSchedulerUsageOutsideSchedulerAdapter() throws IOException {
        Path mainSrc = Path.of("src/main/java");
        assertTrue(Files.isDirectory(mainSrc), "src/main/java directory must exist");

        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(mainSrc)) {
            List<Path> files = walk
                    .filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))
                    .toList();
            for (Path file : files) {
                if (file.getFileName().toString().equals("SchedulerAdapter.java")) {
                    continue;
                }
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (line.contains("Bukkit.getScheduler(") || line.contains(".getServer().getScheduler(")) {
                        violations.add(mainSrc.relativize(file) + ":" + (i + 1) + " -> " + line.trim());
                    }
                }
            }
        }

        assertTrue(violations.isEmpty(),
                "Direct Bukkit scheduler calls found outside SchedulerAdapter:\n" + String.join("\n", violations));
    }

    @Test
    void pluginYmlDeclaresFoliaSupported() throws IOException {
        Path pluginYml = Path.of("src/main/resources/plugin.yml");
        assertTrue(Files.exists(pluginYml), "plugin.yml must exist");
        String content = Files.readString(pluginYml, StandardCharsets.UTF_8);
        assertTrue(content.contains("folia-supported: true"),
                "plugin.yml must declare folia-supported: true");
    }
}
