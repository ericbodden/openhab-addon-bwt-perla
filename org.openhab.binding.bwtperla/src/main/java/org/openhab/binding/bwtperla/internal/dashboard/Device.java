package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.core.storage.Storage;

/**
 * One water softener: its latest answers and the consumption of its days. The answers are not stored.
 */
@NonNullByDefault
class Device {
    private static final long TODAY_VALID = 60_000;
    private static final String SALT_NOTIFIED = "saltNotified";

    private record Today(LocalDate date, long time, WaterBook.@Nullable Day day) {
    }

    final DayTotals totals;
    final CounterHistory history;
    final ContinuousFlow flow = new ContinuousFlow();
    @Nullable
    CurrentDataDTO current;
    /** when the last answer came, 0 if there was none yet */
    volatile long updated;
    volatile boolean online;
    boolean continuousNotified;

    private final Storage<String> storage;
    private final ZoneId zone;
    /** what the device itself knows about earlier days and months: softened water in litres */
    private Map<String, Integer> deviceDays = Map.of();
    private Map<String, Integer> deviceMonths = Map.of();
    private String lastRegeneration = "";
    private @Nullable Today today;

    Device(Storage<String> storage, CounterHistory history, ZoneId zone) {
        this.storage = storage;
        this.history = history;
        this.zone = zone;
        totals = new DayTotals(storage, history, zone);
    }

    /** Takes over an answer of the device */
    synchronized void update(CurrentDataDTO data, long now) {
        current = data;
        updated = now;
        online = true;
        double water = valuesOf(data).getOrDefault(Kind.WATER, 0.0);
        String regeneration = data.lastRegenerationColumn1 + "/" + data.lastRegenerationColumn2;
        if (!regeneration.equals(lastRegeneration)) {
            lastRegeneration = regeneration;
            flow.restart(now, water);
        } else {
            flow.update(now, water);
        }
    }

    boolean isSaltNotified() {
        return Boolean.parseBoolean(storage.get(SALT_NOTIFIED));
    }

    /** Has to survive a restart */
    void setSaltNotified(boolean notified) {
        if (notified != isSaltNotified()) {
            storage.put(SALT_NOTIFIED, String.valueOf(notified));
        }
    }

    static Map<Kind, Double> valuesOf(CurrentDataDTO data) {
        Map<Kind, Double> values = new EnumMap<>(Kind.class);
        // some devices may not count the blended water
        values.put(Kind.WATER, data.blendedWaterSinceSetup > 0 ? data.blendedWaterSinceSetup : data.waterSinceSetup);
        values.put(Kind.SOFT, data.waterSinceSetup);
        values.put(Kind.SALT, data.regenerativSinceSetup);
        values.put(Kind.REGENERATIONS, (double) data.regenerationCountSinceSetup);
        return values;
    }

    static double @Nullable [] rounded(double @Nullable [] slots) {
        if (slots == null) {
            return null;
        }
        double[] result = new double[slots.length];
        for (int i = 0; i < slots.length; i++) {
            result[i] = round(slots[i], 100);
        }
        return result;
    }

    static double round(double value, double steps) {
        return Math.round(value * steps) / steps;
    }

    // ---- what the device knows itself ----

    /** Days of this month like Day05_l */
    synchronized void deviceDays(Map<String, Integer> answer) {
        deviceDays = Map.copyOf(answer);
    }

    /** Months of this year like Month05_l */
    synchronized void deviceMonths(Map<String, Integer> answer) {
        deviceMonths = Map.copyOf(answer);
    }

    /** Estimates for the days of this month before today */
    private Map<LocalDate, Map<String, @Nullable Object>> knownDays(LocalDate today) {
        Map<LocalDate, Map<String, @Nullable Object>> result = new TreeMap<>();
        deviceDays.forEach((key, litres) -> {
            int day = number(key, "Day");
            if (day > 0 && day < today.getDayOfMonth() && litres > 0) {
                result.put(today.withDayOfMonth(day), estimate(litres));
            }
        });
        CurrentDataDTO data = current;
        if (data != null) {
            result.put(today, estimate(data.waterTreatedCurrentDay));
        }
        return result;
    }

    private static int number(String key, String prefix) {
        return key.matches(prefix + "\\d\\d_l") ? Integer.parseInt(key.substring(prefix.length(), prefix.length() + 2)) : 0;
    }

    // ---- answers ----

    /** How much water leaves the device for each litre of softened water */
    double blend() {
        CurrentDataDTO data = current;
        return data == null || data.waterSinceSetup <= 0 || data.blendedWaterSinceSetup <= 0 ? 1
                : Math.min(4, Math.max(1, data.blendedWaterSinceSetup / data.waterSinceSetup));
    }

