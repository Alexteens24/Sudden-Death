package org.nguyendevs.suddendeath.core.settings;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.nguyendevs.suddendeath.Utils.Feature;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsServiceTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void buildsSnapshotFromMainAndFeatureConfig() {
        WorldMock world = server.addSimpleWorld("world");
        SettingsService service = new SettingsService(null);

        FileConfiguration main = new YamlConfiguration();
        main.set(Feature.BLEEDING.getPath(), List.of("world"));
        YamlConfiguration modifiers = new YamlConfiguration();
        modifiers.set("interval", 4);
        modifiers.set("chance", true);
        modifiers.set("mode", "DAMAGE");

        service.reload(main, feature -> feature == Feature.BLEEDING ? modifiers : null);

        assertTrue(service.isLoaded());
        assertTrue(service.isEnabled(Feature.BLEEDING, world));
        assertEquals(4.0, service.getDouble(Feature.BLEEDING, "interval"));
        assertTrue(service.getBoolean(Feature.BLEEDING, "chance"));
        assertEquals("DAMAGE", service.getString(Feature.BLEEDING, "mode"));
        assertEquals(0.0, service.getDouble(Feature.BLEEDING, "missing"));
        assertFalse(service.getBoolean(Feature.BLEEDING, "missing"));
        assertEquals("", service.getString(Feature.BLEEDING, "missing"));
    }

    @Test
    void missingWorldListDisablesFeature() {
        WorldMock world = server.addSimpleWorld("world");
        SettingsService service = new SettingsService(null);

        service.reload(new YamlConfiguration(), feature -> null);

        assertFalse(service.isEnabled(Feature.BLEEDING, world));
        assertEquals(0.0, service.getDouble(Feature.BLEEDING, "interval"));
    }

    @Test
    void resolvesWorldNamesLoadedAfterSnapshot() {
        SettingsService service = new SettingsService(null);
        FileConfiguration main = new YamlConfiguration();
        main.set(Feature.BLEEDING.getPath(), List.of("lateground"));

        service.reload(main, feature -> null);

        assertTrue(service.isEnabled(Feature.BLEEDING, UUID.randomUUID(), "lateground"));
        assertFalse(service.isEnabled(Feature.BLEEDING, UUID.randomUUID(), "other"));
    }

    @Test
    void failedReloadKeepsPreviousSnapshot() {
        WorldMock world = server.addSimpleWorld("world");
        SettingsService service = new SettingsService(null);
        FileConfiguration main = new YamlConfiguration();
        main.set(Feature.BLEEDING.getPath(), List.of("world"));
        YamlConfiguration modifiers = new YamlConfiguration();
        modifiers.set("interval", 4);
        service.reload(main, feature -> feature == Feature.BLEEDING ? modifiers : null);
        assertEquals(4.0, service.getDouble(Feature.BLEEDING, "interval"));

        Function<Feature, FileConfiguration> failing = feature -> {
            if (feature == Feature.BLEEDING) {
                throw new IllegalStateException("boom");
            }
            return null;
        };
        assertThrows(IllegalStateException.class, () -> service.reload(main, failing));

        assertEquals(4.0, service.getDouble(Feature.BLEEDING, "interval"),
                "old snapshot must survive a failed reload");
        assertTrue(service.isEnabled(Feature.BLEEDING, world));
    }
}
