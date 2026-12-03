package org.nguyendevs.suddendeath.Features.mob.hostile;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;
import org.nguyendevs.suddendeath.Features.base.AbstractFeature;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.Utils.NoInteractItemEntity;
import org.nguyendevs.suddendeath.Utils.Utils;
import org.nguyendevs.suddendeath.core.schedule.EffectQueue;
import org.nguyendevs.suddendeath.core.track.EntityRegistry;

import java.util.UUID;
import java.util.logging.Level;

public class WitherMachineGunFeature extends AbstractFeature {

    @Override
    public String getName() {
        return "Wither MachineGun";
    }

    @Override
    protected void onEnable() {
        registerTicker(120, this::machineGunLoop);
    }

    private void machineGunLoop() {
        try {
            EntityRegistry registry = plugin.getEntityRegistry();
            if (registry == null) return;
            for (World world : Bukkit.getWorlds()) {
                if (!Feature.WITHER_MACHINEGUN.isEnabled(world))
                    continue;
                registry.forEach(EntityType.WITHER_SKELETON, world, entity -> {
                    WitherSkeleton ws = (WitherSkeleton) entity;
                    if (ws.getTarget() instanceof Player player) {
                        if (Math.random() * 100 <= Feature.WITHER_MACHINEGUN.getDouble("chance-percent")) {
                            performMachineGun(ws, player);
                        }
                    }
                });
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in WitherMachineGun", e);
        }
    }

    private void performMachineGun(Creature witherSkeleton, Player target) {
        double damage = Feature.WITHER_MACHINEGUN.getDouble("damage");

        EffectQueue queue = plugin.getEffectQueue();
        if (queue == null) {
            return;
        }

        int[] volleys = { 0 };
        queue.schedule(3, 60, volleyHandle -> {
            if (volleys[0]++ >= 4 || witherSkeleton.isDead()) {
                volleyHandle.cancel();
                return;
            }

            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_SKELETON_DEATH, 1.0F, 2.0F);

            ItemStack stack = new ItemStack(Material.COAL);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.displayName(Component.text("SUDDEN_DEATH:" + UUID.randomUUID()));
                stack.setItemMeta(meta);
            }

            NoInteractItemEntity item = new NoInteractItemEntity(
                    witherSkeleton.getLocation().add(0, 1, 0), stack);

            Vector velocity = target.getLocation().add(0, 2, 0).toVector()
                    .subtract(witherSkeleton.getLocation().add(0, 1, 0).toVector())
                    .normalize().multiply(2);

            item.getEntity().setVelocity(velocity);

            int[] ticks = { 0 };
            queue.schedule(1, 40, handle -> {
                ticks[0]++;
                Item entityItem = item.getEntity();

                if (ticks[0] >= 20 || entityItem.isDead()) {
                    item.close();
                    handle.cancel();
                    return;
                }

                entityItem.getWorld().spawnParticle(Particle.SMOKE, entityItem.getLocation(), 0);

                for (Entity nearby : entityItem.getNearbyEntities(1.3, 1.3, 1.3)) {
                    if (nearby instanceof Player player) {
                        item.close();
                        Utils.damage(player, damage, true);
                        handle.cancel();
                        return;
                    }
                }
            });
        });
    }
}