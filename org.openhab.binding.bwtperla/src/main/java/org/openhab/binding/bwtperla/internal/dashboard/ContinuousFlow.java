package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Notices water that does not stop running: some water in every ten minutes. This is a hint, no protection against leaks.
 */
@NonNullByDefault
final class ContinuousFlow {
    static final long WINDOW = 10 * 60_000;
    private static final long TOO_LONG = 2 * WINDOW;

    private long start; // 0 = no water has been running
    private double startValue;
    private long windowStart;
    private double windowValue;
    private long last;
    private double lastValue;

    void update(long time, double litres) {
        if (last == 0 || time - last > TOO_LONG || time < last || litres < lastValue) {
            restart(time, litres);
            return;
        }
        last = time;
        lastValue = litres;
        if (time - windowStart >= WINDOW) {
            if (litres > windowValue) {
                if (start == 0) {
                    start = windowStart;
                    startValue = windowValue;
                }
            } else {
                start = 0;
            }
            windowStart = time;
            windowValue = litres;
        }
    }

    /** A regeneration uses water, too, so begin again */
    void restart(long time, double litres) {
        start = 0;
        windowStart = last = time;
        windowValue = lastValue = litres;
    }

    /** @return since when water has been running, 0 if it has not */
    long since() {
        return start;
    }

    double litres() {
        return start == 0 ? 0 : lastValue - startValue;
    }

    boolean isLongerThan(double hours) {
        return start != 0 && last - start >= hours * 3_600_000;
    }
}
