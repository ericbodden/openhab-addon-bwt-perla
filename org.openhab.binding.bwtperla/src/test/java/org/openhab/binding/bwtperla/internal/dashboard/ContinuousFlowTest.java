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
        assertEquals(START, flow.since());
        assertEquals(25, flow.litres(), 1e-9);
        assertFalse(flow.isLongerThan(3));
    }

    @Test
    void normalUseHasBreaks() {
        assertFalse(run(600, i -> i / 40 * 30).isLongerThan(0.5));
        assertFalse(run(600, i -> 5000).isLongerThan(0.5));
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
