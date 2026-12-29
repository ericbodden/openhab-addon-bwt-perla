package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.core.storage.Storage;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

/**
 * Records one water softener. Writes at most once an hour, as frequent writing wears out SSDs and SD cards.
 */
@NonNullByDefault
class Device {
    static final long SAVE_INTERVAL = 60 * 60_000;
    private static final String STATE = "state";
    private static final Gson GSON = new Gson();

    /** A stored value of a counter */
    record Sample(long time, double value) {
    }

    /** What is kept besides the days */
    static final class State {
        /** last value of every counter */
        Map<String, Sample> last = new LinkedHashMap<>();
        /** first value of every counter, where the import of older values ends */
        Map<String, Sample> first = new LinkedHashMap<>();
        boolean imported;
        /** what the device itself knows about earlier days and months: softened water in litres */
        Map<String, Double> deviceDays = new TreeMap<>();
        Map<String, Double> deviceMonths = new TreeMap<>();
        boolean saltNotified;
    }

    final State state;
    final WaterBook book;
    final ContinuousFlow flow = new ContinuousFlow();
    @Nullable
    CurrentDataDTO current;
    /** when the last answer came, 0 if there was none yet */
    long updated;
    boolean online;
    boolean continuousNotified;

    private final Storage<String> storage;
    private final ZoneId zone;
    private final Map<Kind, CounterTrack> tracks = new EnumMap<>(Kind.class);
    private long saved;
    private String lastRegeneration = "";

    Device(Storage<String> storage, ZoneId zone) {
        this.storage = storage;
        this.zone = zone;
        book = new WaterBook(zone);
        State known = read(storage.get(STATE), new TypeToken<State>() {
        });
        state = known == null ? new State() : known;
        for (String key : List.copyOf(storage.getKeys())) {
            if (!STATE.equals(key)) {
                Map<String, WaterBook.Day> month = read(storage.get(key), new TypeToken<Map<String, WaterBook.Day>>() {
                });
                if (month != null) {
                    month.forEach((date, day) -> book.days.put(LocalDate.parse(date), day));
                }
            }
        }
        for (Kind kind : Kind.values()) {
            Sample last = state.last.get(kind.name());
            tracks.put(kind, last == null ? new CounterTrack(kind) : new CounterTrack(kind, last.time(), last.value()));
        }
    }

    private static <T> @Nullable T read(@Nullable String json, TypeToken<T> type) {
        try {
            return json == null ? null : GSON.fromJson(json, type);
        } catch (JsonSyntaxException e) {
            return null; // better go on without a damaged month than not at all
        }
    }

