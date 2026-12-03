package org.nguyendevs.suddendeath.Player;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Utils.ConfigFile;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class PlayerData {
	private static final Map<UUID, PlayerData> playerDataMap = new ConcurrentHashMap<>();
	private final UUID uniqueId;
	private final Map<Feature, Long> cooldowns = new ConcurrentHashMap<>();
	private volatile long bleedingExpiresAt;
	private volatile boolean isInfected;
	private volatile boolean isBleeding;

	private PlayerData(UUID uniqueId) {
		this.uniqueId = Objects.requireNonNull(uniqueId, "uniqueId");
	}

	private PlayerData load(FileConfiguration config) {
		if (config == null) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Configuration is null for player: " + uniqueId);
			return this;
		}

		try {
			isBleeding = config.getBoolean("bleeding", false);
			isInfected = config.getBoolean("infected", false);
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error loading player data for: " + uniqueId, e);
		}
		return this;
	}

	public void save(FileConfiguration config) {
		if (config == null) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Configuration is null for saving player data: " + uniqueId);
			return;
		}

		try {
			config.set("bleeding", isBleeding ? true : null);
			config.set("infected", isInfected ? true : null);
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error saving player data for: " + uniqueId, e);
		}
	}

	public UUID getUniqueId() {
		return uniqueId;
	}

	public boolean isInfected() {
		return isInfected;
	}

	public boolean isBleeding() {
		return isBleeding;
	}

	public void setBleeding(boolean value) {
		this.isBleeding = value;
		if (!value) {
			this.bleedingExpiresAt = 0L;
		}
	}

	public long getBleedingExpiresAt() {
		return bleedingExpiresAt;
	}

	public void setBleedingExpiresAt(long epochMillis) {
		this.bleedingExpiresAt = epochMillis;
	}

	public void setInfected(boolean value) {
		this.isInfected = value;
		if (!value) {
			Player online = Bukkit.getPlayer(uniqueId);
			if (online != null) {
				try {
					online.removePotionEffect(PotionEffectType.NAUSEA);
				} catch (Exception e) {
					SuddenDeath.getInstance().getLogger().log(Level.WARNING,
							"Error removing confusion effect for player: " + online.getName(), e);
				}
			}
		}
	}

	public boolean isOnCooldown(Feature feature) {
		return cooldowns.getOrDefault(feature, 0L) > System.currentTimeMillis();
	}

	public void applyCooldown(Feature feature, double seconds) {
		if (feature == null || seconds < 0) {
			return;
		}
		try {
			cooldowns.put(feature, System.currentTimeMillis() + (long) (seconds * 1000));
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error applying cooldown for feature: " + feature, e);
		}
	}

	public static PlayerData get(OfflinePlayer player) {
		return player != null ? playerDataMap.get(player.getUniqueId()) : null;
	}

	public static Collection<PlayerData> getLoaded() {
		return List.copyOf(playerDataMap.values());
	}

	public static void setup(Player player) {
		if (player == null) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING, "Attempted to setup PlayerData for null player");
			return;
		}

		try {
			UUID uuid = player.getUniqueId();
			if (playerDataMap.containsKey(uuid)) {
				return;
			}
			ConfigFile config = new ConfigFile("/userdata", uuid.toString());
			config.setup();
			playerDataMap.put(uuid, new PlayerData(uuid).load(config.getConfig()));
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error setting up PlayerData for player: " + player.getName(), e);
		}
	}

	public static void unload(Player player) {
		if (player == null) {
			return;
		}
		PlayerData data = playerDataMap.remove(player.getUniqueId());
		if (data == null) {
			return;
		}
		try {
			ConfigFile file = new ConfigFile(SuddenDeath.getInstance(), "/userdata",
					player.getUniqueId().toString());
			data.save(file.getConfig());
			file.save();
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Failed to save player data for " + player.getUniqueId(), e);
		}
	}
}
