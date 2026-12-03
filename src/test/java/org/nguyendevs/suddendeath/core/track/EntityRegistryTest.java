package org.nguyendevs.suddendeath.core.track;

import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

class EntityRegistryTest {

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
    void forEachFiltersByTypeAndWorld() {
        WorldMock world = server.addSimpleWorld("world");
        WorldMock other = server.addSimpleWorld("other");
        EntityRegistry registry = new EntityRegistry(null);

        Zombie zombie = world.spawn(new Location(world, 0, 64, 0), Zombie.class);
        registry.track(zombie);

        List<UUID> seen = new ArrayList<>();
        registry.forEach(EntityType.ZOMBIE, world, entity -> seen.add(entity.getUniqueId()));
        assertEquals(List.of(zombie.getUniqueId()), seen);

        registry.forEach(EntityType.SKELETON, world, entity -> fail("no skeletons tracked"));
        registry.forEach(EntityType.ZOMBIE, other, entity -> fail("wrong world"));
    }

    @Test
    void untrackRemovesEntity() {
        WorldMock world = server.addSimpleWorld("world");
        EntityRegistry registry = new EntityRegistry(null);

        Zombie zombie = world.spawn(new Location(world, 0, 64, 0), Zombie.class);
        registry.track(zombie);
        registry.untrack(zombie);

        registry.forEach(EntityType.ZOMBIE, world, entity -> fail("untracked entity was returned"));
        assertEquals(0, registry.size(EntityType.ZOMBIE));
    }

    @Test
    void deadEntitiesArePruned() {
        WorldMock world = server.addSimpleWorld("world");
        EntityRegistry registry = new EntityRegistry(null);

        Zombie zombie = world.spawn(new Location(world, 0, 64, 0), Zombie.class);
        registry.track(zombie);
        zombie.remove();

        registry.forEach(EntityType.ZOMBIE, world, entity -> fail("dead entity was returned"));
        assertEquals(0, registry.size(EntityType.ZOMBIE));
    }
}
