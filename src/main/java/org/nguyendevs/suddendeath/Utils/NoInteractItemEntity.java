package org.nguyendevs.suddendeath.Utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.nguyendevs.suddendeath.SuddenDeath;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Drops a pickup-proof item. A single shared listener tracks every guarded
 * item by UUID instead of registering one listener per item.
 */
public class NoInteractItemEntity {
	private static final int MAX_PICKUP_DELAY = 1_000_000;
	private static final Set<UUID> GUARDED = ConcurrentHashMap.newKeySet();
	private static final Guard GUARD = new Guard();
	private static boolean registered = false;

	private final Item item;

	public NoInteractItemEntity(Location location, ItemStack itemStack) {
		if (location == null || itemStack == null) {
			throw new IllegalArgumentException("Location and ItemStack cannot be null");
		}
		if (location.getWorld() == null) {
			throw new IllegalArgumentException("Invalid world in location");
		}

		try {
			itemStack.setAmount(1);
			this.item = location.getWorld().dropItem(location, itemStack);
			this.item.setPickupDelay(MAX_PICKUP_DELAY);
			GUARDED.add(item.getUniqueId());
			ensureRegistered();
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.SEVERE,
					"Failed to create NoInteractItemEntity at location: " + location, e);
			throw new IllegalStateException("Could not spawn item entity", e);
		}
	}

	private static synchronized void ensureRegistered() {
		if (!registered) {
			Bukkit.getPluginManager().registerEvents(GUARD, SuddenDeath.getInstance());
			registered = true;
		}
	}

	public Item getEntity() {
		return item;
	}

	public void close() {
		try {
			if (item != null) {
				GUARDED.remove(item.getUniqueId());
				if (!item.isDead()) {
					item.remove();
				}
			}
			if (GUARDED.isEmpty()) {
				unregisterIfIdle();
			}
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error closing NoInteractItemEntity", e);
		}
	}

	private static synchronized void unregisterIfIdle() {
		if (registered && GUARDED.isEmpty()) {
			HandlerList.unregisterAll(GUARD);
			registered = false;
		}
	}

	private static final class Guard implements Listener {
		@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
		public void onInventoryPickupItem(InventoryPickupItemEvent event) {
			if (GUARDED.contains(event.getItem().getUniqueId())) {
				event.setCancelled(true);
			}
		}
	}
}
