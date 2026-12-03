package org.nguyendevs.suddendeath.core.track;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Main-thread index of living entities by type. Replaces full-world
 * {@code getEntitiesByClass} scans in periodic feature loops.
 */
public final class EntityRegistry implements Listener {

	private final Map<UUID, EntityType> tracked = new ConcurrentHashMap<>();
	private final Map<EntityType, Set<UUID>> byType = new ConcurrentHashMap<>();

	public EntityRegistry(JavaPlugin plugin) {
		if (plugin != null) {
			Bukkit.getPluginManager().registerEvents(this, plugin);
		}
		for (World world : Bukkit.getWorlds()) {
			world.getEntities().forEach(this::track);
		}
	}

	public void track(Entity entity) {
		if (!(entity instanceof LivingEntity))
			return;
		EntityType type = entity.getType();
		tracked.put(entity.getUniqueId(), type);
		byType.computeIfAbsent(type, t -> ConcurrentHashMap.newKeySet()).add(entity.getUniqueId());
	}

	public void untrack(Entity entity) {
		untrack(entity.getUniqueId());
	}

	public void untrack(UUID id) {
		EntityType type = tracked.remove(id);
		if (type == null)
			return;
		Set<UUID> ids = byType.get(type);
		if (ids != null)
			ids.remove(id);
	}

	public void forEach(EntityType type, World world, Consumer<Entity> action) {
		Set<UUID> ids = byType.get(type);
		if (ids == null || ids.isEmpty())
			return;
		UUID worldId = world.getUID();
		for (UUID id : ids) {
			Entity entity = Bukkit.getEntity(id);
			if (entity == null || entity.isDead()) {
				untrack(id);
				continue;
			}
			if (!entity.getWorld().getUID().equals(worldId))
				continue;
			action.accept(entity);
		}
	}

	public int size(EntityType type) {
		Set<UUID> ids = byType.get(type);
		return ids == null ? 0 : ids.size();
	}

	public int totalTracked() {
		return tracked.size();
	}

	public void clear() {
		tracked.clear();
		byType.clear();
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCreatureSpawn(CreatureSpawnEvent event) {
		track(event.getEntity());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntityAddToWorld(EntityAddToWorldEvent event) {
		track(event.getEntity());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntityRemoveFromWorld(EntityRemoveFromWorldEvent event) {
		untrack(event.getEntity().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntityDeath(EntityDeathEvent event) {
		untrack(event.getEntity().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntitiesLoad(EntitiesLoadEvent event) {
		event.getEntities().forEach(this::track);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntitiesUnload(EntitiesUnloadEvent event) {
		event.getEntities().forEach(this::untrack);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onWorldLoad(WorldLoadEvent event) {
		event.getWorld().getEntities().forEach(this::track);
	}
}