    /** The consumption so far; calculated at most once a minute */
    private WaterBook.@Nullable Day today(LocalDate date) {
        long now = System.currentTimeMillis();
        Today known = today;
        if (known == null || !known.date().equals(date) || now - known.time() > TODAY_VALID) {
            known = new Today(date, now, totals.day(date));
            today = known;
        }
        return known.day();
    }

    /** All days, with estimates from the device for days without a history */
    synchronized Map<String, Map<String, @Nullable Object>> days(LocalDate today) {
        Map<String, Map<String, @Nullable Object>> result = new TreeMap<>();
        knownDays(today).forEach((date, values) -> result.put(date.toString(), values));
        totals.closed().forEach((date, day) -> result.put(date.toString(), answer(day)));
        WaterBook.Day day = today(today);
        if (day != null) {
            result.put(today.toString(), answer(day));
        }
        return result;
    }

    /** Months of this year without a history */
    synchronized Map<String, Map<String, @Nullable Object>> months(LocalDate today) {
        Map<String, Map<String, @Nullable Object>> result = new TreeMap<>();
        TreeMap<LocalDate, WaterBook.Day> closed = totals.closed();
        deviceMonths.forEach((key, litres) -> {
            int month = number(key, "Month");
            if (month > 0 && month < today.getMonthValue() && litres > 0) {
                YearMonth m = YearMonth.of(today.getYear(), month);
                if (closed.subMap(m.atDay(1), true, m.atEndOfMonth(), true).isEmpty()) {
                    result.put(m.toString(), estimate(litres));
                }
            }
        });
        return result;
    }

    private Map<String, @Nullable Object> estimate(double soft) {
        Map<String, @Nullable Object> result = new LinkedHashMap<>();
        result.put("water", round(soft * blend(), 1));
        result.put("soft", soft);
        result.put("estimated", true);
        return result; // the device does not tell the salt
    }

    static Map<String, @Nullable Object> answer(WaterBook.Day day) {
        Map<String, @Nullable Object> result = new LinkedHashMap<>();
        Double water = day.water, soft = day.soft, salt = day.salt, regenerations = day.regenerations;
        double all = water == null ? 0 : water;
        result.put("water", round(all, 10));
        result.put("soft", soft == null ? null : round(Math.min(soft, all), 10));
        result.put("salt", salt == null ? null : round(salt, 1));
        result.put("regenerations", regenerations == null ? null : round(regenerations, 100));
        if (day.estimated) {
            result.put("estimated", true);
        }
        return result;
    }

    synchronized Map<String, @Nullable Object> day(LocalDate date, LocalDate today) {
        Map<String, @Nullable Object> result = new LinkedHashMap<>();
        WaterBook.Day day = date.isAfter(today) ? null : date.equals(today) ? today(today) : totals.day(date);
        WaterBook.Day closed = totals.closed().get(date); // more exact for old days
        result.put("values", closed != null ? answer(closed) : day != null ? answer(day) : knownDays(today).get(date));
        result.put("water", day == null ? null : rounded(day.waterSlots));
        result.put("soft", day == null ? null : rounded(day.softSlots));
        return result;
    }

    synchronized @Nullable Object valuesOfToday(LocalDate today) {
        WaterBook.Day day = today(today);
        return day != null ? answer(day) : knownDays(today).get(today);
    }

    /** Water of a usual day: mean of the last four weeks, null if fewer than seven days are known */
    synchronized @Nullable Double usual(LocalDate today) {
        TreeMap<LocalDate, Double> list = new TreeMap<>();
        knownDays(today).forEach((date, values) -> {
            if (values.get("water") instanceof Double water) {
                list.put(date, water);
            }
        });
        totals.closed().tailMap(today.minusDays(28), true).forEach((date, day) -> {
            Double water = day.water;
            if (water != null) {
                list.put(date, water);
            }
        });
        list.remove(today);
        return list.size() < 7 ? null
                : (Double) round(list.values().stream().mapToDouble(Double::doubleValue).average().orElse(0), 1);
    }

    /** @return the later one of the columns, null if there was no regeneration */
    synchronized @Nullable Long lastRegeneration() {
        CurrentDataDTO data = current;
        if (data == null) {
            return null;
        }
        long time = Math.max(time(data.lastRegenerationColumn1, zone), time(data.lastRegenerationColumn2, zone));
        return time <= 86_400_000 ? null : time; // the device says 1970 for never
    }

    static long time(@Nullable String text, ZoneId zone) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        for (DateTimeFormatter format : List.of(DateTimeFormatter.ISO_LOCAL_DATE_TIME,
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"), DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"),
                DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))) {
            try {
                return LocalDateTime.parse(text.trim(), format).atZone(zone).toInstant().toEpochMilli();
            } catch (DateTimeParseException e) {
                // try the next one
            }
        }
        return 0;
    }
}
