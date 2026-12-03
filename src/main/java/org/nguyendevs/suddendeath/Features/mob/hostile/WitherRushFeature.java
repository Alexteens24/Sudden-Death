package org.nguyendevs.suddendeath.Features.mob.hostile;

import org.bukkit.*;
import org.bukkit.entity.Creature;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.nguyendevs.suddendeath.Features.base.AbstractFeature;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.Utils.Utils;
import org.nguyendevs.suddendeath.core.schedule.EffectQueue;
import org.nguyendevs.suddendeath.core.track.EntityRegistry;

import java.util.logging.Level;

public class WitherRushFeature extends AbstractFeature {

    @Override
    public String getName() {
        return "Wither Rush";
    }

    @Override
    protected void onEnable() {
        registerTicker(120, this::rushLoop);
    }

    private void rushLoop() {
        try {
            EntityRegistry registry = plugin.getEntityRegistry();
            if (registry == null) return;
            for (World world : Bukkit.getWorlds()) {
                if (!Feature.WITHER_RUSH.isEnabled(world))
                    continue;
                registry.forEach(EntityType.WITHER_SKELETON, world, entity -> {
                    WitherSkeleton ws = (WitherSkeleton) entity;
                    if (ws.getTarget() instanceof Player player) {
                        if (Math.random() * 100 <= Feature.WITHER_RUSH.getDouble("chance-percent")) {
                            performRush(ws, player);
                        }
                    }
                });
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in WitherRush", e);
        }
    }

    private void performRush(Creature witherSkeleton, Player target) {
        double damage = Feature.WITHER_RUSH.getDouble("damage");

        witherSkeleton.getWorld().playSound(witherSkeleton.getLocation(), Sound.ENTITY_WITHER_SPAWN, 4.0f, 2.0f);
        witherSkeleton.removePotionEffect(PotionEffectType.SLOWNESS);
        witherSkeleton.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 255));

        EffectQueue queue = plugin.getEffectQueue();
        if (queue == null) {
            return;
        }

        double[] ticks = { 0 };
        queue.schedule(1, 80, handle -> {
            if (witherSkeleton.isDead() || witherSkeleton.getHealth() <= 0) {
                handle.cancel();
                return;
            }

            ticks[0] += Math.PI / 20;
            Location loc = witherSkeleton.getLocation();

            for (int j = 0; j < 2; j++) {
                loc.getWorld().spawnParticle(Particle.LARGE_SMOKE,
                        loc.clone().add(Math.cos(j * Math.PI + ticks[0]), 2.2, Math.sin(j * Math.PI + ticks[0])), 0);
            }

            if (ticks[0] >= Math.PI) {
                Location start = witherSkeleton.getLocation().add(0, 1, 0);
                Vector direction = target.getLocation().add(0, 1, 0).toVector()
                        .subtract(start.toVector());

                for (double j = 0; j < 1; j += 0.03) {
                    start.getWorld().spawnParticle(Particle.LARGE_SMOKE,
                            start.clone().add(direction.getX() * j, direction.getY() * j, direction.getZ() * j), 0);
                }

                witherSkeleton.getWorld().playSound(witherSkeleton.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP,
                        2.0f, 0.0f);
                witherSkeleton.teleport(target.getLocation());
                Utils.damage(target, damage, true);

                handle.cancel();
            }
        });
    }
}