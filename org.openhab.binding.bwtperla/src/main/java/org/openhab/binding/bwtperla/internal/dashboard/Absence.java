package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Notices water that is used while nobody is at home. Like the hint about running water this is no protection against leaks.
 */
@NonNullByDefault
final class Absence {
    /** A cistern may still be filling when the door closes */
    static final long GRACE = 5 * 60_000;
    /** Between two notifications */
    static final long PAUSE = 3 * 3_600_000;
    /** The counter may just have been about to reach the next litre */
    private static final double LEAST = 2;

    private long since; // 0 = somebody is at home
    private boolean counting;
    private double first;
    private double last;

    /**
     * @param away null if it is not known, which changes nothing
     * @param litres counter of all water
     * @param notified time of the last notification, 0 if there was none
     * @return whether water is being used now and the last notification is long enough ago
     */
    boolean isDue(long time, @Nullable Boolean away, double litres, long notified) {
        if (away == null) {
            return false;
        }
        if (!away) {
            since = 0;
            counting = false;
            return false;
        }
        if (since == 0 || time < since) {
            since = time;
            counting = false;
        }
        if (time - since < GRACE) {
            return false;
        }
        if (!counting || litres < last) {
            counting = true;
            first = last = litres;
            return false;
        }
        boolean running = litres > last;
        last = litres;
        return running && litres() >= LEAST && (time - notified >= PAUSE || time < notified);
    }

    /** @return water used since everybody has left */
    double litres() {
        return counting ? last - first : 0;
    }
}
