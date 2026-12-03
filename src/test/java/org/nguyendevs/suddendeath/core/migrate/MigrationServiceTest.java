package org.nguyendevs.suddendeath.core.migrate;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigrationServiceTest {

    private static final Logger LOGGER = Logger.getLogger("MigrationServiceTest");

    @TempDir
    Path tempDir;

    @Test
    void migratesV1AndBacksUpFiles() throws IOException {
        Path data = tempDir.resolve("data");
        writeV1Config(data.toFile());

        MigrationService.migrate(data.toFile(), LOGGER);

        YamlConfiguration migrated = load(data, "config.yml");
        assertEquals(MigrationService.CURRENT_CONFIG_VERSION, migrated.getInt("config-version"));
        assertEquals(List.of("world"), migrated.getStringList("bleeding"));
        assertTrue(migrated.getBoolean("update-notify"));

        File[] backups = backupDirs(data.toFile());
        assertNotNull(backups);
        assertEquals(1, backups.length);
        File backup = backups[0];
        YamlConfiguration backedUp = YamlConfiguration.loadConfiguration(new File(backup, "config.yml"));
        assertEquals(0, backedUp.getInt("config-version", 0), "backup must keep the v1 file untouched");
        assertEquals(List.of("world"), backedUp.getStringList("bleeding"));
        assertTrue(new File(backup, "language/messages.yml").isFile());
        assertTrue(new File(backup, "modifiers/bleeding.yml").isFile());
    }

    @Test
    void isIdempotentOnceMigrated() throws IOException {
        Path data = tempDir.resolve("data");
        writeV1Config(data.toFile());

        MigrationService.migrate(data.toFile(), LOGGER);
        MigrationService.migrate(data.toFile(), LOGGER);

        assertEquals(1, backupDirs(data.toFile()).length);
        assertEquals(MigrationService.CURRENT_CONFIG_VERSION, load(data, "config.yml").getInt("config-version"));
    }

    @Test
    void ignoresAlreadyMigratedConfig() throws IOException {
        Path data = tempDir.resolve("data");
        Files.createDirectories(data);
        YamlConfiguration config = new YamlConfiguration();
        config.set("config-version", MigrationService.CURRENT_CONFIG_VERSION);
        config.set("bleeding", List.of("world"));
        config.save(new File(data.toFile(), "config.yml"));

        MigrationService.migrate(data.toFile(), LOGGER);

        assertFalse(new File(data.toFile(), "backup").exists());
    }

    @Test
    void skipsMigrationWhenBackupCannotBeCreated() throws IOException {
        Path data = tempDir.resolve("data");
        writeV1Config(data.toFile());
        assertTrue(new File(data.toFile(), "backup").createNewFile(),
                "a file with the backup name blocks directory creation");

        MigrationService.migrate(data.toFile(), LOGGER);

        YamlConfiguration config = load(data, "config.yml");
        assertEquals(0, config.getInt("config-version", 0), "config must stay v1 when backup failed");
        assertEquals(List.of("world"), config.getStringList("bleeding"));
    }

    @Test
    void prunesOldBackupsToThree() throws IOException {
        Path data = tempDir.resolve("data");
        writeV1Config(data.toFile());
        File backupRoot = new File(data.toFile(), "backup");
        assertTrue(backupRoot.mkdirs());
        File oldest = new File(backupRoot, "v1-00000000-000000");
        assertTrue(oldest.mkdirs());
        assertTrue(new File(backupRoot, "v1-00000000-000001").mkdirs());
        assertTrue(new File(backupRoot, "v1-00000000-000002").mkdirs());

        MigrationService.migrate(data.toFile(), LOGGER);

        File[] backups = backupDirs(data.toFile());
        assertEquals(3, backups.length);
        assertFalse(oldest.exists(), "oldest backup should be pruned");
    }

    private YamlConfiguration load(Path data, String name) {
        return YamlConfiguration.loadConfiguration(new File(data.toFile(), name));
    }

    private void writeV1Config(File dataFolder) throws IOException {
        assertTrue(dataFolder.mkdirs() || dataFolder.isDirectory());
        YamlConfiguration config = new YamlConfiguration();
        config.set("update-notify", true);
        config.set("bleeding", List.of("world"));
        config.save(new File(dataFolder, "config.yml"));
        write(new File(dataFolder, "language/messages.yml"), "prefix: test");
        write(new File(dataFolder, "modifiers/bleeding.yml"), "interval: 4");
    }

    private void write(File file, String content) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), content);
    }

    private File[] backupDirs(File dataFolder) {
        return new File(dataFolder, "backup").listFiles(File::isDirectory);
    }
}
