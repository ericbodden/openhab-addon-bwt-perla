package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Follows a counter and tells how much it rises. As only differences count, nothing is lost where values are missing.
 * A wrong value in between is ignored. If the counter stays at another level, the device was replaced or reset, which is
 * not consumption.
 */
@NonNullByDefault
final class CounterTrack {
    private static final int CONFIRM = 3;
    private static final double HOUR = 3_600_000;

    record Rise(long from, long to, double amount) {
    }

    private final Kind kind;
    private double value;
    private long time;
    /** Since then the counter has not moved. While the device is offline its last value may be stored again and again. */
    private long still;
    private double otherValue;
    private long otherTime;
    private int seen;

    CounterTrack(Kind kind) {
        this.kind = kind;
    }

    /** @return the rise since the last good value, null if there is none or this value cannot be right */
    @Nullable
    Rise accept(long t, double v) {
        if (time == 0) {
            time = still = t;
            value = v;
            return null;
        }
        if (t <= time) {
            return null;
        }
        if (plausible(still, value, t, v)) {
            // too much for the last moment, so it was used somewhere in the time before
            Rise rise = new Rise(plausible(time, value, t, v) ? time : still, t, v - value);
            if (v != value) {
                still = t;
            }
            time = t;
            value = v;
            seen = 0;
            return rise;
        }
        seen = seen > 0 && plausible(otherTime, otherValue, t, v) ? seen + 1 : 1;
        otherTime = t;
        otherValue = v;
        if (seen >= CONFIRM) {
            time = still = t;
            value = v;
            seen = 0;
        }
        return null;
    }

    private boolean plausible(long t0, double v0, long t1, double v1) {
        double rise = v1 - v0, hours = (t1 - t0) / HOUR;
        // nobody uses the highest amount for many hours
        return rise >= 0 && rise <= kind.atOnce + kind.perHour * (Math.min(1, hours) + Math.max(0, hours - 1) / 10);
    }
}
