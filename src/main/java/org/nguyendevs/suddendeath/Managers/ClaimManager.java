package org.nguyendevs.suddendeath.Managers;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Utils.Utils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Claim protection bridge. All reflection is resolved once at startup and
 * results are cached per chunk (TTL 2s, bounded) because callers such as
 * crater fillers query thousands of blocks in a row.
 */
public class ClaimManager {
    private static final long CACHE_TTL_MS = 2000L;
    private static final int CACHE_MAX_ENTRIES = 8192;

    private final SuddenDeath plugin;
    private final ConcurrentHashMap<ChunkKey, CacheEntry> cache = new ConcurrentHashMap<>();

    private boolean landsEnabled = false;
    private boolean superiorSkyblockEnabled = false;
    private boolean griefPreventionEnabled = false;
    private boolean scsEnabled = false;
    private boolean xclaimEnabled = false;

    private Object landsIntegration;
    private Method landsGetAreaMethod;

    private Object superiorGrid;
    private Method superiorGetIslandAtMethod;

    private Object griefPreventionDataStore;
    private Method griefPreventionGetClaimAtMethod;

    private Object scsApiInstance;
    private Method scsIsClaimedMethod;

    private Method xclaimGetByChunkMethod;

    public ClaimManager(SuddenDeath plugin) {
        this.plugin = plugin;
        checkHooks();
    }

    private record ChunkKey(java.util.UUID worldId, int x, int z) {
    }

    private record CacheEntry(boolean claimed, long expiresAt) {
    }

    private void checkHooks() {
        Plugin landsPlugin = Bukkit.getPluginManager().getPlugin("Lands");
        if (landsPlugin != null && landsPlugin.isEnabled()) {
            try {
                Class<?> landsIntegrationClass = Class.forName("me.angeschossen.lands.api.LandsIntegration");
                Method ofMethod = landsIntegrationClass.getMethod("of", Plugin.class);
                landsIntegration = ofMethod.invoke(null, plugin);
                landsGetAreaMethod = landsIntegrationClass.getMethod("getArea", Location.class);
                landsEnabled = true;
                Bukkit.getConsoleSender()
                        .sendMessage(Utils.color("&6[&cSudden&4Death&6] &aHooked into Lands for claim protection."));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to hook into Lands API", e);
            }
        }

        Plugin superiorSkyblockPlugin = Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2");
        if (superiorSkyblockPlugin != null && superiorSkyblockPlugin.isEnabled()) {
            try {
                Class<?> apiClass = Class.forName("com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI");
                superiorGrid = apiClass.getMethod("getGrid").invoke(null);
                superiorGetIslandAtMethod = superiorGrid.getClass().getMethod("getIslandAt", Location.class);
                superiorSkyblockEnabled = true;
                Bukkit.getConsoleSender().sendMessage(
                        Utils.color("&6[&cSudden&4Death&6] &aHooked into SuperiorSkyblock2 for claim protection."));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to hook into SuperiorSkyblock2 API", e);
            }
        }

        Plugin griefPreventionPlugin = Bukkit.getPluginManager().getPlugin("GriefPrevention");
        if (griefPreventionPlugin != null && griefPreventionPlugin.isEnabled()) {
            try {
                Class<?> gpClass = Class.forName("me.ryanhamshire.GriefPrevention.GriefPrevention");
                Object gpInstance = gpClass.getField("instance").get(null);
                Field dataStoreField = gpClass.getField("dataStore");
                griefPreventionDataStore = dataStoreField.get(gpInstance);
                Class<?> claimClass = Class.forName("me.ryanhamshire.GriefPrevention.Claim");
                griefPreventionGetClaimAtMethod = griefPreventionDataStore.getClass()
                        .getMethod("getClaimAt", Location.class, boolean.class, claimClass);
                griefPreventionEnabled = true;
                Bukkit.getConsoleSender().sendMessage(
                        Utils.color("&6[&cSudden&4Death&6] &aHooked into GriefPrevention for claim protection."));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to hook into GriefPrevention API", e);
            }
        }

        Plugin scsPlugin = Bukkit.getPluginManager().getPlugin("SimpleClaimSystem");
        if (scsPlugin != null && scsPlugin.isEnabled()) {
            try {
                Class<?> apiProviderClass = Class.forName("fr.xyness.SCS.API.SimpleClaimSystemAPI_Provider");
                Class<?> scsMainClass = Class.forName("fr.xyness.SCS.SimpleClaimSystem");
                Method initializeMethod = apiProviderClass.getMethod("initialize", scsMainClass);
                initializeMethod.invoke(null, scsPlugin);

                Method getApiMethod = apiProviderClass.getMethod("getAPI");
                scsApiInstance = getApiMethod.invoke(null);
                Class<?> apiClass = Class.forName("fr.xyness.SCS.API.SimpleClaimSystemAPI");
                scsIsClaimedMethod = apiClass.getMethod("isClaimed", org.bukkit.Chunk.class);
                scsEnabled = true;
                Bukkit.getConsoleSender().sendMessage(
                        Utils.color("&6[&cSudden&4Death&6] &aHooked into SimpleClaimSystem for claim protection."));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to hook into SimpleClaimSystem API", e);
            }
        }

        Plugin xclaimPlugin = Bukkit.getPluginManager().getPlugin("xclaim");
        if (xclaimPlugin != null && xclaimPlugin.isEnabled()) {
            try {
                Class<?> claimClass = Class.forName("codes.wasabi.xclaim.api.Claim");
                xclaimGetByChunkMethod = claimClass.getMethod("getByChunk", org.bukkit.Chunk.class);
                xclaimEnabled = true;
                Bukkit.getConsoleSender().sendMessage(
                        Utils.color("&6[&cSudden&4Death&6] &aHooked into xclaim for claim protection."));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to hook into xclaim API", e);
            }
        }
    }

