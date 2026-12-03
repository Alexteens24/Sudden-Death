package org.nguyendevs.suddendeath.core.settings;

import org.junit.jupiter.api.Test;
import org.nguyendevs.suddendeath.Utils.Feature;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeatureConfigTest {

    private static final UUID WORLD_ID = UUID.randomUUID();

    private FeatureConfig config(Map<String, Object> values) {
        Set<UUID> ids = ConcurrentHashMap.newKeySet();
        ids.add(WORLD_ID);
        return new FeatureConfig(Feature.BLEEDING, ids, Set.of("world"), values);
    }

    @Test
    void resolvesKnownWorldId() {
        FeatureConfig config = config(Map.of());
        assertTrue(config.isEnabledIn(WORLD_ID, "world"));
        assertFalse(config.isEnabledIn(UUID.randomUUID(), "other"));
    }

    @Test
    void resolvesWorldLoadedAfterSnapshot() {
        FeatureConfig config = config(Map.of());
        UUID lateWorldId = UUID.randomUUID();
        assertTrue(config.isEnabledIn(lateWorldId, "world"));
        assertTrue(config.isEnabledIn(lateWorldId, null), "lazily resolved UUID should stick");
    }

    @Test
    void disabledWhenNoWorldsConfigured() {
        FeatureConfig config = new FeatureConfig(Feature.BLEEDING, ConcurrentHashMap.newKeySet(), Set.of(), Map.of());
        assertFalse(config.isEnabledIn(WORLD_ID, "world"));
        assertFalse(config.isEnabledIn((org.bukkit.World) null));
    }

    @Test
    void flattensModifierValues() {
        FeatureConfig config = config(Map.of("chance-percent", 25.0, "tug", true));
        assertEquals(25.0, config.value("chance-percent"));
        assertEquals(Boolean.TRUE, config.value("tug"));
        assertNull(config.value("missing"));
    }
}
