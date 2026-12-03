package org.nguyendevs.suddendeath.Hook;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.registry.FlagConflictException;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import org.bukkit.Bukkit;
import org.nguyendevs.suddendeath.SuddenDeath;

import java.util.logging.Level;

import static org.nguyendevs.suddendeath.Utils.Utils.color;

/**
 * Keeps WorldGuard-typed bytecode out of unconditionally loaded classes: the
 * verifier resolves catch-clause classes when a method is first verified, so a
 * runtime "is WorldGuard installed" guard is not enough to avoid
 * NoClassDefFoundError when WorldGuard is absent.
 */
public final class WorldGuardFlags {

    private WorldGuardFlags() {
    }

    public static void register(SuddenDeath plugin) {
        try {
            FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
            for (CustomFlag customFlag : CustomFlag.values()) {
                String flagPath = customFlag.getPath();
                if (registry.get(flagPath) == null) {
                    boolean defaultState = customFlag != CustomFlag.SDS_REMOVE;
                    StateFlag flag = new StateFlag(flagPath, defaultState);
                    registry.register(flag);
                }
            }
            Bukkit.getConsoleSender().sendMessage(color(
                    "&6[&cSudden&4Death&6] &aWorldGuard flag registration completed."));
        } catch (FlagConflictException e) {
            plugin.getLogger().warning("Flag conflict: " + e.getMessage());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Error registering WorldGuard flags", e);
        }
    }
}
