package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.storage.Storage;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

/**
 * Consumption per day, calculated from the history of the counters. The counters themselves stay in the persistence
 * service, only the totals of closed days are kept. So a year does not have to be read again for every look at it, and it
 * stays exact when the service thins out old values.
 */
@NonNullByDefault
class DayTotals {
    /** Raise it when the calculation changes, then all days are calculated again. */
    private static final int CALCULATION = 2;
    private static final String PROGRESS = "progress";
    private static final long DAY = 24 * 60 * 60_000L;
    private static final int MONTHS = 240;
    /** So many months without values are the beginning of the history */
    private static final int EMPTY_MONTHS = 4;
    /** Where values are missing, look further away for the next one */
    private static final int[] FURTHER = { 1, 8, 38, 98 };
    /** So many days are calculated one by one, as rrd4j only gives values of every minute if asked for a short time */
    private static final int EXACT_DAYS = 5;
    private static final Gson GSON = new Gson();

    static final class Progress {
        String source = "";
        /** newest closed day */
        String done = "";
    }

    /** @param last time of the newest value of the water counter */
    private record Calculated(TreeMap<LocalDate, WaterBook.Day> days, long last) {
    }

    private final Storage<String> storage;
    private final CounterHistory history;
    private final ZoneId zone;
    private final TreeMap<LocalDate, WaterBook.Day> days = new TreeMap<>();
    private Progress progress = new Progress();
    private volatile boolean reading;

    DayTotals(Storage<String> storage, CounterHistory history, ZoneId zone) {
        this.storage = storage;
        this.history = history;
        this.zone = zone;
        boolean damaged = false;
        for (String key : List.copyOf(storage.getKeys())) {
            if (PROGRESS.equals(key)) {
                Progress known = read(storage.get(key), new TypeToken<Progress>() {
                });
                progress = known == null ? progress : known;
            } else if (key.matches("\\d{4}-\\d\\d")) {
                Map<String, WaterBook.Day> month = read(storage.get(key), new TypeToken<Map<String, WaterBook.Day>>() {
                });
                if (month == null) {
                    damaged = true;
                } else {
                    month.forEach((date, day) -> days.put(LocalDate.parse(date), day));
                }
            }
        }
        if (damaged) {
            progress = new Progress(); // calculate again
        }
    }

    private static <T> @Nullable T read(@Nullable String json, TypeToken<T> type) {
        try {
            return json == null ? null : GSON.fromJson(json, type);
        } catch (JsonSyntaxException e) {
            return null;
        }
    }

    boolean isReading() {
        return reading;
    }

    synchronized TreeMap<LocalDate, WaterBook.Day> closed() {
        return new TreeMap<>(days);
    }

    private String source() {
        String sources = Stream.of(Kind.values()).map(history::source).map(String::valueOf).collect(Collectors.joining(" "));
        return CALCULATION + " " + zone + " " + sources;
    }

    private long start(LocalDate date) {
        return date.atStartOfDay(zone).toInstant().toEpochMilli();
    }

    /** Calculates what is missing; called again and again by one thread. @return whether something was added */
    boolean step(LocalDate today) {
        if (history.source(Kind.WATER) == null) {
            return false; // keep what is known
        }
        String source = source();
        LocalDate yesterday = today.minusDays(1);
        boolean all = !source.equals(progress.source);
        LocalDate oldest = all || progress.done.isEmpty() ? null : LocalDate.parse(progress.done).plusDays(1);
        if (oldest != null && oldest.isAfter(yesterday)) {
            return false;
        }
        reading = oldest == null;
        try {
            LocalDate newest = null;
            int empty = 0;
            YearMonth month = YearMonth.from(yesterday);
            for (int i = 0; i < MONTHS && empty < EMPTY_MONTHS; i++, month = month.minusMonths(1)) {
                LocalDate from = month.atDay(1), to = month.atEndOfMonth().isAfter(yesterday) ? today : month.plusMonths(1).atDay(1);
                if (oldest != null && oldest.isAfter(from)) {
                    from = oldest;
                }
                if (!from.isBefore(to)) {
                    break;
                }
                Calculated calculated = calculate(from, to, today.minusDays(EXACT_DAYS));
                // a day is closed when there is a value after it
                calculated.days().keySet().removeIf(d -> start(d.plusDays(1)) > calculated.last());
                empty = calculated.days().isEmpty() ? empty + 1 : 0;
                if (!calculated.days().isEmpty()) {
                    newest = newest == null ? calculated.days().lastKey() : newest;
                    keep(month, calculated.days());
                }
            }
            if (newest == null) {
                return false;
            }
            Progress next = new Progress();
            next.source = source;
            next.done = newest.toString();
            progress = next;
            storage.put(PROGRESS, GSON.toJson(next));
            return true;
        } finally {
            reading = false;
        }
    }