    public boolean isClaimed(Location location) {
        if (location == null) {
            return false;
        }

        World world = location.getWorld();
        if (world == null) {
            return false;
        }

        ChunkKey key = new ChunkKey(world.getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(key);
        if (cached != null && now < cached.expiresAt()) {
            return cached.claimed();
        }

        boolean claimed = queryProviders(location, world);
        if (cache.size() >= CACHE_MAX_ENTRIES) {
            cache.clear();
        }
        cache.put(key, new CacheEntry(claimed, now + CACHE_TTL_MS));
        return claimed;
    }

    private boolean queryProviders(Location location, World world) {
        if (landsEnabled) {
            try {
                if (landsGetAreaMethod.invoke(landsIntegration, location) != null) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }

        if (superiorSkyblockEnabled) {
            try {
                if (superiorGetIslandAtMethod.invoke(superiorGrid, location) != null) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }

        if (griefPreventionEnabled) {
            try {
                Object claim = griefPreventionGetClaimAtMethod.invoke(griefPreventionDataStore, location, false, null);
                if (claim != null) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }

        int chunkX = location.getBlockX() >> 4;
        int chunkZ = location.getBlockZ() >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            return false;
        }
        org.bukkit.Chunk chunk = world.getChunkAt(chunkX, chunkZ);

        if (scsEnabled) {
            try {
                Boolean isClaimed = (Boolean) scsIsClaimedMethod.invoke(scsApiInstance, chunk);
                if (isClaimed != null && isClaimed) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }

        if (xclaimEnabled) {
            try {
                if (xclaimGetByChunkMethod.invoke(null, chunk) != null) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }

        return false;
    }

    public List<String> activeHooks() {
        List<String> hooks = new ArrayList<>();
        if (landsEnabled)
            hooks.add("Lands");
        if (superiorSkyblockEnabled)
            hooks.add("SuperiorSkyblock2");
        if (griefPreventionEnabled)
            hooks.add("GriefPrevention");
        if (scsEnabled)
            hooks.add("SimpleClaimSystem");
        if (xclaimEnabled)
            hooks.add("XClaim");
        return hooks;
    }

    public void invalidateCache() {
        cache.clear();
    }
}