    /** Takes over an answer of the device */
    synchronized void update(CurrentDataDTO data, long now) {
        current = data;
        updated = now;
        online = true;
        Map<Kind, Double> values = valuesOf(data);
        values.forEach((kind, value) -> {
            CounterTrack track = tracks.get(kind);
            if (track == null) {
                return;
            }
            if (!state.first.containsKey(kind.name())) {
                state.first.put(kind.name(), new Sample(now, value));
            }
            CounterTrack.Rise rise = track.accept(now, value);
            if (rise != null) {
                book.add(kind, rise);
            }
            state.last.put(kind.name(), new Sample(track.time(), track.value()));
        });
        double water = values.getOrDefault(Kind.WATER, 0.0);
        String regeneration = data.lastRegenerationColumn1 + "/" + data.lastRegenerationColumn2;
        if (!regeneration.equals(lastRegeneration)) {
            lastRegeneration = regeneration;
            flow.restart(now, water);
        } else {
            flow.update(now, water);
        }
        if (now - saved >= SAVE_INTERVAL) {
            save(now);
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

    synchronized void save(long now) {
        saved = now;
        book.forgetOldSlots(date(now));
        for (YearMonth month : book.takeChanged()) {
            Map<String, WaterBook.Day> days = new TreeMap<>();
            book.days.subMap(month.atDay(1), true, month.atEndOfMonth(), true)
                    .forEach((date, day) -> days.put(date.toString(), rounded(day)));
            storage.put(month.toString(), GSON.toJson(days));
        }
        storage.put(STATE, GSON.toJson(state));
    }

    private static WaterBook.Day rounded(WaterBook.Day day) {
        WaterBook.Day result = new WaterBook.Day();
        result.water = round(day.water, 1000);
        result.soft = round(day.soft, 1000);
        result.salt = round(day.salt, 1000);
        result.regenerations = round(day.regenerations, 1000);
        result.estimated = day.estimated;
        result.waterSlots = rounded(day.waterSlots);
        result.softSlots = rounded(day.softSlots);
        return result;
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

    // ---- older values ----

    /** When the recording of a counter began, 0 if it has not */
    synchronized long begin(Kind kind) {
        Sample first = state.first.get(kind.name());
        return first == null ? 0 : first.time();
    }

    /** Adds what a persistence service knows about the time before the recording */
    synchronized void importOlder(Map<Kind, List<Sample>> older, long now) {
        older.forEach((kind, samples) -> {
            Sample first = state.first.get(kind.name());
            if (first == null) {
                return;
            }
            List<Sample> all = new ArrayList<>(samples.stream().filter(s -> s.time() < first.time()).toList());
            all.add(first);
            CounterTrack track = new CounterTrack(kind);
            for (Sample s : all) {
                CounterTrack.Rise rise = track.accept(s.time(), s.value());
                if (rise != null) {
                    book.add(kind, rise);
                }
            }
        });
        state.imported = true;
        save(now);
    }

    /** Remembers the days of this month known by the device, like Day05_l */
    synchronized void deviceDays(Map<String, Integer> answer, long now) {
        LocalDate today = date(now);
        answer.forEach((key, litres) -> {
            int day = number(key, "Day");
            if (day > 0 && day < today.getDayOfMonth() && litres > 0) {
                state.deviceDays.put(today.withDayOfMonth(day).toString(), litres.doubleValue());
            }
        });
    }

    /** Remembers the months of this year known by the device, like Month05_l */
    synchronized void deviceMonths(Map<String, Integer> answer, long now) {
        LocalDate today = date(now);
        answer.forEach((key, litres) -> {
            int month = number(key, "Month");
            if (month > 0 && month < today.getMonthValue() && litres > 0) {
                state.deviceMonths.put(YearMonth.of(today.getYear(), month).toString(), litres.doubleValue());
            }
        });
    }

    private static int number(String key, String prefix) {
        return key.matches(prefix + "\\d\\d_l") ? Integer.parseInt(key.substring(prefix.length(), prefix.length() + 2)) : 0;
    }

    // ---- answers ----

    LocalDate date(long time) {
        return Instant.ofEpochMilli(time).atZone(zone).toLocalDate();
    }

    /** How much water leaves the device for each litre of softened water */
    double blend() {
        CurrentDataDTO data = current;
        return data == null || data.waterSinceSetup <= 0 || data.blendedWaterSinceSetup <= 0 ? 1
                : Math.min(4, Math.max(1, data.blendedWaterSinceSetup / data.waterSinceSetup));
    }

    /** Values of all days as in the answer, with estimates from the device for days that were not recorded */
    synchronized Map<String, Map<String, @Nullable Object>> days() {
        Map<String, Map<String, @Nullable Object>> result = new TreeMap<>();
        state.deviceDays.forEach((date, soft) -> result.put(date, estimate(soft)));
        book.days.forEach((date, day) -> result.put(date.toString(), answer(day)));
        return result;
    }

    /** Months without a single recorded day */
    synchronized Map<String, Map<String, @Nullable Object>> months() {
        Map<String, Map<String, @Nullable Object>> result = new TreeMap<>();
        state.deviceMonths.forEach((month, soft) -> {
            YearMonth m = YearMonth.parse(month);
            boolean recorded = !book.days.subMap(m.atDay(1), true, m.atEndOfMonth(), true).isEmpty();
            if (!recorded && state.deviceDays.keySet().stream().noneMatch(d -> d.startsWith(month))) {
                result.put(month, estimate(soft));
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
        result.put("water", round(day.water, 10));
        result.put("soft", round(Math.min(day.soft, day.water), 10));
        result.put("salt", round(day.salt, 1));
        result.put("regenerations", round(day.regenerations, 100));
        if (day.estimated) {
            result.put("estimated", true);
        }
        return result;
    }

    synchronized Map<String, @Nullable Object> day(LocalDate date) {
        Map<String, @Nullable Object> result = new LinkedHashMap<>();
        WaterBook.Day day = book.days.get(date);
        Double soft = state.deviceDays.get(date.toString());
        result.put("values", day != null ? answer(day) : soft == null ? null : estimate(soft));
        result.put("water", day == null ? null : rounded(day.waterSlots));
        result.put("soft", day == null ? null : rounded(day.softSlots));
        return result;
    }

    /** Water of a usual day: mean of the last four weeks, null if fewer than seven days are known */
    synchronized @Nullable Double usual(LocalDate today) {
        List<Double> list = book.days.subMap(today.minusDays(28), true, today, false).values().stream()
                .map(d -> d.water).toList();
        return list.size() < 7 ? null
                : round(list.stream().mapToDouble(Double::doubleValue).average().orElse(0), 1);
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
