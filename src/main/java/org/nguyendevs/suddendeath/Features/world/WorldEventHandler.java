package org.nguyendevs.suddendeath.Features.world;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Managers.EventManager.WorldStatus;
import org.nguyendevs.suddendeath.core.schedule.TickDirector;

import java.util.Random;
import java.util.logging.Level;

public abstract class WorldEventHandler implements Listener, StatusRetriever {
	private static final Random RANDOM = new Random();
	protected final World world;
	protected final WorldStatus status;
	private TickDirector.Registration heartbeat;

	protected WorldEventHandler(World world, int tick, WorldStatus status) {
		if (world == null || status == null) {
			throw new IllegalArgumentException("World and status cannot be null");
		}
		this.world = world;
		this.status = status;

		try {
			this.heartbeat = SuddenDeath.getInstance().getTickDirector().every(tick, 20, this::run);
			Bukkit.getPluginManager().registerEvents(this, SuddenDeath.getInstance());
		} catch (IllegalStateException e) {
			SuddenDeath.getInstance().getLogger().log(Level.SEVERE,
					"Failed to initialize WorldEventHandler for world: " + world.getName(), e);
		}
	}

	public World getWorld() {
		return world;
	}

	@Override
	public WorldStatus status() {
		return status;
	}

	public abstract void run();

	public void close() {
		if (heartbeat != null) {
			heartbeat.unregister();
			heartbeat = null;
		}
		HandlerList.unregisterAll(this);
	}

	protected static Random getRandom() {
		return RANDOM;
	}
}
