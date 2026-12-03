package org.nguyendevs.suddendeath.Features.mob.hostile;

import org.bukkit.*;
import org.bukkit.entity.CaveSpider;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Spider;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.nguyendevs.suddendeath.Features.base.AbstractFeature;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.Utils.NoInteractItemEntity;
import org.nguyendevs.suddendeath.Utils.Utils;
import org.nguyendevs.suddendeath.core.schedule.EffectQueue;
import org.nguyendevs.suddendeath.core.track.EntityRegistry;

import java.util.logging.Level;

public class SpiderFeatures extends AbstractFeature {

    private static final int[][] OFFSETS = {
            {-1,-1,-1},{-1,-1,0},{-1,-1,1},{-1,0,-1},{-1,0,0},{-1,0,1},{-1,1,-1},{-1,1,0},{-1,1,1},
            {0,-1,-1},{0,-1,0},{0,-1,1},{0,0,-1},{0,0,1},{0,1,-1},{0,1,0},{0,1,1},
            {1,-1,-1},{1,-1,0},{1,-1,1},{1,0,-1},{1,0,0},{1,0,1},{1,1,-1},{1,1,0},{1,1,1}
    };

    @Override
    public String getName() {
        return "Spider Features";
    }

    @Override
    protected void onEnable() {
        registerTicker(40, this::spiderLoop);
        registerTicker(40, this::caveSpiderLoop);
    }

