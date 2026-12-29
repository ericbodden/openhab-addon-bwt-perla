package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Consumption per day, and per half hour for the last two years.
 */
@NonNullByDefault
final class WaterBook {
    static final int SLOTS = 48;
    static final int DAYS_WITH_SLOTS = 730;
    private static final long MINUTE = 60_000;
    private static final long SLOT = 30 * MINUTE;
    /** Over a longer time without values it is not known when the water was used */
    private static final long GAP = 90 * MINUTE;
    /** Beyond midnight a longer time makes the values of both days an estimate */
    private static final long GAP_AT_MIDNIGHT = 180 * MINUTE;

    /** Water in litres, salt in grams */
    static final class Day {
        double water;
        double soft;
        double salt;
        double regenerations;
        boolean estimated;
        double @Nullable [] waterSlots;
        double @Nullable [] softSlots;

        private void add(Kind kind, double amount) {
            switch (kind) {
                case WATER -> water += amount;
                case SOFT -> soft += amount;
                case SALT -> salt += amount;
                case REGENERATIONS -> regenerations += amount;
            }
        }

        private void addSlot(Kind kind, int slot, double amount) {
            double[] slots = kind == Kind.WATER ? waterSlots : softSlots;
            if (slots == null) {
                slots = new double[SLOTS];
                if (kind == Kind.WATER) {
                    waterSlots = slots;
                } else {
                    softSlots = slots;
                }
            }
            slots[slot] += amount;
        }
    }

    final TreeMap<LocalDate, Day> days = new TreeMap<>();
    private final Set<YearMonth> changed = new HashSet<>();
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
        boolean curve = span <= GAP && (kind == Kind.WATER || kind == Kind.SOFT);
        boolean estimated = rise.amount() > 0 && span > GAP_AT_MIDNIGHT
                && !dateOf(rise.from()).equals(dateOf(rise.to() - 1));
        for (long t = rise.from(); t < rise.to();) {
            ZonedDateTime local = Instant.ofEpochMilli(t).atZone(zone);
            long ofDay = local.toLocalTime().toNanoOfDay() / 1_000_000;
            long next = Math.min(rise.to(), t + SLOT - ofDay % SLOT);
            double part = rise.amount() * (next - t) / span;
            LocalDate date = local.toLocalDate();
            Day day = day(date);
            day.add(kind, part);
            day.estimated |= estimated;
            if (curve) {
                day.addSlot(kind, (int) (ofDay / SLOT), part);
            }
            t = next;
        }
    }

    private Day day(LocalDate date) {
        changed.add(YearMonth.from(date));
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

    /** Forgets the half hours of very old days, so that the storage does not grow forever */
    void forgetOldSlots(LocalDate today) {
        days.headMap(today.minusDays(DAYS_WITH_SLOTS)).forEach((date, day) -> {
            if (day.waterSlots != null || day.softSlots != null) {
                day.waterSlots = null;
                day.softSlots = null;
                changed.add(YearMonth.from(date));
            }
        });
    }

    /** Months changed since the last call */
    Set<YearMonth> takeChanged() {
        Set<YearMonth> result = Set.copyOf(changed);
        changed.clear();
        return result;
    }
}
