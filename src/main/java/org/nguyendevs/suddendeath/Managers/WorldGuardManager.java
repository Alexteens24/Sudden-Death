package org.nguyendevs.suddendeath.Managers;

import org.bukkit.Bukkit;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Hook.WGPlugin;
import org.nguyendevs.suddendeath.Hook.WorldGuardFlags;
import org.nguyendevs.suddendeath.Hook.WorldGuardOff;
import org.nguyendevs.suddendeath.Hook.WorldGuardOn;

import java.util.logging.Level;
import static org.nguyendevs.suddendeath.Utils.Utils.color;

public class WorldGuardManager {

    private final SuddenDeath plugin;
    private WGPlugin provider;
    private boolean isReady = false;

    public WorldGuardManager(SuddenDeath plugin) {
        this.plugin = plugin;
    }

    public void registerFlags() {
        if (plugin.getServer().getPluginManager().getPlugin("WorldGuard") == null)
            return;
        WorldGuardFlags.register(plugin);
    }

    public void initialize() {
        try {
            if (plugin.getServer().getPluginManager().getPlugin("WorldGuard") != null) {
                org.bukkit.plugin.Plugin wgInfo = plugin.getServer().getPluginManager().getPlugin("WorldGuard");
                assert wgInfo != null;
                Bukkit.getConsoleSender().sendMessage(color(
                        "&6[&cSudden&4Death&6] &aWorldGuard version: " + wgInfo.getPluginMeta().getVersion()));

                this.provider = new WorldGuardOn();

                WorldGuardOn wgOn = (WorldGuardOn) provider;
                if (wgOn.isReady()) {
                    isReady = true;
                    Bukkit.getConsoleSender().sendMessage(color(
                            "&6[&cSudden&4Death&6] &aWorldGuard integration ready immediately."));
                } else {
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        if (wgOn.isReady()) {
                            isReady = true;
                            Bukkit.getConsoleSender().sendMessage(color(
                                    "&6[&cSudden&4Death&6] &aWorldGuard integration ready delayed."));
                        }
                    }, 40L);
                }
            } else {
                Bukkit.getConsoleSender().sendMessage(color(
                        "&6[&cSudden&4Death&6] &6WorldGuard not found, using fallback."));
                this.provider = new WorldGuardOff();
                isReady = true;
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to initialize WorldGuard integration", e);
            this.provider = new WorldGuardOff();
            isReady = true;
        }
    }

    public WGPlugin getProvider() {
        return provider != null ? provider : new WorldGuardOff();
    }

    public boolean isReady() {
        return isReady;
    }
}