    private void spiderLoop() {
        try {
            EntityRegistry registry = plugin.getEntityRegistry();
            if (registry == null) return;
            for (World world : Bukkit.getWorlds()) {
                if (!Feature.ANGRY_SPIDERS.isEnabled(world) && !Feature.LEAPING_SPIDERS.isEnabled(world)) continue;
                registry.forEach(EntityType.SPIDER, world, entity -> {
                    Spider spider = (Spider) entity;
                    if (spider.getTarget() instanceof Player) loop3s_spider(spider);
                });
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in Spider loop task", e);
        }
    }

    private void caveSpiderLoop() {
        try {
            EntityRegistry registry = plugin.getEntityRegistry();
            if (registry == null) return;
            for (World world : Bukkit.getWorlds()) {
                if (!Feature.SPIDER_WEB.isEnabled(world)) continue;
                registry.forEach(EntityType.CAVE_SPIDER, world, entity -> {
                    CaveSpider caveSpider = (CaveSpider) entity;
                    if (caveSpider.getTarget() instanceof Player) applyCaveSpiderWeb(caveSpider);
                });
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in Cave Spider Web task", e);
        }
    }

    private void loop3s_spider(Spider spider) {
        if (spider == null || spider.getHealth() <= 0 || !(spider.getTarget() instanceof Player target)) return;
        if (!target.getWorld().equals(spider.getWorld())) return;

        try {
            if (Feature.ANGRY_SPIDERS.isEnabled(spider) && RANDOM.nextDouble() < 0.5) {
                double damage = Feature.ANGRY_SPIDERS.getDouble("damage");
                int duration = (int) (Feature.ANGRY_SPIDERS.getDouble("duration") * 20);
                int amplifier = (int) Feature.ANGRY_SPIDERS.getDouble("amplifier");

                spider.getWorld().playSound(spider.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1, 0);
                shootWebProjectile(spider.getLocation().add(0, 1, 0), target, 1.2, item -> item.getEntity().getNearbyEntities(1, 1, 1).stream()
                        .filter(e -> e instanceof Player)
                        .map(e -> (Player) e)
                        .findFirst()
                        .ifPresent(hitPlayer -> {
                            item.close();
                            hitPlayer.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, duration, amplifier));
                            Utils.damage(hitPlayer, damage, true);
                        }));
                return;
            }

            if (Feature.LEAPING_SPIDERS.isEnabled(spider)) {
                spider.getWorld().playSound(spider.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1, 0);
                spider.getWorld().spawnParticle(Particle.POOF, spider.getLocation(), 8, 0, 0, 0, 0.1);
                Vector direction = target.getEyeLocation().toVector()
                        .subtract(spider.getLocation().toVector()).multiply(0.3).setY(0.3);
                spider.setVelocity(direction);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in Spider loop for entity: " + spider.getUniqueId(), e);
        }
    }

    private void applyCaveSpiderWeb(CaveSpider spider) {
        if (spider == null || spider.getHealth() <= 0 || !(spider.getTarget() instanceof Player target)) return;
        if (!target.getWorld().equals(spider.getWorld())) return;

        try {
            double chance = Feature.SPIDER_WEB.getDouble("chance-percent") / 100.0;
            if (RANDOM.nextDouble() > chance) return;

            int shootAmount = (int) Feature.SPIDER_WEB.getDouble("amount-per-shoot");
            if (shootAmount <= 2) {
                shootSingleWeb(spider, target, shootAmount);
            } else {
                shootContinuousWebs(spider, target, shootAmount);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error applying Cave Spider Web", e);
        }
    }

    private void shootSingleWeb(CaveSpider spider, Player target, int amount) {
        spider.getWorld().playSound(spider.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1, 0);
        shootWebProjectile(spider.getLocation().add(0, 1, 0), target, 1.0, item -> item.getEntity().getNearbyEntities(1, 1, 1).stream()
                .filter(e -> e instanceof Player)
                .map(e -> (Player) e)
                .findFirst()
                .ifPresent(hitPlayer -> {
                    item.close();
                    placeCobwebsAroundPlayer(hitPlayer, amount);
                }));
    }

    private void shootContinuousWebs(CaveSpider spider, Player target, int totalAmount) {
        EffectQueue queue = plugin.getEffectQueue();
        if (queue == null) {
            return;
        }

        int[] shotsFired = { 0 };
        queue.schedule(3, totalAmount * 3 + 60, handle -> {
            if (shotsFired[0] >= totalAmount || spider.isDead() || !target.isOnline()) {
                handle.cancel();
                return;
            }
            try {
                spider.getWorld().playSound(spider.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1, 0);
                shootWebProjectile(spider.getLocation().add(0, 1, 0), target, 1.0, item -> item.getEntity().getNearbyEntities(1, 1, 1).stream()
                        .filter(e -> e instanceof Player)
                        .map(e -> (Player) e)
                        .findFirst()
                        .ifPresent(hitPlayer -> {
                            item.close();
                            placeCobwebsAroundPlayer(hitPlayer, 1);
                            shotsFired[0]++;
                        }));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Error shooting continuous web", e);
            }
        });
    }

    @FunctionalInterface
    private interface WebHitHandler {
        void onTick(NoInteractItemEntity item);
    }

    private void shootWebProjectile(Location origin, Player target, double speed, WebHitHandler onTick) {
        NoInteractItemEntity item = new NoInteractItemEntity(origin, new ItemStack(Material.COBWEB));
        item.getEntity().setVelocity(
                target.getLocation().add(0, 1, 0).subtract(origin).toVector().normalize().multiply(speed));

        EffectQueue queue = plugin.getEffectQueue();
        if (queue == null) {
            item.close();
            return;
        }

        int[] ti = { 0 };
        queue.schedule(1, 80, handle -> {
            try {
                ti[0]++;
                if (ti[0] > 60 || item.getEntity().isDead()) {
                    item.close();
                    handle.cancel();
                    return;
                }
                item.getEntity().getWorld().spawnParticle(Particle.CRIT, item.getEntity().getLocation(), 0);
                onTick.onTick(item);
                if (item.getEntity().isDead()) {
                    handle.cancel();
                }
            } catch (Exception e) {
                item.close();
                handle.cancel();
            }
        });
    }

    private void placeCobwebsAroundPlayer(Player player, int amount) {
        Location center = player.getLocation();
        int[] indices = new int[OFFSETS.length];
        for (int i = 0; i < indices.length; i++) indices[i] = i;
        for (int i = indices.length - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            int tmp = indices[j]; indices[j] = indices[i]; indices[i] = tmp;
        }

        int placed = 0;
        for (int idx : indices) {
            if (placed >= amount) break;
            int[] offset = OFFSETS[idx];
            Location loc = center.clone().add(offset[0], offset[1], offset[2]);
            if (loc.getBlock().getType() == Material.AIR) {
                loc.getBlock().setType(Material.COBWEB);
                loc.getWorld().playSound(loc, Sound.ENTITY_SPIDER_AMBIENT, 1.0f, 2.0f);
                placed++;
            }
        }

        player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(0, 1, 0),
                10, 0.5, 0.5, 0.5, 0, Material.COBWEB.createBlockData());
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1.0f, 2.0f);
    }
}