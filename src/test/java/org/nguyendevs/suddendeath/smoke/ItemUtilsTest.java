package org.nguyendevs.suddendeath.smoke;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.nguyendevs.suddendeath.Utils.ItemUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemUtilsTest {

    @BeforeAll
    static void setUp() {
        MockBukkit.mock();
    }

    @AfterAll
    static void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void serialize_materialOnly() {
        String serialized = ItemUtils.serialize(Material.STONE);
        assertTrue(serialized.startsWith("[material=STONE"), serialized);
    }

    @Test
    void deserialize_materialOnly() {
        ItemStack item = ItemUtils.deserialize("[material=STONE]");
        assertEquals(Material.STONE, item.getType());
    }

    @Test
    void deserialize_invalidInputsReturnAir() {
        assertEquals(Material.AIR, ItemUtils.deserialize(null).getType());
        assertEquals(Material.AIR, ItemUtils.deserialize("STONE").getType());
        assertEquals(Material.AIR, ItemUtils.deserialize("[material=NOT_A_MATERIAL]").getType());
    }

    @Test
    void roundTrip_equipmentFields() {
        String raw = "[material=DIAMOND_SWORD,damage=7,enchants=sharpness:3]";
        ItemStack item = ItemUtils.deserialize(raw);
        assertEquals(Material.DIAMOND_SWORD, item.getType());
        String serialized = ItemUtils.serialize(item);
        assertEquals(raw, serialized);
    }

    @Test
    void serialize_null() {
        assertEquals("[material=AIR]", ItemUtils.serialize((Material) null));
        assertEquals("[material=AIR]", ItemUtils.serialize(new ItemStack(Material.AIR)));
    }
}
