package org.nguyendevs.suddendeath.core.schedule;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Single main-thread heartbeat that dispatches all registered periodic tickers.
 * Replaces dozens of independent {@code runTaskTimer} calls: buckets are grouped
 * by period so each tick only inspects the periods that fire.
 */
public final class TickDirector {

    public static final class Registration {
        private final int period;
        private final int offset;
        private final Runnable action;
        private final AtomicBoolean active = new AtomicBoolean(true);
        private long lastErrorLogTick = Long.MIN_VALUE;

        private Registration(int period, int offset, Runnable action) {
            this.period = period;
            this.offset = offset;
            this.action = action;
        }

        public int period() {
            return period;
        }

        public boolean isActive() {
            return active.get();
        }

        public void unregister() {
            active.set(false);
        }
    }

    private final JavaPlugin plugin;
    private final Map<Integer, List<Registration>> buckets = new ConcurrentHashMap<>();
    private BukkitTask task;
    private long currentTick;

    public TickDirector(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) {
            return;
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        buckets.values().forEach(List::clear);
        buckets.clear();
    }

    public long currentTick() {
        return currentTick;
    }

    public Map<Integer, Integer> registrationCounts() {
        Map<Integer, Integer> counts = new java.util.TreeMap<>();
        buckets.forEach((period, registrations) -> {
            int active = 0;
            for (Registration registration : registrations) {
                if (registration.isActive()) {
                    active++;
                }
            }
            if (active > 0) {
                counts.put(period, active);
            }
        });
        return counts;
    }

    public Registration every(int periodTicks, Runnable action) {
        return every(periodTicks, 0, action);
    }

    public Registration every(int periodTicks, int offsetTicks, Runnable action) {
        if (periodTicks <= 0) {
            throw new IllegalArgumentException("periodTicks must be > 0");
        }
        Registration registration = new Registration(periodTicks, Math.floorMod(offsetTicks, periodTicks), action);
        buckets.computeIfAbsent(periodTicks, key -> new CopyOnWriteArrayList<>()).add(registration);
        return registration;
    }

    private void tickAll() {
        currentTick++;
        for (Map.Entry<Integer, List<Registration>> bucket : buckets.entrySet()) {
            int period = bucket.getKey();
            List<Registration> registrations = bucket.getValue();
            if (registrations.isEmpty()) {
                continue;
            }
            for (Registration registration : registrations) {
                if (!registration.active.get()) {
                    continue;
                }
                if (Math.floorMod(currentTick + registration.offset, period) != 0) {
                    continue;
                }
                try {
                    registration.action.run();
                } catch (Throwable error) {
                    if (currentTick - registration.lastErrorLogTick >= 1200) {
                        registration.lastErrorLogTick = currentTick;
                        if (plugin != null) {
                            plugin.getLogger().log(Level.WARNING,
                                    "Error in scheduled ticker (period=" + period + " ticks)", error);
                        }
                    }
                }
            }
        }
    }
}
