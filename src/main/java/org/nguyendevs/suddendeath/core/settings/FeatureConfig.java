package org.nguyendevs.suddendeath.core.settings;

import org.bukkit.World;
import org.nguyendevs.suddendeath.Utils.Feature;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable per-feature configuration snapshot: world whitelist plus a flattened
 * key/value view of the feature's modifier file. Runtime reads never touch YAML.
 */
public final class FeatureConfig {

    private final Feature feature;
    private final Set<UUID> worldIds;
    private final Set<String> worldNames;
    private final Map<String, Object> values;

    FeatureConfig(Feature feature, Set<UUID> worldIds, Set<String> worldNames, Map<String, Object> values) {
        this.feature = feature;
        this.worldIds = worldIds;
        this.worldNames = worldNames;
        this.values = values;
    }

    public Feature feature() {
        return feature;
    }

    public boolean isEnabledIn(World world) {
        if (world == null) {
            return false;
        }
        return isEnabledIn(world.getUID(), world.getName());
    }

    public boolean isEnabledIn(UUID worldId, String worldName) {
        if (worldIds.contains(worldId)) {
            return true;
        }
        // Worlds loaded after the snapshot was built are resolved lazily.
        if (worldName != null && worldNames.contains(worldName)) {
            worldIds.add(worldId);
            return true;
        }
        return false;
    }

    public Set<String> worldNames() {
        return Collections.unmodifiableSet(worldNames);
    }

    public Object value(String path) {
        return values.get(path);
    }

    public Map<String, Object> values() {
        return Collections.unmodifiableMap(values);
    }
}
