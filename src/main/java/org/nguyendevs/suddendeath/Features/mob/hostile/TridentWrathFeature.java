package org.nguyendevs.suddendeath.Features.mob.hostile;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.util.Vector;
import org.nguyendevs.suddendeath.Features.base.AbstractFeature;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.Utils.Utils;
import org.nguyendevs.suddendeath.core.schedule.EffectQueue;
import org.nguyendevs.suddendeath.core.track.EntityRegistry;

import java.util.logging.Level;

public class TridentWrathFeature extends AbstractFeature {

    @Override
    public String getName() {
        return "Trident's Wrath";
    }

    @Override
    protected void onEnable() {
        registerTicker(100, this::drownedLoop);
    }

    private void drownedLoop() {
        try {
            EntityRegistry registry = plugin.getEntityRegistry();
            if (registry == null) return;
            for (World world : Bukkit.getWorlds()) {
                if (!Feature.TRIDENT_WRATH.isEnabled(world)) continue;
                registry.forEach(EntityType.DROWNED, world, entity -> {
                    Drowned drowned = (Drowned) entity;
                    if (drowned.getTarget() instanceof Player) applyTridentWrath(drowned);
                });
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in Drowned loop task", e);
        }
    }

    private void applyTridentWrath(Drowned drowned) {
        try {
            if (drowned.getHealth() <= 0) return;
            if (!(drowned.getTarget() instanceof Player target)) return;
            if (!target.getWorld().equals(drowned.getWorld())) return;
            if (drowned.getEquipment().getItemInMainHand().getType() != Material.TRIDENT) return;

            double chance = Feature.TRIDENT_WRATH.getDouble("chance-percent") / 100.0;
            if (RANDOM.nextDouble() > chance) return;

            int duration = (int) (Feature.TRIDENT_WRATH.getDouble("duration") * 20);
            double speed = Feature.TRIDENT_WRATH.getDouble("speed");

            drowned.getWorld().playSound(drowned.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1.0f, 1.0f);
            drowned.setPose(Pose.SPIN_ATTACK);

            EffectQueue queue = plugin.getEffectQueue();
            if (queue == null) {
                drowned.setPose(Pose.STANDING);
                return;
            }

            final Vector direction = target.getLocation().add(0, 1, 0)
                    .subtract(drowned.getLocation()).toVector().normalize();
            int[] ticks = { 0 };
            queue.schedule(1, duration + 40, handle -> {
                try {
                    if (ticks[0] >= duration || !drowned.isValid() || !target.isOnline() || drowned.isDead()) {
                        drowned.setPose(Pose.STANDING);
                        handle.cancel();
                        return;
                    }

                    Vector velocity = direction.clone().multiply(speed);
                    drowned.setVelocity(velocity);

                    drowned.getWorld().spawnParticle(Particle.BUBBLE_COLUMN_UP,
                            drowned.getLocation().add(0, 0.5, 0), 5, 0.3, 0.3, 0.3, 0.1);

                    if (drowned.getPose() != Pose.SPIN_ATTACK) drowned.setPose(Pose.SPIN_ATTACK);

                    if (drowned.getLocation().distanceSquared(target.getLocation()) < 2.5) {
                        if (!Utils.hasCreativeGameMode(target)) {
                            Utils.damage(target, Feature.TRIDENT_WRATH.getDouble("damage"), true);
                            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_HURT_DROWN, 1.0f, 1.0f);
                            target.getWorld().spawnParticle(Particle.SPLASH,
                                    target.getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.1);
                        }
                        drowned.setPose(Pose.STANDING);
                        handle.cancel();
                        return;
                    }

                    ticks[0]++;
                } catch (Exception e) {
                    drowned.setPose(Pose.STANDING);
                    handle.cancel();
                }
            });

        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error applying Trident Wrath", e);
        }
    }
}