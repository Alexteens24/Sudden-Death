package org.nguyendevs.suddendeath.Hook;

import org.bukkit.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldGuardOffTest {

    private ServerMock server;
    private WorldGuardOff fallback;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        fallback = new WorldGuardOff();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void failsOpenOnlyForTheEffectFlag() {
        server.addSimpleWorld("world");
        PlayerMock player = server.addPlayer();
        Location location = new Location(null, 0, 64, 0);

        assertTrue(fallback.isFlagAllowed(player, CustomFlag.SDS_EFFECT));
        assertFalse(fallback.isFlagAllowed(player, CustomFlag.SDS_REMOVE));
        assertFalse(fallback.isFlagAllowed(player, CustomFlag.SDS_EVENT));
        assertFalse(fallback.isFlagAllowed(player, CustomFlag.SDS_BREAK));

        assertTrue(fallback.isPvpAllowed(location));
        assertTrue(fallback.isFlagAllowedAtLocation(location, CustomFlag.SDS_EFFECT));
        assertFalse(fallback.isFlagAllowedAtLocation(location, CustomFlag.SDS_REMOVE));
    }

    @Test
    void rejectsNullArguments() {
        server.addSimpleWorld("world");
        PlayerMock player = server.addPlayer();
        Location location = new Location(null, 0, 64, 0);

        assertThrows(IllegalArgumentException.class, () -> fallback.isPvpAllowed(null));
        assertThrows(IllegalArgumentException.class, () -> fallback.isFlagAllowed(null, CustomFlag.SDS_EFFECT));
        assertThrows(IllegalArgumentException.class, () -> fallback.isFlagAllowed(player, null));
        assertThrows(IllegalArgumentException.class, () -> fallback.isFlagAllowedAtLocation(null, CustomFlag.SDS_EFFECT));
        assertThrows(IllegalArgumentException.class, () -> fallback.isFlagAllowedAtLocation(location, null));
    }
}
