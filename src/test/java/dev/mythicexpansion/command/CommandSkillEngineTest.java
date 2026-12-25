package dev.mythicexpansion.command;

import dev.mythicexpansion.modules.command.CommandSkillDefinition;
import dev.mythicexpansion.modules.command.CommandSkillEngine;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class CommandSkillEngineTest {

    @Test
    void parsesCommandSkillYamlAndBuildsParameterMap() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("command", "/FireBall");
        yaml.set("aliases", List.of("fb", "fball"));
        yaml.set("description", "Cast fireball");
        yaml.set("permission", "mx.cast.fireball");
        yaml.set("skill", "FireballSkill");
        yaml.set("cooldown", 3.5);
        yaml.set("player-only", true);
        yaml.set("params", List.of("power", "target"));
        yaml.set("tab-completions", List.of("1", "2", "3"));

        CommandSkillDefinition def = CommandSkillEngine.parseCommandYaml("fireball_cmd", yaml);
        assertEquals("fireball", def.commandName());
        assertEquals(List.of("fb", "fball"), def.aliases());
        assertEquals(3500L, def.cooldownMillis());
        assertEquals("FireballSkill", def.skill());
        assertTrue(def.playerOnly());

        Map<String, String> params = CommandSkillEngine.buildParameterMap(def, new String[]{"10", "Steve", "extra"});
        assertEquals("10 Steve extra", params.get("args"));
        assertEquals("3", params.get("arg_count"));
        assertEquals("10", params.get("arg0"));
        assertEquals("Steve", params.get("arg1"));
        assertEquals("extra", params.get("arg2"));
        assertEquals("10", params.get("power"));
        assertEquals("Steve", params.get("target"));
    }

    @Test
    void enforcesCooldownDeterministicallyWithFakeClock() {
        AtomicLong now = new AtomicLong(10_000L);
        CommandSkillEngine engine = new CommandSkillEngine(null, null, null, null, now::get);
        UUID player = UUID.randomUUID();

        assertEquals(0L, engine.checkAndRecordCooldown("fb", player, 2500L));
        now.set(11_000L);
        assertEquals(1500L, engine.checkAndRecordCooldown("fb", player, 2500L));
        now.set(12_500L);
        assertEquals(0L, engine.checkAndRecordCooldown("fb", player, 2500L));
    }

    @Test
    void loadsStarterExampleCommandFromDirectory(@TempDir Path tempDir) {
        Path cmdDir = tempDir.resolve("commands");
        CommandSkillEngine engine = new CommandSkillEngine(null, null, null, null);
        engine.loadFromDirectory(cmdDir, true);
        int secondLoad = engine.loadFromDirectory(cmdDir, false);
        assertEquals(1, secondLoad);
        assertTrue(engine.getDefinition("example_command").isPresent());
        assertEquals("mxping", engine.getDefinition("example_command").get().commandName());
    }
}
