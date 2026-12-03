package org.nguyendevs.suddendeath.Features;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.nguyendevs.suddendeath.Managers.ConfigurationManager;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Utils.ConfigFile;
import org.nguyendevs.suddendeath.Utils.ItemUtils;
import org.nguyendevs.suddendeath.Utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;

public class CustomMobs implements Listener {

    private static final Random RANDOM = new Random();
    private static final String METADATA_KEY = "SDCustomMob";
    private static final int EFFECT_DURATION = 9999999;

    private static volatile Map<EntityType, SpawnTable> spawnTables = Map.of();
    private static volatile Set<String> worldBlacklist = Collections.emptySet();

    /**
     * Rebuilds all spawn tables from the currently loaded mob configs.
     * Called on enable and on every config reload; the spawn path never touches YAML.
     */
    public static void reload() {
        SuddenDeath plugin = SuddenDeath.getInstance();
        if (plugin == null) {
            return;
        }
        ConfigurationManager configManager = plugin.getConfigManager();
        if (configManager == null) {
            return;
        }
        FileConfiguration main = configManager.getMainConfig().getConfig();
        worldBlacklist = Set.copyOf(main.getStringList("custom-mobs-world-blacklist"));

        Map<EntityType, SpawnTable> tables = new EnumMap<>(EntityType.class);
        for (EntityType type : Utils.getLivingEntityTypes()) {
            ConfigFile mobConfigFile = configManager.getMobConfig(type);
            if (mobConfigFile == null) {
                continue;
            }
            FileConfiguration config = mobConfigFile.getConfig();
            double defaultCoef = Math.max(main.getDouble("default-spawn-coef." + type.name(), 0.0), 0.0);

            List<WeightedEntry> entries = new ArrayList<>();
            entries.add(new WeightedEntry(defaultCoef, null));
            for (String key : config.getKeys(false)) {
                ConfigurationSection section = config.getConfigurationSection(key);
                if (section == null || !section.contains("spawn-coef")) {
                    continue;
                }
                try {
                    double coef = Math.max(section.getDouble("spawn-coef", 0.0), 0.0);
                    entries.add(new WeightedEntry(coef, compileMobDef(key, section)));
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING,
                            "Error compiling custom mob '" + key + "' for " + type, e);
                }
            }
            if (entries.size() > 1) {
                tables.put(type, new SpawnTable(entries));
            }
        }
        spawnTables = tables;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.getType().isAlive() || entity.hasMetadata("SDCommandSpawn")) {
            return;
        }
        if (worldBlacklist.contains(entity.getWorld().getName())) {
            return;
        }

        SpawnTable table = spawnTables.get(entity.getType());
        if (table == null) {
            return;
        }

        try {
            MobDef definition = table.roll(RANDOM);
            if (definition == null) {
                return;
            }
            if (!isSpawnTypeAllowed(definition.spawnType(), event.getSpawnReason())) {
                return;
            }
            applyMobDef(entity, definition);
        } catch (Exception e) {
            SuddenDeath.getInstance().getLogger().log(Level.WARNING,
                    "Error handling CreatureSpawnEvent for entity: " + entity.getType(), e);
        }
    }

    private boolean isSpawnTypeAllowed(String spawnType, CreatureSpawnEvent.SpawnReason reason) {
        return switch (spawnType) {
            case "Spawners" -> reason == CreatureSpawnEvent.SpawnReason.SPAWNER
                    || reason == CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER;
            case "Natural Only" -> reason != CreatureSpawnEvent.SpawnReason.SPAWNER
                    && reason != CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER
                    && reason != CreatureSpawnEvent.SpawnReason.CUSTOM
                    && reason != CreatureSpawnEvent.SpawnReason.COMMAND;
            case "Spawner Only", "Regular Spawner Only" -> reason == CreatureSpawnEvent.SpawnReason.SPAWNER;
            case "Trial Spawner Only" -> reason == CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER;
            default -> true;
        };
    }

    /**
     * Legacy entry point used by /sdmob spawn: compiles the section on the fly.
     */
    public static void applyCustomMobProperties(LivingEntity entity, FileConfiguration config, String id) {
        try {
            ConfigurationSection section = config.getConfigurationSection(id);
            if (section == null) {
                return;
            }
            applyMobDef(entity, compileMobDef(id, section));
        } catch (Exception e) {
            SuddenDeath.getInstance().getLogger().log(Level.WARNING,
                    "Error applying custom mob properties for ID: " + id + " for entity: " + entity.getType(), e);
        }
    }

    private static MobDef compileMobDef(String id, ConfigurationSection section) {
        String name = section.getString("name", "");
        net.kyori.adventure.text.Component displayName = name.isEmpty() || name.equalsIgnoreCase("none")
                ? null
                : Utils.color(name);

        ItemStack[] equipment = new ItemStack[]{
                ItemUtils.deserialize(section.getString("equipment.helmet")),
                ItemUtils.deserialize(section.getString("equipment.chestplate")),
                ItemUtils.deserialize(section.getString("equipment.leggings")),
                ItemUtils.deserialize(section.getString("equipment.boots")),
                ItemUtils.deserialize(section.getString("equipment.mainHand")),
                ItemUtils.deserialize(section.getString("equipment.offHand"))
        };

        List<EffectSpec> effects = new ArrayList<>();
        ConfigurationSection effectsSection = section.getConfigurationSection("eff");
        if (effectsSection != null) {
            for (String effectKey : effectsSection.getKeys(false)) {
                PotionEffectType type = Registry.POTION_EFFECT_TYPE
                        .get(NamespacedKey.minecraft(effectKey.toLowerCase().replace("-", "_")));
                if (type == null) {
                    continue;
                }
                int amplifier = Math.max(effectsSection.getInt(effectKey, 1) - 1, 0);
                effects.add(new EffectSpec(type, amplifier));
            }
        }

        return new MobDef(
                id,
                displayName,
                section.getString("spawn-type", "All"),
                equipment,
                section.getDouble("hp", 20.0),
                section.getDouble("ms", 0.2),
                section.getDouble("atk", 2.0),
                List.copyOf(effects));
    }

    private static void applyMobDef(LivingEntity entity, MobDef definition) {
        if (definition.displayName() != null) {
            entity.customName(definition.displayName());
            entity.setCustomNameVisible(true);
        } else {
            entity.setCustomNameVisible(false);
        }

        entity.setMetadata(METADATA_KEY, new FixedMetadataValue(SuddenDeath.getInstance(), true));

        EntityEquipment equipment = entity.getEquipment();
        if (equipment != null) {
            ItemStack[] items = definition.equipment();
            equipment.setHelmet(cloneOrNull(items[0]));
            equipment.setChestplate(cloneOrNull(items[1]));
            equipment.setLeggings(cloneOrNull(items[2]));
            equipment.setBoots(cloneOrNull(items[3]));
            equipment.setItemInMainHand(cloneOrNull(items[4]));
            equipment.setItemInOffHand(cloneOrNull(items[5]));
        }

        setAttribute(entity, Attribute.MAX_HEALTH, definition.health());
        setAttribute(entity, Attribute.MOVEMENT_SPEED, definition.movementSpeed());
        setAttribute(entity, Attribute.ATTACK_DAMAGE, definition.attackDamage());

        for (EffectSpec effect : definition.effects()) {
            entity.addPotionEffect(new PotionEffect(effect.type(), EFFECT_DURATION, effect.amplifier()));
        }
    }

    private static ItemStack cloneOrNull(ItemStack stack) {
        return stack == null ? null : stack.clone();
    }

    private static void setAttribute(LivingEntity entity, Attribute attribute, double value) {
        try {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) {
                instance.setBaseValue(value);
            }
        } catch (Exception e) {
            SuddenDeath.getInstance().getLogger().log(Level.WARNING,
                    "Error setting attribute " + attribute + " for entity: " + entity.getType(), e);
        }
    }

    record WeightedEntry(double weight, MobDef definition) {
    }

    private record EffectSpec(PotionEffectType type, int amplifier) {
    }

    record MobDef(
            String id,
            net.kyori.adventure.text.Component displayName,
            String spawnType,
            ItemStack[] equipment,
            double health,
            double movementSpeed,
            double attackDamage,
            List<EffectSpec> effects) {
    }

    static final class SpawnTable {
        private final WeightedEntry[] entries;
        private final double total;

        SpawnTable(List<WeightedEntry> entries) {
            this.entries = entries.toArray(new WeightedEntry[0]);
            double sum = 0.0;
            for (WeightedEntry entry : entries) {
                sum += entry.weight();
            }
            this.total = sum;
        }

        /** Returns null when the roll lands on the DEFAULT entry or fails. */
        MobDef roll(Random random) {
            if (total <= 0) {
                return null;
            }
            double index = random.nextDouble() * total;
            double cumulative = 0.0;
            for (WeightedEntry entry : entries) {
                cumulative += entry.weight();
                if (index <= cumulative) {
                    return entry.definition();
                }
            }
            return null;
        }
    }
}
