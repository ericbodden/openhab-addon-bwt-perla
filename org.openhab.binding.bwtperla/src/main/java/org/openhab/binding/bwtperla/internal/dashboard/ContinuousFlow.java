package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Notices water that does not stop running. The device only counts whole litres, so a small leak looks like a litre every
 * few minutes; breaks of up to ten minutes are therefore allowed. This is a hint, no protection against leaks.
 */
@NonNullByDefault
final class ContinuousFlow {
    /** Ten minutes, and one more as the device is only asked every minute */
    static final long BREAK = 11 * 60_000;

    private long start; // 0 = no water has been running
    private double startValue;
    private long lastRise;
    private long last;
    private double lastValue;

    void update(long time, double litres) {
        if (last == 0 || time - last > BREAK || time < last || litres < lastValue) {
            restart(time, litres);
            return;
        }
        if (start != 0 && time - lastRise > BREAK) {
            start = 0;
        }
        if (litres > lastValue) {
            if (start == 0) {
                start = last;
                startValue = lastValue;
            }
            lastRise = time;
        }
        last = time;
        lastValue = litres;
    }

    /** A regeneration uses water, too, so begin again */
    void restart(long time, double litres) {
        start = 0;
        last = time;
        lastValue = litres;
    }

    /** @return since when water has been running, 0 if it has not */
    long since() {
        return start;
    }

    double litres() {
        return start == 0 ? 0 : lastValue - startValue;
    }

    boolean isLongerThan(double hours) {
        return start != 0 && lastRise - start >= hours * 3_600_000;
    }
}
