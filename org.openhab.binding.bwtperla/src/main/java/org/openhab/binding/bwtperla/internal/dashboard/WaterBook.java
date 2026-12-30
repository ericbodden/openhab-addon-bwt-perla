package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.TreeMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Turns the rises of the counters into consumption per day.
 */
@NonNullByDefault
final class WaterBook {
    private static final long MINUTE = 60_000;
    /** Beyond midnight a longer time makes the values of both days an estimate */
    private static final long GAP_AT_MIDNIGHT = 180 * MINUTE;

    /** Water in litres, salt in grams; null if the counter is not known */
    static final class Day {
        @Nullable
        Double water;
        @Nullable
        Double soft;
        @Nullable
        Double salt;
        @Nullable
        Double regenerations;
        /** Salt level in percent at the end of the day */
        @Nullable
        Double level;
        boolean estimated;

        private static Double plus(@Nullable Double sum, double amount) {
            return (sum == null ? 0 : sum) + amount;
        }

        private void add(Kind kind, double amount) {
            switch (kind) {
                case WATER -> water = plus(water, amount);
                case SOFT -> soft = plus(soft, amount);
                case SALT -> salt = plus(salt, amount);
                case REGENERATIONS -> regenerations = plus(regenerations, amount);
                case LEVEL -> throw new IllegalArgumentException("no counter");
            }
        }
    }

    final TreeMap<LocalDate, Day> days = new TreeMap<>();
    private final ZoneId zone;

    WaterBook(ZoneId zone) {
        this.zone = zone;
    }

    /** Spreads a rise evenly over its time */
    void add(Kind kind, CounterTrack.Rise rise) {
        long span = rise.to() - rise.from();
        if (span <= 0) {
            return;
        }
        boolean estimated = rise.amount() > 0 && span > GAP_AT_MIDNIGHT
                && !dateOf(rise.from()).equals(dateOf(rise.to() - 1));
        for (long t = rise.from(); t < rise.to();) {
            LocalDate date = dateOf(t);
            long next = Math.min(rise.to(), date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            Day day = day(date);
            day.add(kind, rise.amount() * (next - t) / span);
            day.estimated |= estimated;
            t = next;
        }
    }

    void level(long time, double percent) {
        day(dateOf(time)).level = percent;
    }

    private Day day(LocalDate date) {
        Day day = days.get(date);
        if (day == null) {
            day = new Day();
            days.put(date, day);
        }
        return day;
    }

    private LocalDate dateOf(long time) {
        return Instant.ofEpochMilli(time).atZone(zone).toLocalDate();
    }
}
