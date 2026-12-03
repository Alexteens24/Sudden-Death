package org.nguyendevs.suddendeath.core.schedule;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class EffectQueueTest {

    private static void tick(EffectQueue queue) throws Exception {
        Method tick = EffectQueue.class.getDeclaredMethod("tick");
        tick.setAccessible(true);
        tick.invoke(queue);
    }

    @Test
    void runsEachPeriodAndTerminatesAtTtl() throws Exception {
        AtomicLong clock = new AtomicLong();
        EffectQueue queue = new EffectQueue(clock::get, Long.MAX_VALUE);
        AtomicInteger runs = new AtomicInteger();

        queue.schedule(2, 7, handle -> runs.incrementAndGet());

        for (long t = 0; t <= 10; t++) {
            clock.set(t);
            tick(queue);
        }

        assertEquals(4, runs.get(), "period 2 with ttl 7 should run at ticks 0, 2, 4 and 6");
        assertEquals(0, queue.size());
    }

    @Test
    void cancelStopsAndRemovesEffect() throws Exception {
        AtomicLong clock = new AtomicLong();
        EffectQueue queue = new EffectQueue(clock::get, Long.MAX_VALUE);
        AtomicInteger runs = new AtomicInteger();

        EffectQueue.EffectHandle handle = queue.schedule(1, 100, h -> runs.incrementAndGet());
        assertNotNull(handle);
        tick(queue);
        assertEquals(1, runs.get());

        handle.cancel();
        clock.set(1);
        tick(queue);

        assertEquals(1, runs.get());
        assertEquals(0, queue.size());
    }

    @Test
    void scheduleOnceRunsExactlyOnce() throws Exception {
        AtomicLong clock = new AtomicLong();
        EffectQueue queue = new EffectQueue(clock::get, Long.MAX_VALUE);
        AtomicInteger runs = new AtomicInteger();

        queue.scheduleOnce(50, runs::incrementAndGet);
        for (long t = 0; t < 5; t++) {
            clock.set(t);
            tick(queue);
        }

        assertEquals(1, runs.get());
        assertEquals(0, queue.size());
    }

    @Test
    void fullQueueDropsNewEffects() {
        AtomicLong clock = new AtomicLong();
        EffectQueue queue = new EffectQueue(clock::get, Long.MAX_VALUE);
        queue.setMaxEffects(1);

        assertNotNull(queue.schedule(1, 10, handle -> {
        }));
        assertNull(queue.schedule(1, 10, handle -> {
        }));
    }

    @Test
    void failingEffectDoesNotBreakOthers() throws Exception {
        AtomicLong clock = new AtomicLong();
        EffectQueue queue = new EffectQueue(clock::get, Long.MAX_VALUE);
        AtomicInteger healthy = new AtomicInteger();

        queue.schedule(1, 10, handle -> {
            throw new IllegalStateException("boom");
        });
        queue.schedule(1, 10, handle -> healthy.incrementAndGet());

        clock.set(0);
        tick(queue);
        clock.set(1);
        tick(queue);

        assertEquals(2, healthy.get());
    }

    @Test
    void effectMayScheduleAnotherEffect() throws Exception {
        AtomicLong clock = new AtomicLong();
        EffectQueue queue = new EffectQueue(clock::get, Long.MAX_VALUE);
        AtomicInteger childRuns = new AtomicInteger();

        queue.schedule(1, 5, handle -> {
            handle.cancel();
            queue.schedule(1, 10, child -> {
                child.cancel();
                childRuns.incrementAndGet();
            });
        });

        clock.set(0);
        tick(queue);
        assertEquals(0, childRuns.get(), "child must not run in the same tick");

        clock.set(1);
        tick(queue);
        assertEquals(1, childRuns.get());
        assertEquals(0, queue.size());
    }
}
