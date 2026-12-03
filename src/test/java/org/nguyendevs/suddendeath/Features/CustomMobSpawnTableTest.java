package org.nguyendevs.suddendeath.Features;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CustomMobSpawnTableTest {

    private static CustomMobs.MobDef mob(String id) {
        return new CustomMobs.MobDef(id, null, "All", new ItemStack[6], 20.0, 0.2, 2.0, List.of());
    }

    @Test
    void weightedRollMatchesConfiguredPercentages() {
        CustomMobs.SpawnTable table = new CustomMobs.SpawnTable(List.of(
                new CustomMobs.WeightedEntry(70.0, null),
                new CustomMobs.WeightedEntry(20.0, mob("alpha")),
                new CustomMobs.WeightedEntry(10.0, mob("beta"))));

        Random random = new Random(42L);
        int samples = 100_000;
        int none = 0;
        int alpha = 0;
        int beta = 0;
        for (int i = 0; i < samples; i++) {
            CustomMobs.MobDef roll = table.roll(random);
            if (roll == null) {
                none++;
            } else if (roll.id().equals("alpha")) {
                alpha++;
            } else if (roll.id().equals("beta")) {
                beta++;
            }
        }

        assertEquals(0.70, none / (double) samples, 0.02, "default share should stay ~70%");
        assertEquals(0.20, alpha / (double) samples, 0.02, "alpha share should stay ~20%");
        assertEquals(0.10, beta / (double) samples, 0.02, "beta share should stay ~10%");
    }

    @Test
    void zeroWeightMobNeverRolls() {
        CustomMobs.SpawnTable table = new CustomMobs.SpawnTable(List.of(
                new CustomMobs.WeightedEntry(100.0, null),
                new CustomMobs.WeightedEntry(0.0, mob("never"))));

        Random random = new Random(7L);
        for (int i = 0; i < 10_000; i++) {
            assertNull(table.roll(random));
        }
    }

    @Test
    void tableWithoutWeightsRollsNothing() {
        CustomMobs.SpawnTable table = new CustomMobs.SpawnTable(List.of());
        assertNull(table.roll(new Random(1L)));
    }
}
