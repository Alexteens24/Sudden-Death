package org.nguyendevs.suddendeath.core.settings;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Utils.ConfigFile;
import org.nguyendevs.suddendeath.Utils.Feature;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owns the immutable settings snapshot. Every hot path reads from the snapshot
 * through {@link Feature} instead of traversing YAML. A reload builds a complete
 * new snapshot off-thread and swaps it atomically with {@code volatile}.
 */
public final class SettingsService {

    private final SuddenDeath plugin;
    private volatile FeatureConfig[] byOrdinal;

    public SettingsService(SuddenDeath plugin) {
        this.plugin = plugin;
    }

    public boolean isLoaded() {
        return byOrdinal != null;
    }

    /**
     * Rebuilds the snapshot from the currently loaded configuration files.
     * Must run on the main thread (reads Bukkit worlds).
     */
    public void reload() {
        reload(plugin.getConfigManager().getMainConfig().getConfig(), feature -> {
            ConfigFile configFile = feature.getConfigFile();
            return configFile != null ? configFile.getConfig() : null;
        });
    }

    void reload(FileConfiguration main, java.util.function.Function<Feature, FileConfiguration> featureConfigs) {
        Feature[] features = Feature.values();
        FeatureConfig[] next = new FeatureConfig[features.length];
        List<World> worlds = Bukkit.getWorlds();

        for (Feature feature : features) {
            List<String> configuredWorlds = main.getStringList(feature.getPath());
            Set<String> worldNames = configuredWorlds.isEmpty()
                    ? Set.of()
                    : new HashSet<>(configuredWorlds);
            Set<UUID> worldIds = java.util.concurrent.ConcurrentHashMap.newKeySet();
            for (World world : worlds) {
                if (worldNames.contains(world.getName())) {
                    worldIds.add(world.getUID());
                }
            }

            Map<String, Object> values = new HashMap<>();
            FileConfiguration config = featureConfigs.apply(feature);
            if (config != null) {
                for (String key : config.getKeys(true)) {
                    Object value = config.get(key);
                    if (value == null || value instanceof ConfigurationSection) {
                        continue;
                    }
                    values.put(key, value);
                }
            }
            next[feature.ordinal()] = new FeatureConfig(feature, worldIds, worldNames, values);
        }
        this.byOrdinal = next;
    }

    public boolean isEnabled(Feature feature, World world) {
        FeatureConfig[] snapshot = byOrdinal;
        return snapshot != null && snapshot[feature.ordinal()].isEnabledIn(world);
    }

    public boolean isEnabled(Feature feature, UUID worldId, String worldName) {
        FeatureConfig[] snapshot = byOrdinal;
        return snapshot != null && snapshot[feature.ordinal()].isEnabledIn(worldId, worldName);
    }

    public double getDouble(Feature feature, String path) {
        Object value = value(feature, path);
        return value instanceof Number number ? number.doubleValue() : 0.0;
    }

    public boolean getBoolean(Feature feature, String path) {
        Object value = value(feature, path);
        return value instanceof Boolean bool && bool;
    }

    public String getString(Feature feature, String path) {
        Object value = value(feature, path);
        return value instanceof String string ? string : "";
    }

    public FeatureConfig config(Feature feature) {
        FeatureConfig[] snapshot = byOrdinal;
        return snapshot != null ? snapshot[feature.ordinal()] : null;
    }

    private Object value(Feature feature, String path) {
        FeatureConfig[] snapshot = byOrdinal;
        return snapshot != null ? snapshot[feature.ordinal()].value(path) : null;
    }
}
