package io.github.theonx.rooklogs.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.database.DatabaseType;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {

    private static ConfigurationSection shipped() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                        ConfigTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8))
                .getConfigurationSection("database");
    }

    private static DatabaseConfig read(ConfigurationSection section) throws InvalidConfigException {
        return DatabaseConfig.read(new Section("database", section));
    }

    private static String refused(String key, Object value) {
        ConfigurationSection section = shipped();
        section.set("type", "postgresql");
        section.set(key, value);
        return assertThrows(InvalidConfigException.class, () -> read(section)).getMessage();
    }

    @Test
    void theShippedConfigWorksWithoutAChange() throws InvalidConfigException {
        assertEquals(DatabaseType.SQLITE, read(shipped()).type());
    }

    @Test
    void portZeroIsTheUsualOne() throws InvalidConfigException {
        ConfigurationSection section = shipped();
        section.set("type", "PostgreSQL");
        assertEquals(5432, read(section).port());
        section.set("type", "mariadb");
        assertEquals(3306, read(section).port());
        section.set("port", 3307);
        assertEquals(3307, read(section).port());
    }

    @Test
    void aWrongValueIsNamed() {
        assertTrue(refused("type", "h2").contains("sqlite, mariadb, mysql, postgresql"));
        assertTrue(refused("port", 70_000).contains("database.port"));
        assertTrue(refused("host", " ").contains("database.host"));
        assertTrue(refused("username", "").contains("database.username"));
    }

    @Test
    void aValueYamlReadsAsSomethingElseIsRefused() throws Exception {
        assertTrue(refused("port", "3307").contains("without quotes"));
        assertTrue(refused("require-tls", "true").contains("without quotes"));
        String password = refused("password", 42_798);
        assertTrue(password.contains("put it in quotes"));
        assertFalse(password.contains("42798"));
    }

    @Test
    void aDamagedFileIsNotTakenForTheShippedOne(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        Files.writeString(file, "database:\n  type: mariadb\n host: x\n");
        assertThrows(InvalidConfigException.class, () -> Config.read(file));
        Files.writeString(file, "other: 1\n");
        assertThrows(InvalidConfigException.class, () -> Config.read(file));
    }

    @Test
    void aFileWithoutTheNewestSectionStillWorks(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        Files.writeString(file, "database:\n  type: sqlite\n");
        assertEquals(new KeepConfig(90, 0), Config.read(file).keep());
    }

    @Test
    void theServerMayHaveANameOfItsOwn(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        Files.writeString(file, "database:\n  type: sqlite\n");
        assertEquals("", Config.read(file).serverName());
        Files.writeString(file, "server-name: \" lobby \"\ndatabase:\n  type: sqlite\n");
        assertEquals("lobby", Config.read(file).serverName());
        Files.writeString(file, "server-name: 010\ndatabase:\n  type: sqlite\n");
        assertThrows(InvalidConfigException.class, () -> Config.read(file));
    }

    @Test
    void aValueInPlaceOfASectionIsRefused(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        for (String line : List.of("keep: 0", "polar: off", "discord: off", "discord:\n  alerts: off")) {
            Files.writeString(file, "database:\n  type: sqlite\n" + line + "\n");
            assertThrows(InvalidConfigException.class, () -> Config.read(file), line);
        }
        Files.writeString(file, "database:\n  type: sqlite\nkeep:\n");
        assertEquals(new KeepConfig(90, 0), Config.read(file).keep());
    }

    @Test
    void aMistakeInThePasswordDoesNotShowIt(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        for (String password : List.of("@hunter2", "*hunter2", "\"hunter2", "[hunter2")) {
            Files.writeString(file, "database:\n  type: mysql\n  password: " + password + "\n");
            String message = assertThrows(InvalidConfigException.class, () -> Config.read(file)).getMessage();
            assertFalse(message.contains("hunter2"), message);
            assertTrue(message.contains("line "), message);
        }
    }

    @Test
    void entriesAreKeptAsLongAsTheShippedConfigSays(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("config.yml");
        try (InputStream shipped = ConfigTest.class.getResourceAsStream("/config.yml")) {
            Files.copy(shipped, file);
        }
        KeepConfig keep = Config.read(file).keep();
        assertEquals(90, keep.flagDays());
        assertTrue(keep.punishmentsForever());
    }

    @Test
    void thePasswordIsNeverInAText() throws InvalidConfigException {
        ConfigurationSection section = shipped();
        section.set("type", "mysql");
        section.set("password", "hunter2");
        assertFalse(read(section).toString().contains("hunter2"));
    }
}
