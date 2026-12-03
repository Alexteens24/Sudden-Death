package org.nguyendevs.suddendeath.core.schedule;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TickDirectorTest {

    private static void tick(TickDirector director) throws Exception {
        Method tickAll = TickDirector.class.getDeclaredMethod("tickAll");
        tickAll.setAccessible(true);
        tickAll.invoke(director);
    }

    @Test
    void firesOnPeriodAndHonoursOffset() throws Exception {
        TickDirector director = new TickDirector(null);
        AtomicInteger base = new AtomicInteger();
        AtomicInteger offset = new AtomicInteger();

        director.every(4, base::incrementAndGet);
        director.every(4, 2, offset::incrementAndGet);

        for (int i = 0; i < 8; i++) {
            tick(director);
        }

        assertEquals(2, base.get(), "offset 0 ticker should fire at ticks 4 and 8");
        assertEquals(2, offset.get(), "offset 2 ticker should fire at ticks 2 and 6");
    }

    @Test
    void errorInOneTickerDoesNotStopOthers() throws Exception {
        TickDirector director = new TickDirector(null);
        AtomicInteger healthy = new AtomicInteger();

        director.every(1, () -> {
            throw new IllegalStateException("boom");
        });
        director.every(1, healthy::incrementAndGet);

        tick(director);
        tick(director);

        assertEquals(2, healthy.get());
    }

    @Test
    void unregisterStopsTicker() throws Exception {
        TickDirector director = new TickDirector(null);
        AtomicInteger counter = new AtomicInteger();

        TickDirector.Registration registration = director.every(2, counter::incrementAndGet);
        tick(director);
        tick(director);
        registration.unregister();
        tick(director);
        tick(director);

        assertEquals(1, counter.get());
    }
}
