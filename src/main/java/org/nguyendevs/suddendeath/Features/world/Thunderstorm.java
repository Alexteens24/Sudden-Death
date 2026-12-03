package org.nguyendevs.suddendeath.Features.world;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.nguyendevs.suddendeath.Hook.CustomFlag;
import org.nguyendevs.suddendeath.Managers.EventManager.WorldStatus;
import org.nguyendevs.suddendeath.SuddenDeath;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.core.schedule.EffectQueue;

import java.util.logging.Level;

public class Thunderstorm extends WorldEventHandler {

	private static final double LIGHTNING_PROBABILITY = 0.35;
	private static final int WEATHER_DURATION_TICKS = 200;
	private static final double PARTICLE_OFFSET = 0.5;
	private static final double KNOCKBACK_MULTIPLIER = 3.0;
	private static final double KNOCKBACK_Y = 1.0;
	private static final int PARTICLE_COUNT = 128;
	private static final int SECONDARY_PARTICLE_COUNT = 16;

	public Thunderstorm(World world) {
		super(world, 4 * 20, WorldStatus.THUNDER_STORM);
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onEntityDamage(EntityDamageEvent event) {
		if (event.getCause() != EntityDamageEvent.DamageCause.LIGHTNING) return;
		if (!event.getEntity().getWorld().equals(getWorld())) return;
		if (!(event.getEntity() instanceof Player player)) return;
		if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) return;

		try {
			if (!SuddenDeath.getInstance().getWorldGuard().isFlagAllowed(player, CustomFlag.SDS_EVENT)) return;
			double damageMultiplier = 1 + (Feature.THUNDERSTORM.getDouble("damage-percent") / 100.0);
			event.setDamage(event.getDamage() * damageMultiplier);
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error applying damage multiplier for thunderstorm in world: " + getWorld().getName(), e);
		}
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onLightningStrike(LightningStrikeEvent event) {
		if (!event.getWorld().equals(getWorld())) return;

		try {
			LightningStrike strike = event.getLightning();
			Location strikeLocation = strike.getLocation();

			if (!SuddenDeath.getInstance().getWorldGuard()
					.isFlagAllowedAtLocation(strikeLocation, CustomFlag.SDS_EVENT)) return;

			World world = strike.getWorld();
			world.spawnParticle(Particle.SMOKE, strikeLocation, PARTICLE_COUNT, 0, 0, 0, 0.6);
			world.spawnParticle(Particle.SMOKE, strikeLocation, SECONDARY_PARTICLE_COUNT, 2, 1, 2, 0);

			for (Entity entity : strike.getNearbyEntities(6, 3, 6)) {
				if (entity instanceof Player player &&
						(player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR)) continue;

				entity.setVelocity(entity.getLocation().toVector()
						.subtract(strikeLocation.toVector())
						.normalize()
						.multiply(KNOCKBACK_MULTIPLIER)
						.setY(KNOCKBACK_Y));
			}
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.WARNING,
					"Error handling lightning strike in world: " + getWorld().getName(), e);
		}
	}

	@Override
	public void run() {
		try {
			getWorld().setStorm(true);
			getWorld().setWeatherDuration(WEATHER_DURATION_TICKS);

			for (Player player : getWorld().getPlayers()) {
				if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) continue;
				if (!SuddenDeath.getInstance().getWorldGuard().isFlagAllowed(player, CustomFlag.SDS_EVENT)) continue;
				if (getRandom().nextDouble() >= LIGHTNING_PROBABILITY) continue;

				Location playerLoc = player.getLocation();
				double offsetX = getRandom().nextDouble() * 10 - 5;
				double offsetZ = getRandom().nextDouble() * 10 - 5;
				Location strikeTarget = playerLoc.clone().add(offsetX, 0, offsetZ);
				if (!getWorld().isChunkLoaded(strikeTarget.getBlockX() >> 4, strikeTarget.getBlockZ() >> 4)) continue;
				Location strikeLoc = getWorld().getHighestBlockAt(strikeTarget).getLocation();
				startLightningEffect(strikeLoc);
			}
		} catch (Exception e) {
			SuddenDeath.getInstance().getLogger().log(Level.SEVERE,
					"Error running thunderstorm task in world: " + getWorld().getName(), e);
		}
	}

	private void startLightningEffect(Location strikeLocation) {
		EffectQueue queue = SuddenDeath.getInstance().getEffectQueue();
		if (queue == null) {
			return;
		}
		Location origin = strikeLocation.clone();
		double[] angle = { 0 };
		queue.schedule(1, 60, handle -> {
			angle[0] += Math.PI / 16;
			Location effectLoc = origin.clone()
					.add(PARTICLE_OFFSET + Math.cos(angle[0]), 1, PARTICLE_OFFSET + Math.sin(angle[0]));

			World effectWorld = effectLoc.getWorld();
			if (effectWorld == null) {
				handle.cancel();
				return;
			}

			effectWorld.spawnParticle(Particle.SMOKE, effectLoc, 0, 0, 0, 0, 0);
			effectWorld.spawnParticle(Particle.FIREWORK, effectLoc, 0, 0, 0, 0, 0);
			effectWorld.playSound(effectLoc, Sound.BLOCK_GLASS_BREAK, 2, 2);

			if (angle[0] > Math.PI * 2) {
				effectWorld.strikeLightning(origin.clone());
				handle.cancel();
			}
		});
	}
}