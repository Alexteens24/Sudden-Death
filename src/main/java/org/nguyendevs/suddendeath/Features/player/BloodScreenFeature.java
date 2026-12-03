package org.nguyendevs.suddendeath.Features.player;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.nguyendevs.suddendeath.Features.base.AbstractFeature;
import org.nguyendevs.suddendeath.Utils.FadingType;
import org.nguyendevs.suddendeath.Utils.Feature;
import org.nguyendevs.suddendeath.Utils.Utils;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;

public class BloodScreenFeature extends AbstractFeature {

    private static final double MAX_BORDER_SIZE = 5.9999968E7;
    private static final int RENDER_PERIOD_TICKS = 4;
    private static final BlockData PARTICLE_BLOCK = Material.REDSTONE_BLOCK.createBlockData();

    private final Map<UUID, WorldBorder> activeBorders = new HashMap<>();

    @Override
    public String getName() {
        return "Blood Screen";
    }

    @Override
    protected void onEnable() {
        registerTicker(RENDER_PERIOD_TICKS, this::renderTick);
    }

    @Override
    protected void onDisable() {
        for (UUID playerId : activeBorders.keySet()) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                player.setWorldBorder(null);
            }
        }
        activeBorders.clear();
        plugin.getPlayers().clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        clearPlayer(event.getPlayer().getUniqueId());
    }

    private void renderTick() {
        Map<UUID, Integer> players = plugin.getPlayers();
        if (players.isEmpty()) {
            return;
        }
        try {
            double coefficient = Feature.BLOOD_SCREEN.getDouble("coefficient");
            double perRenderDecay = Math.pow(Math.max(coefficient, 0.0), RENDER_PERIOD_TICKS);

            Iterator<Map.Entry<UUID, Integer>> iterator = players.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Integer> entry = iterator.next();
                Player player = Bukkit.getPlayer(entry.getKey());

                if (player == null || !player.isOnline() || player.isDead()) {
                    iterator.remove();
                    clearPlayer(entry.getKey());
                    continue;
                }

                WorldBorder worldBorder = player.getWorld().getWorldBorder();
                double distanceToBorder = worldBorder.getSize() / 2.0 -
                        player.getLocation().distance(worldBorder.getCenter());
                int currentDistance = entry.getValue();

                sendRedScreenEffect(player, currentDistance);

                int newDistance = (int) (currentDistance * perRenderDecay);
                entry.setValue(newDistance);

                if (newDistance <= 0 || distanceToBorder >= currentDistance) {
                    iterator.remove();
                    clearPlayer(entry.getKey());
                }
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Error in BloodScreenFeature loop", e);
        }
    }

    private void clearPlayer(UUID playerId) {
        plugin.getPlayers().remove(playerId);
        WorldBorder border = activeBorders.remove(playerId);
        Player player = Bukkit.getPlayer(playerId);
        if (border != null && player != null) {
            player.setWorldBorder(null);
        }
    }

    private void sendRedScreenEffect(Player player, int warningDistance) {
        WorldBorder original = player.getWorld().getWorldBorder();
        double originalSize = original.getSize();

        if (originalSize < 1.0 || warningDistance <= 0) {
            return;
        }

        WorldBorder fakeBorder = activeBorders.get(player.getUniqueId());
        boolean created = fakeBorder == null;
        if (created) {
            fakeBorder = Bukkit.createWorldBorder();
        }
        fakeBorder.setSize(Math.max(1.0, Math.min(originalSize, MAX_BORDER_SIZE)));
        fakeBorder.setCenter(original.getCenter());
        fakeBorder.setDamageBuffer(original.getDamageBuffer());
        fakeBorder.setDamageAmount(original.getDamageAmount());
        fakeBorder.setWarningTime(original.getWarningTime());
        fakeBorder.setWarningDistance(warningDistance);
        player.setWorldBorder(fakeBorder);
        if (created) {
            activeBorders.put(player.getUniqueId(), fakeBorder);
        }
    }

    private void spawnBleedingParticles(Player player) {
        double offsetX = (RANDOM.nextDouble() - 0.5) * 0.4;
        double offsetY = 1.0 + (RANDOM.nextDouble() - 0.5) * 0.5;
        double offsetZ = (RANDOM.nextDouble() - 0.5) * 2.0;
        player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(offsetX, offsetY, offsetZ),
                30, PARTICLE_BLOCK);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getDamage() <= 0 || player.hasMetadata("NPC")) return;
        if (!Feature.BLOOD_SCREEN.isEnabled(player)) return;

        try {
            WorldBorder border = player.getWorld().getWorldBorder();
            double distance = border.getSize() / 2.0 - player.getLocation().distance(border.getCenter());

            if (distance <= 0) return;

            int fakeDistance = (int) (distance * Feature.BLOOD_SCREEN.getDouble("interval"));

            FadingType mode = FadingType.valueOf(Feature.BLOOD_SCREEN.getString("mode"));
            if (mode == FadingType.DAMAGE) {
                fakeDistance = (int) (fakeDistance * event.getDamage());
            } else if (mode == FadingType.HEALTH) {
                fakeDistance *= Math.max((int) (Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).getValue() - player.getHealth()), 1);
            }

            int finalDistance = Math.abs(fakeDistance);
            if (finalDistance <= 0) return;
            plugin.getPlayers().put(player.getUniqueId(), finalDistance);
            spawnBleedingParticles(player);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Error in BloodScreenFeature.onEntityDamage", e);
        }
    }
}
