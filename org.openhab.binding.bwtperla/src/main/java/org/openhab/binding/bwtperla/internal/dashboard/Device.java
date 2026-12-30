package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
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
    private static final String ABSENCE_NOTIFIED = "absenceNotified";
    private static final String FULL_CAPACITY = "fullCapacity";
    /** So long after a regeneration the capacity may still rise */
    private static final long SETTLING = 3 * 3_600_000L;
    /** With less water today its parts are too inaccurate, as the device counts whole litres */
    private static final double ENOUGH = 20;
    private static final int RECENT_DAYS = 14;

    private record Today(LocalDate date, long time, WaterBook.@Nullable Day day) {
    }

    final DayTotals totals;
    final CounterHistory history;
    final ContinuousFlow flow = new ContinuousFlow();
    final Absence absence = new Absence();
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
    private long regenerated;
    private long settledAt;
    private double peak;
    /** when the capacity became 0, or 1 if it was 0 from the beginning */
    private long emptySince;
    private boolean seen;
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
        learnFullCapacity(data, now);
        emptySince = data.capacityColumn1 > 0 ? 0 : emptySince > 0 ? emptySince : seen ? now : 1;
        seen = true;
    }

    /**
     * @return when the regeneration began that is running now, 1 if it is running but the beginning is not known, null if
     *         there is none
     */
    synchronized @Nullable Long regeneratingSince(long now) {
        CurrentDataDTO data = current;
        if (data == null || !online || emptySince == 0 || !hasOneColumn(data)) {
            return null;
        }
        // some devices may not tell a capacity at all, so there must have been one before
        boolean believable = emptySince > 1 ? now - emptySince <= 2 * Resin.DURATION : resinLeft() != null;
        return believable ? (Long) emptySince : null;
    }

    /** The device only tells what is left, so what it tells after a regeneration is taken as full */
    private void learnFullCapacity(CurrentDataDTO data, long now) {
        long time = time(data.lastRegenerationColumn1, zone);
        if (regenerated > 0 && time > regenerated) {
            settledAt = now + SETTLING;
            peak = 0;
        }
        regenerated = Math.max(regenerated, time);
        if (now < settledAt && data.capacityColumn1 > peak) {
            peak = data.capacityColumn1;
            storage.put(FULL_CAPACITY, String.valueOf(Math.round(peak)));
        }
    }

    /** With two columns one is regenerated while the other one works, which follows other rules */
    private static boolean hasOneColumn(CurrentDataDTO data) {
        return data.regenerationCountColumn2 <= 0 && data.capacityColumn2 <= 0;
    }

    /** @return part of the resin that is left, null until the first regeneration was seen */
    synchronized @Nullable Double resinLeft() {
        CurrentDataDTO data = current;
        String full = storage.get(FULL_CAPACITY);
        if (data == null || full == null || !full.matches("[1-9]\\d{0,17}") || !hasOneColumn(data)) {
            return null;
        }
        return Math.min(1, Math.max(0, data.capacityColumn1 / Long.parseLong(full)));
    }

    /** @return litres of water at the tap until the resin is used up, null if unknown */
    synchronized @Nullable Double litresLeft() {
        CurrentDataDTO data = current;
        double share = softShareExpected();
        return data == null || data.hardnessInDH <= 0 || share <= 0 || !hasOneColumn(data) ? null
                : (Double) (data.capacityColumn1 / 1000 / data.hardnessInDH / share);
    }

    /** @return when the next regeneration is expected, null if unknown */
    synchronized Resin.@Nullable Next nextRegeneration(LocalDate today, long now) {
        CurrentDataDTO data = current;
        Long last = lastRegeneration();
        if (data == null || last == null || !hasOneColumn(data)) {
            return null;
        }
        Double left = resinLeft(), litres = litresLeft(), usual = usual(today);
        Double perDay = left == null || litres == null || litres <= 0 || usual == null ? null : (Double) (left * usual / litres);
        return Resin.next(now, last, left, left != null && left <= 0 ? (Double) 0.0 : perDay, zone);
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

    /**
     * Whether to tell that a maintenance is due. Each date is told once, also after a restart.
     *
     * @param which customerService or technicianService
     * @param leadDays how many days earlier to tell
     */
    boolean isServiceToTell(String which, @Nullable Map<String, Long> service, int leadDays, long now) {
        Long next = service == null ? null : service.get("next");
        if (next == null || next - leadDays * 86_400_000L > now || String.valueOf(next).equals(storage.get(which + "Notified"))) {
            return false;
        }
        storage.put(which + "Notified", String.valueOf(next));
        return true;
    }

    /** @return time of the last notification about water while nobody was at home, 0 if there was none */
    long absenceNotified() {
        String time = storage.get(ABSENCE_NOTIFIED);
        return time != null && time.matches("\\d{1,18}") ? Long.parseLong(time) : 0;
    }

    void setAbsenceNotified(long time) {
        storage.put(ABSENCE_NOTIFIED, String.valueOf(time));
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

    /** @return softened part of the water of today, null if it is not known or if there was too little water */
    synchronized @Nullable Double softShareToday(LocalDate today) {
        WaterBook.Day day = today(today);
        if (day == null) {
            return null;
        }
        Double water = day.water, soft = day.soft;
        return water == null || soft == null || water < ENOUGH ? null : (Double) Math.min(1, soft / water);
    }

    /** @return softened part of the water that is needed for the hardness set at the device */
    synchronized double softShareExpected() {
        CurrentDataDTO data = current;
        return data == null || data.hardnessInDH <= 0 || data.hardnessOutDH < 0 || data.hardnessOutDH > data.hardnessInDH ? 1 / blend()
                : 1 - (double) data.hardnessOutDH / data.hardnessInDH;
    }

    /** @return days between two regenerations lately, null if there were fewer than two */
    synchronized @Nullable Double regenerationDays(LocalDate today) {
        int days = 0;
        double count = 0;
        for (WaterBook.Day day : totals.closed().tailMap(today.minusDays(RECENT_DAYS), true).values()) {
            Double regenerations = day.regenerations;
            if (regenerations != null) {
                days++;
                count += regenerations;
            }
        }
        return count < 1.5 ? null : (Double) round(days / count, 10);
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
        if (day.level != null) {
            result.put("level", round(day.level, 1));
        }
        if (day.estimated) {
            result.put("estimated", true);
        }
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

    /** @return last and next maintenance, null if there was none yet or if it is not wanted. The device only tells the last one. */
    static @Nullable Map<String, Long> service(@Nullable String text, int months, ZoneId zone) {
        long last = time(text, zone);
        return months <= 0 || last <= 86_400_000 ? null
                : Map.of("last", last, "next", Instant.ofEpochMilli(last).atZone(zone).plusMonths(months).toInstant().toEpochMilli());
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