    private synchronized void keep(YearMonth month, Map<LocalDate, WaterBook.Day> more) {
        more.forEach((date, day) -> days.put(date, rounded(day)));
        Map<String, WaterBook.Day> all = new TreeMap<>();
        days.subMap(month.atDay(1), true, month.atEndOfMonth(), true).forEach((date, day) -> all.put(date.toString(), day));
        storage.put(month.toString(), GSON.toJson(all));
    }

    private static WaterBook.Day rounded(WaterBook.Day day) {
        WaterBook.Day result = new WaterBook.Day();
        result.water = round(day.water);
        result.soft = round(day.soft);
        result.salt = round(day.salt);
        result.regenerations = round(day.regenerations);
        result.level = round(day.level);
        result.estimated = day.estimated;
        return result;
    }

    private static @Nullable Double round(@Nullable Double value) {
        return value == null ? null : (Double) (Math.round(value * 1000) / 1000.0);
    }

    /** A single day, null if nothing is known */
    WaterBook.@Nullable Day day(LocalDate date) {
        return calculate(date, date.plusDays(1)).days().get(date);
    }

    private Calculated calculate(LocalDate from, LocalDate to, LocalDate exact) {
        LocalDate single = exact.isBefore(from) ? from : exact.isAfter(to) ? to : exact;
        TreeMap<LocalDate, WaterBook.Day> result = new TreeMap<>();
        long last = 0;
        if (from.isBefore(single)) {
            Calculated part = calculate(from, single);
            result.putAll(part.days());
            last = part.last();
        }
        for (LocalDate date = single; date.isBefore(to); date = date.plusDays(1)) {
            Calculated part = calculate(date, date.plusDays(1));
            result.putAll(part.days());
            last = Math.max(last, part.last());
        }
        return new Calculated(result, last);
    }

    /** @param to the first day that does not belong to it any more */
    private Calculated calculate(LocalDate from, LocalDate to) {
        WaterBook book = new WaterBook(zone);
        long last = 0;
        for (Sample s : history.read(Kind.LEVEL, start(from), start(to))) {
            book.level(s.time(), s.value());
        }
        for (Kind kind : Kind.values()) {
            if (kind == Kind.LEVEL) {
                continue;
            }
            CounterTrack track = new CounterTrack(kind);
            List<Sample> samples = around(kind, start(from), start(to));
            for (Sample s : samples) {
                CounterTrack.Rise rise = track.accept(s.time(), s.value());
                if (rise != null) {
                    book.add(kind, rise);
                }
            }
            if (kind == Kind.WATER && !samples.isEmpty()) {
                last = samples.get(samples.size() - 1).time();
            }
        }
        TreeMap<LocalDate, WaterBook.Day> result = new TreeMap<>(book.days.subMap(from, to));
        result.values().removeIf(d -> d.water == null);
        return new Calculated(result, last);
    }

    /** The values of a time, and at least one before and after it, as they decide about its beginning and end */
    private List<Sample> around(Kind kind, long from, long to) {
        List<Sample> all = new ArrayList<>(history.read(kind, from, to));
        long begin = from, end = to;
        for (int distance : FURTHER) {
            List<Sample> before = history.read(kind, from - distance * DAY, begin);
            begin = from - distance * DAY;
            all.addAll(0, before);
            if (!before.isEmpty()) {
                break;
            }
        }
        for (int distance : FURTHER) {
            if (end > System.currentTimeMillis()) {
                break;
            }
            List<Sample> after = history.read(kind, end, to + distance * DAY);
            end = to + distance * DAY;
            all.addAll(after);
            if (!after.isEmpty()) {
                break;
            }
        }
        return all;
    }
}
