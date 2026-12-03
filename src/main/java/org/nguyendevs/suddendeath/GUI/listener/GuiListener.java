package org.nguyendevs.suddendeath.GUI.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.nguyendevs.suddendeath.GUI.CrafterInventory;
import org.nguyendevs.suddendeath.GUI.PluginInventory;
import org.nguyendevs.suddendeath.SuddenDeath;

import java.util.logging.Level;

public class GuiListener implements Listener {

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onInventoryClick(InventoryClickEvent event) {
		try {
			if (event.getInventory().getHolder() instanceof PluginInventory pluginInventory) {
				pluginInventory.whenClicked(event);
			} else if (event.getInventory().getHolder() instanceof CrafterInventory.CrafterHolder holder) {
				holder.gui().handleClick(event);
			}
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error handling InventoryClickEvent for inventory holder: " + event.getInventory().getHolder(), e);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
	public void onInventoryDrag(InventoryDragEvent event) {
		try {
			if (event.getInventory().getHolder() instanceof CrafterInventory.CrafterHolder holder) {
				holder.gui().handleDrag(event);
			}
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error handling InventoryDragEvent for inventory holder: " + event.getInventory().getHolder(), e);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
	public void onInventoryMoveItem(InventoryMoveItemEvent event) {
		if (event.getSource().getHolder() instanceof CrafterInventory.CrafterHolder
				|| event.getDestination().getHolder() instanceof CrafterInventory.CrafterHolder) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onInventoryClose(InventoryCloseEvent event) {
		if (event.getInventory().getHolder() instanceof CrafterInventory.CrafterHolder holder) {
			holder.gui().handleClose(event);
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
	public void onPlayerDropItem(PlayerDropItemEvent event) {
		CrafterInventory session = CrafterInventory.sessionFor(event.getPlayer().getUniqueId());
		if (session != null) {
			session.handleDrop(event);
		}
	}
}
