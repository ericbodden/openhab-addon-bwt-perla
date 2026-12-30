package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Estimates when the resin of a device with one column is regenerated next. The device does not tell it. These rules
 * were observed at a BWT Perla for five months: at once if nothing is left, at night if less than 40 % is left, and
 * after 72 hours in any case. While it regenerates, for about an hour, the device tells that nothing is left.
 */
@NonNullByDefault
final class Resin {
    static final double NIGHT_LIMIT = 0.4;
    static final long LONGEST = 72 * 3_600_000L;
    static final long DURATION = 63 * 60_000L;
    private static final LocalTime NIGHT = LocalTime.of(2, 0);
    private static final int STEP = 15;
    /** water is mainly used from 6 to 23 o'clock */
    private static final int MORNING = 6, EVENING = 23;

    /**
     * @param time when it is expected to begin
     * @param daytime whether the resin will be used up during the day, which is known less exactly than the other times
     */
    record Next(long time, boolean daytime) {
    }

    private Resin() {
    }

    /**
     * @param last time of the last regeneration
     * @param left part of the resin that is left, null if unknown
     * @param perDay part of the resin that is used up on a usual day, null if unknown
     * @return null if it should have happened already
     */
    static @Nullable Next next(long now, long last, @Nullable Double left, @Nullable Double perDay, ZoneId zone) {
        long latest = last + LONGEST;
        if (latest < now) {
            return null;
        }
        if (left == null || perDay == null) {
            return new Next(latest, false);
        }
        double rest = left, perStep = perDay * STEP / 60 / (EVENING - MORNING);
        ZonedDateTime time = Instant.ofEpochMilli(now).atZone(zone);
        while (time.toInstant().toEpochMilli() < latest) {
            ZonedDateTime then = time.plusMinutes(STEP);
            ZonedDateTime night = then.with(NIGHT);
            if (time.isBefore(night) && !then.isBefore(night) && rest < NIGHT_LIMIT) {
                return new Next(night.toInstant().toEpochMilli(), false);
            }
            if (time.getHour() >= MORNING && time.getHour() < EVENING) {
                rest -= perStep;
            }
            if (rest <= 0) {
                return new Next(Math.min(latest, then.toInstant().toEpochMilli()), true);
            }
            time = then;
        }
        return new Next(latest, false);
    }
}
