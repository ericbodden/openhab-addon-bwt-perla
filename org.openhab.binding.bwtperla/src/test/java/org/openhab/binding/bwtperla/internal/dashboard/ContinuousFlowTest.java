package org.openhab.binding.bwtperla.internal.dashboard;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.IntToDoubleFunction;

import org.junit.jupiter.api.Test;

class ContinuousFlowTest {
    private static final long START = 1_800_000_000_000L;

    private static ContinuousFlow run(int minutes, IntToDoubleFunction litres) {
        ContinuousFlow flow = new ContinuousFlow();
        for (int i = 0; i <= minutes; i++) {
            flow.update(START + i * 60_000L, litres.applyAsDouble(i));
        }
        return flow;
    }

    @Test
    void aRunningToiletIsNoticed() {
        ContinuousFlow flow = run(125, i -> i / 5); // 12 litres an hour
        assertTrue(flow.isLongerThan(2));
        assertEquals(START + 4 * 60_000L, flow.since());
        assertEquals(25, flow.litres(), 1e-9);
        assertFalse(flow.isLongerThan(3));
    }

    @Test
    void normalUseHasBreaks() {
        assertFalse(run(600, i -> i / 40 * 30).isLongerThan(0.5));
        assertFalse(run(600, i -> 5000).isLongerThan(0.5));
    }

    @Test
    void aSmallLeakIsNoticed() {
        assertTrue(run(200, i -> i / 10).isLongerThan(2)); // 6 litres an hour
        assertTrue(run(200, i -> (i + i / 10 % 2) / 10).isLongerThan(2)); // the minute in which it is asked varies
    }

    @Test
    void breaksBetweenSeveralUsesCount() {
        // three minutes of water every 16 to 19 minutes, as by a washing machine or several showers, at any minute of the day
        for (int every = 15; every <= 19; every++) {
            for (int shift = 0; shift < every; shift++) {
                int period = every, offset = shift;
                assertFalse(run(600, i -> (i + offset) / period * 27 + Math.min((i + offset) % period, 3) * 9).isLongerThan(0.5));
            }
        }
    }

    @Test
    void itEndsWithTheWater() {
        assertEquals(0, run(180, i -> Math.min(i, 150)).since());
    }

    @Test
    void aRegenerationBeginsAgain() {
        ContinuousFlow flow = run(125, i -> i);
        flow.restart(START + 126 * 60_000L, 126);
        assertFalse(flow.isLongerThan(0.5));
    }
}
