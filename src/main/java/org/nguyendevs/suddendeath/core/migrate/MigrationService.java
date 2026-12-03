package org.nguyendevs.suddendeath.core.migrate;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * One-shot configuration migration with backups. v1 files have no
 * {@code config-version} key; migrating only stamps the new version and backs
 * up the old files first, so the legacy jar can still read everything.
 */
public final class MigrationService {

    public static final int CURRENT_CONFIG_VERSION = 2;
    private static final int MAX_BACKUPS = 3;

    private MigrationService() {
    }

    public static void migrate(File dataFolder, Logger logger) {
        File configFile = new File(dataFolder, "config.yml");
        if (!configFile.exists()) {
            return;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
        int version = yaml.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) {
            return;
        }

        logger.info("Migrating configuration from v" + version + " to v" + CURRENT_CONFIG_VERSION);

        File backupDir;
        try {
            backupDir = createBackup(dataFolder);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Failed to create configuration backup, skipping migration", e);
            return;
        }

        try {
            yaml.set("config-version", CURRENT_CONFIG_VERSION);
            saveAtomically(yaml, configFile);
            logger.info("Configuration migrated to v" + CURRENT_CONFIG_VERSION
                    + " (backup: backup/" + backupDir.getName() + ")");
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Migration failed, restoring config.yml from backup", e);
            try {
                Files.copy(new File(backupDir, "config.yml").toPath(), configFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException restoreError) {
                logger.log(Level.SEVERE, "Failed to restore config.yml backup", restoreError);
            }
        }
    }

    private static File createBackup(File dataFolder) throws IOException {
        File backupRoot = new File(dataFolder, "backup");
        if (!backupRoot.exists() && !backupRoot.mkdirs()) {
            throw new IOException("Cannot create backup directory: " + backupRoot);
        }

        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        File target = new File(backupRoot, "v1-" + stamp);
        int suffix = 1;
        while (target.exists()) {
            target = new File(backupRoot, "v1-" + stamp + "-" + suffix++);
        }
        if (!target.mkdirs()) {
            throw new IOException("Cannot create backup directory: " + target);
        }

        Files.copy(new File(dataFolder, "config.yml").toPath(), new File(target, "config.yml").toPath());
        copyDirectory(new File(dataFolder, "language"), new File(target, "language"));
        copyDirectory(new File(dataFolder, "modifiers"), new File(target, "modifiers"));

        pruneBackups(backupRoot);
        return target;
    }

    private static void copyDirectory(File source, File target) throws IOException {
        if (!source.isDirectory()) {
            return;
        }
        Path sourcePath = source.toPath();
        try (Stream<Path> stream = Files.walk(sourcePath)) {
            for (Path path : (Iterable<Path>) stream::iterator) {
                Path relative = sourcePath.relativize(path);
                Path destination = target.toPath().resolve(relative);
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void pruneBackups(File backupRoot) {
        File[] backups = backupRoot.listFiles(File::isDirectory);
        if (backups == null) {
            return;
        }
        List<File> ordered = Stream.of(backups)
                .filter(file -> file.getName().startsWith("v1-"))
                .sorted(Comparator.comparing(File::getName))
                .toList();
        int excess = ordered.size() - MAX_BACKUPS;
        for (int i = 0; i < excess; i++) {
            deleteTree(ordered.get(i).toPath());
        }
    }

    private static void deleteTree(Path root) {
        try (Stream<Path> stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static void saveAtomically(YamlConfiguration yaml, File target) throws IOException {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        yaml.save(tmp);
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
