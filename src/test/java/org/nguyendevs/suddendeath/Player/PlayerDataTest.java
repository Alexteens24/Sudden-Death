package org.nguyendevs.suddendeath.Player;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.nguyendevs.suddendeath.Utils.Feature;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerDataTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void savesAndLoadsRoundTrip() throws Exception {
        PlayerData data = newData(UUID.randomUUID());
        data.setBleeding(true);
        data.setInfected(true);

        YamlConfiguration yaml = new YamlConfiguration();
        data.save(yaml);

        PlayerData loaded = newData(data.getUniqueId());
        load(loaded, yaml);

        assertTrue(loaded.isBleeding());
        assertTrue(loaded.isInfected());
    }

    @Test
    void clearedFlagsAreRemovedFromTheFile() throws Exception {
        PlayerData data = newData(UUID.randomUUID());
        data.setBleeding(true);
        data.setInfected(true);
        YamlConfiguration yaml = new YamlConfiguration();
        data.save(yaml);
        assertTrue(yaml.contains("bleeding"));

        data.setBleeding(false);
        data.setInfected(false);
        data.save(yaml);

        assertFalse(yaml.contains("bleeding"));
        assertFalse(yaml.contains("infected"));
    }

    @Test
    void clearingBleedingResetsExpiry() throws Exception {
        PlayerData data = newData(UUID.randomUUID());
        data.setBleeding(true);
        data.setBleedingExpiresAt(1234L);
        assertEquals(1234L, data.getBleedingExpiresAt());

        data.setBleeding(false);
        assertEquals(0L, data.getBleedingExpiresAt());
    }

    @Test
    void cooldownsExpireAndRejectInvalidInput() throws Exception {
        PlayerData data = newData(UUID.randomUUID());
        assertFalse(data.isOnCooldown(Feature.BLEEDING));

        data.applyCooldown(Feature.BLEEDING, 60);
        assertTrue(data.isOnCooldown(Feature.BLEEDING));

        data.applyCooldown(Feature.BLEEDING, 0);
        assertFalse(data.isOnCooldown(Feature.BLEEDING));

        data.applyCooldown(Feature.BLEEDING, -5);
        assertFalse(data.isOnCooldown(Feature.BLEEDING));
        data.applyCooldown(null, 10);
        assertFalse(data.isOnCooldown(Feature.BLEEDING));
    }

    private static PlayerData newData(UUID uuid) throws ReflectiveOperationException {
        Constructor<PlayerData> constructor = PlayerData.class.getDeclaredConstructor(UUID.class);
        constructor.setAccessible(true);
        return constructor.newInstance(uuid);
    }

    private static void load(PlayerData data, FileConfiguration yaml) throws ReflectiveOperationException {
        Method load = PlayerData.class.getDeclaredMethod("load", FileConfiguration.class);
        load.setAccessible(true);
        load.invoke(data, yaml);
    }
}
