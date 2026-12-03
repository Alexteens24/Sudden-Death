package org.nguyendevs.suddendeath.Features.mob.hostile;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.nguyendevs.suddendeath.Features.base.AbstractFeature;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.Utils.Utils;
import org.nguyendevs.suddendeath.core.schedule.EffectQueue;
import org.nguyendevs.suddendeath.core.track.EntityRegistry;

import java.util.logging.Level;

public class HomingFlameBarrageFeature extends AbstractFeature {

    @Override
    public String getName() {
        return "Homing Flame Barrage";
    }

    @Override
    protected void onEnable() {
        registerTicker(100, this::barrageLoop);
    }

    private void barrageLoop() {
        try {
            EntityRegistry registry = plugin.getEntityRegistry();
            if (registry == null) return;
            for (World world : Bukkit.getWorlds()) {
                if (!Feature.HOMING_FLAME_BARRAGE.isEnabled(world)) continue;
                registry.forEach(EntityType.BLAZE, world, entity -> {
                    Blaze blaze = (Blaze) entity;
                    if (blaze.getTarget() instanceof Player) {
                        applyBarrage(blaze);
                    }
                });
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in HomingFlameBarrage task", e);
        }
    }

    private void applyBarrage(Blaze blaze) {
        if (blaze == null || blaze.getHealth() <= 0 || !(blaze.getTarget() instanceof Player target)) return;
        if (!target.getWorld().equals(blaze.getWorld())) return;

        try {
            double chance = Feature.HOMING_FLAME_BARRAGE.getDouble("chance-percent") / 100.0;
            if (RANDOM.nextDouble() > chance) return;

            int amount = (int) Feature.HOMING_FLAME_BARRAGE.getDouble("shoot-amount");
            double damage = Feature.HOMING_FLAME_BARRAGE.getDouble("damage");

            blaze.getWorld().playSound(blaze.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.8f);
            Location blazeEyeLoc = blaze.getLocation().add(0, 1.2, 0);
            Vector initialDirection = target.getLocation().add(0, 1, 0).subtract(blazeEyeLoc).toVector().normalize();

            double[] angles = new double[amount];
            for (int i = 0; i < amount; i++) angles[i] = (2 * Math.PI / amount) * i;

            EffectQueue queue = plugin.getEffectQueue();
            if (queue == null) {
                return;
            }

            int[] beamCount = { 0 };
            queue.schedule(5, amount * 5 + 60, handle -> {
                try {
                    if (beamCount[0] >= amount || blaze.isDead() || !target.isOnline()) {
                        handle.cancel();
                        return;
                    }

                    double angle = angles[beamCount[0]];
                    Vector beamDirection = initialDirection.clone();
                    double cosAngle = Math.cos(angle);
                    double sinAngle = Math.sin(angle);
                    double y = beamDirection.getY() * cosAngle - beamDirection.getZ() * sinAngle;
                    double z = beamDirection.getY() * sinAngle + beamDirection.getZ() * cosAngle;
                    beamDirection.setY(y).setZ(z);

                    try {
                        Sound breezeSound = Sound.valueOf("ENTITY_BREEZE_IDLE_AIR");
                        target.getWorld().playSound(target.getLocation(), breezeSound, 1.0f, 1.5f);
                    } catch (IllegalArgumentException | NullPointerException ignored) {
                        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 2.0f, 0.1f);
                    }

                    shootHomingBeam(blazeEyeLoc, beamDirection, target, damage);
                    beamCount[0]++;
                } catch (Exception e) {
                    handle.cancel();
                }
            });
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error applying Homing Flame Barrage", e);
        }
    }

    private void shootHomingBeam(Location start, Vector direction, Player target, double damage) {
        final int maxTicks = 80;
        Location currentLoc = start.clone();
        Vector initialVelocity = direction.clone().multiply(0.5);

        EffectQueue queue = plugin.getEffectQueue();
        if (queue == null) {
            return;
        }

        int[] ticks = { 0 };
        queue.schedule(1, maxTicks + 20, handle -> {
            try {
                if (ticks[0] >= maxTicks || !target.isOnline()) {
                    handle.cancel();
                    return;
                }

                if (ticks[0] < 10) {
                    currentLoc.add(initialVelocity);
                } else {
                    Location targetLoc = target.getLocation().add(0, 1, 0);
                    Vector dir = targetLoc.subtract(currentLoc).toVector().normalize();
                    currentLoc.add(dir.multiply(0.8));
                }

                currentLoc.getWorld().spawnParticle(Particle.FLAME, currentLoc, 1, 0, 0, 0, 0);

                if (currentLoc.distanceSquared(target.getLocation().add(0, 1, 0)) < 1.0) {
                    if (!Utils.hasCreativeGameMode(target)) {
                        Utils.damage(target, damage, true);
                        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_BLAZE_HURT, 1.0f, 0.5f);
                        target.getWorld().spawnParticle(Particle.FLAME, target.getLocation().add(0, 1, 0), 10, 0.3, 0.3, 0.3, 0.05);
                    }
                    handle.cancel();
                    return;
                }

                ticks[0]++;
            } catch (Exception e) {
                handle.cancel();
            }
        });
    }
}