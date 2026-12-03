package org.nguyendevs.suddendeath.core.schedule;

import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.logging.Level;

/**
 * Bounded queue for short-lived effect steps (trails, break animations, strike
 * visuals). Effects are driven by the {@link TickDirector} heartbeat, obey a
 * per-tick time budget and terminate by TTL or explicit cancellation instead of
 * spawning one Bukkit task per effect.
 */
public final class EffectQueue {

    public static final int MAX_EFFECTS = 512;
    public static final long DEFAULT_BUDGET_NANOS = 1_500_000L;

    public final class EffectHandle {
        private final EffectTask task;

        private EffectHandle(EffectTask task) {
            this.task = task;
        }

        public boolean isActive() {
            return !task.cancelled;
        }

        public void cancel() {
            task.cancelled = true;
        }
    }

    private static final class EffectTask {
        private final int periodTicks;
        private final int ttlTicks;
        private final Consumer<EffectHandle> action;
        private EffectHandle handle;
        private long startTick;
        private long nextTick;
        private volatile boolean cancelled;
        private boolean started;

        private EffectTask(int periodTicks, int ttlTicks, Consumer<EffectHandle> action) {
            this.periodTicks = periodTicks;
            this.ttlTicks = ttlTicks;
            this.action = action;
        }
    }

    private final LongSupplier clock;
    private final long budgetNanos;
    private final Plugin plugin;
    private final List<EffectTask> tasks = new ArrayList<>();
    private final List<EffectTask> pending = new ArrayList<>();
    private boolean ticking;
    private int maxEffects = MAX_EFFECTS;

    public EffectQueue(LongSupplier clock, long budgetNanos) {
        this(clock, budgetNanos, null);
    }

    public EffectQueue(LongSupplier clock, long budgetNanos, Plugin plugin) {
        this.clock = clock;
        this.budgetNanos = budgetNanos;
        this.plugin = plugin;
    }

    public EffectQueue(TickDirector director, Plugin plugin) {
        this(director::currentTick, DEFAULT_BUDGET_NANOS, plugin);
        director.every(1, this::tick);
    }

    public void setMaxEffects(int maxEffects) {
        this.maxEffects = Math.max(1, maxEffects);
    }

    public int size() {
        return tasks.size();
    }

    /**
     * Schedules a repeating effect. The task runs once per {@code periodTicks}
     * and is cancelled automatically after {@code ttlTicks}. The action may call
     * {@link EffectHandle#cancel()} on its handle to stop early.
     *
     * @return the handle, or {@code null} when the queue is full
     */
    public EffectHandle schedule(int periodTicks, int ttlTicks, Consumer<EffectHandle> action) {
        if (action == null || tasks.size() + pending.size() >= maxEffects) {
            return null;
        }
        EffectTask task = new EffectTask(Math.max(1, periodTicks), Math.max(1, ttlTicks), action);
        EffectHandle handle = new EffectHandle(task);
        task.handle = handle;
        if (ticking) {
            pending.add(task);
        } else {
            tasks.add(task);
        }
        return handle;
    }

    public EffectHandle scheduleOnce(int ttlTicks, Runnable action) {
        if (action == null) {
            return null;
        }
        return schedule(1, ttlTicks, handle -> {
            action.run();
            handle.cancel();
        });
    }

    public void clear() {
        tasks.clear();
        pending.clear();
    }

    private void tick() {
        if (!pending.isEmpty()) {
            tasks.addAll(pending);
            pending.clear();
        }
        if (tasks.isEmpty()) {
            return;
        }
        long now = clock.getAsLong();
        long deadline = System.nanoTime() + budgetNanos;
        ticking = true;
        try {
            Iterator<EffectTask> iterator = tasks.iterator();
            while (iterator.hasNext()) {
                EffectTask task = iterator.next();
                if (task.cancelled) {
                    iterator.remove();
                    continue;
                }
                if (!task.started) {
                    task.started = true;
                    task.startTick = now;
                    task.nextTick = now;
                }
                if (task.nextTick > now) {
                    continue;
                }
                try {
                    task.action.accept(task.handle);
                } catch (Exception e) {
                    task.cancelled = true;
                    logFailure(e);
                }
                if (task.cancelled) {
                    iterator.remove();
                    continue;
                }
                if (now - task.startTick + task.periodTicks >= task.ttlTicks) {
                    iterator.remove();
                    continue;
                }
                task.nextTick += task.periodTicks;
                if (System.nanoTime() > deadline) {
                    break;
                }
            }
        } finally {
            ticking = false;
            if (!pending.isEmpty()) {
                tasks.addAll(pending);
                pending.clear();
            }
        }
    }

    private void logFailure(Exception e) {
        if (plugin != null) {
            plugin.getLogger().log(Level.WARNING, "Error in queued effect", e);
        }
    }
}
