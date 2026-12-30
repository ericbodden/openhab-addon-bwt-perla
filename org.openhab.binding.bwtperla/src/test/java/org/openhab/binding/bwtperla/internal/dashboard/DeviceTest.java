package org.openhab.binding.bwtperla.internal.dashboard;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;

class DeviceTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final long MINUTE = 60_000;

    private final MemoryStorage storage = new MemoryStorage();

    private static long at(String local) {
        return ZonedDateTime.parse(local + ":00+01:00[Europe/Berlin]").toInstant().toEpochMilli();
    }

    private static CurrentDataDTO data(double water, double soft, double salt, int regenerations) {
        CurrentDataDTO data = new CurrentDataDTO();
        data.blendedWaterSinceSetup = water;
        data.waterSinceSetup = soft;
        data.regenerativSinceSetup = salt;
        data.regenerationCountSinceSetup = regenerations;
        data.regenerativRemainingDays = 40;
        data.lastRegenerationColumn1 = "2026-12-28 04:04:22";
        data.lastRegenerationColumn2 = "1970-01-01 00:59:59";
        return data;
    }

    /** Items with stored counters, given in litres and grams */
    private static final class Stored implements CounterHistory {
        final Map<Kind, List<Sample>> samples = new EnumMap<>(Kind.class);
        String service = "rrd4j";
        int queries;

        Stored add(Kind kind, long time, double value) {
            samples.computeIfAbsent(kind, k -> new ArrayList<>()).add(new Sample(time, value));
            return this;
        }

        @Override
        public String source(Kind kind) {
            return samples.containsKey(kind) ? service + ":" + kind : null;
        }

        @Override
        public List<Sample> read(Kind kind, long from, long to) {
            queries++;
            return samples.getOrDefault(kind, List.of()).stream().filter(s -> s.time() >= from && s.time() < to).toList();
        }
    }

    private static final LocalDate TODAY = LocalDate.parse("2026-12-10");
    private final Stored history = new Stored();

    private DayTotals totals() {
        return new DayTotals(storage, history, ZONE);
    }

    private static WaterBook.Day day(DayTotals totals, String date) {
        WaterBook.Day day = totals.day(LocalDate.parse(date));
        assertNotNull(day, date);
        return day;
    }

    @Test
    void onlyTheTotalsOfClosedDaysAreKept() {
        long begin = at("2026-11-20T00:00"), end = at("2026-12-10T12:00");
        for (long t = begin; t <= end; t += 15 * MINUTE) {
            double litres = (t - begin) / (15.0 * MINUTE);
            history.add(Kind.WATER, t, 5000 + litres).add(Kind.SOFT, t, 4000 + litres * 0.75);
        }
        DayTotals totals = totals();
        assertTrue(totals.step(TODAY));
        assertEquals(20, totals.closed().size());
        assertEquals(LocalDate.parse("2026-12-09"), totals.closed().lastKey());
        totals.closed().values().forEach(d -> {
            assertEquals(96, d.water, 1e-3);
            assertEquals(72, d.soft, 1e-3);
            assertNull(d.salt, "unknown is not zero");
            assertFalse(d.estimated);
        });
        assertEquals(java.util.Set.of("2026-11", "2026-12", "progress"), storage.map.keySet());
        assertEquals(48, day(totals, "2026-12-10").water, 1e-9);

        int written = storage.written, queries = history.queries;
        DayTotals later = totals(); // after a restart
        assertFalse(later.step(TODAY));
        assertEquals(20, later.closed().size());
        assertEquals(written, storage.written, "nothing new, nothing written");
        assertEquals(queries, history.queries);
        assertFalse(later.step(TODAY.plusDays(1)), "today is not closed before a value of tomorrow");
        history.add(Kind.WATER, at("2026-12-11T00:01"), 5000 + 96 * 21);
        assertTrue(later.step(TODAY.plusDays(1)));
        assertEquals(21, later.closed().size());
        assertEquals(written + 2, storage.written);
    }

    @Test
    void anotherItemOrServiceIsCalculatedAgainButNothingIsLost() {
        history.add(Kind.WATER, at("2026-12-01T00:00"), 0).add(Kind.WATER, at("2026-12-03T00:00"), 20);
        DayTotals totals = totals();
        totals.step(TODAY);
        assertEquals(2, totals.closed().size());
        history.samples.clear();
        assertFalse(totals.step(TODAY), "the item is gone");
        history.service = "influxdb";
        history.add(Kind.WATER, at("2026-12-02T00:00"), 0).add(Kind.WATER, at("2026-12-04T00:00"), 60);
        assertTrue(totals.step(TODAY));
        assertEquals(List.of(10.0, 30.0, 30.0), totals.closed().values().stream().map(d -> d.water).toList());
    }

    @Test
    void nothingIsLostWhileOpenhabIsNotRunning() {
        history.add(Kind.WATER, at("2026-12-08T20:00"), 1000).add(Kind.WATER, at("2026-12-08T20:01"), 1010)
                .add(Kind.WATER, at("2026-12-09T04:01"), 1250);
        assertEquals(10 + 240.0 * 239 / 480, day(totals(), "2026-12-08").water, 1e-6);
        WaterBook.Day second = day(totals(), "2026-12-09");
        assertEquals(240.0 * 241 / 480, second.water, 1e-6);
        assertTrue(second.estimated);
    }

    @Test
    void theLastValueWasStoredAgainAndAgainWhileTheDeviceWasOffline() {
        for (long t = at("2026-12-08T08:00"); t < at("2026-12-08T20:00"); t += MINUTE) {
            history.add(Kind.WATER, t, 1000);
        }
        history.add(Kind.WATER, at("2026-12-08T20:00"), 1600).add(Kind.WATER, at("2026-12-08T20:01"), 1601);
        assertEquals(601, day(totals(), "2026-12-08").water, 1e-6);
    }

    @Test
    void theSaltLevelIsThatOfTheEndOfTheDay() {
        history.add(Kind.WATER, at("2026-12-07T00:00"), 0).add(Kind.WATER, at("2026-12-10T00:01"), 30);
        history.add(Kind.LEVEL, at("2026-12-07T08:00"), 22).add(Kind.LEVEL, at("2026-12-07T20:00"), 97)
                .add(Kind.LEVEL, at("2026-12-09T20:00"), 95);
        DayTotals totals = totals();
        totals.step(TODAY);
        assertEquals(java.util.Arrays.asList(97.0, null, 95.0), totals.closed().values().stream().map(d -> d.level).toList());
        assertEquals(java.util.Arrays.asList(97.0, null, 95.0), totals().closed().values().stream().map(d -> d.level).toList());
    }

    @Test
    void aGapOfWeeksIsSpreadOverItsDays() {
        history.add(Kind.WATER, at("2026-10-26T00:00"), 0).add(Kind.WATER, at("2026-12-05T00:00"), 4000);
        DayTotals totals = totals();
        totals.step(TODAY);
        assertEquals(40, totals.closed().size());
        assertTrue(totals.closed().values().stream().allMatch(d -> d.estimated && Math.abs(d.water - 100) < 1e-3));
    }

    @Test
    void aWrongValueInBetweenIsIgnoredButANewDeviceIsAccepted() {
        long t = at("2026-12-09T10:00");
        double[] values = { 5000, 0, 5012, 3, 4, 5, 6, 7 };
        for (int i = 0; i < values.length; i++) {
            history.add(Kind.WATER, t + i * MINUTE, values[i]);
        }
        assertEquals(12 + 2, day(totals(), "2026-12-09").water, 1e-9);
    }

    @Test
    void aDamagedMonthIsCalculatedAgain() {
        history.add(Kind.WATER, at("2026-12-01T00:00"), 0).add(Kind.WATER, at("2026-12-03T00:00"), 20);
        totals().step(TODAY);
        storage.map.put("2026-12", "{broken");
        DayTotals totals = totals();
        assertTrue(totals.closed().isEmpty());
        assertTrue(totals.step(TODAY));
        assertEquals(2, totals.closed().size());
    }

    @Test
    void daysOfTheTimeChangeHaveAllTheirWater() {
        for (String date : List.of("2026-03-29", "2026-10-25")) {
            WaterBook book = new WaterBook(ZONE);
            long from = LocalDate.parse(date).atStartOfDay(ZONE).toInstant().toEpochMilli();
            long to = LocalDate.parse(date).plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
            for (long t = from; t < to; t += 30 * MINUTE) {
                book.add(Kind.WATER, new CounterTrack.Rise(t, t + 30 * MINUTE, 1));
            }
            assertEquals(1, book.days.size());
            WaterBook.Day day = book.days.get(LocalDate.parse(date));
            assertEquals((to - from) / (30.0 * MINUTE), day.water, 1e-9);
        }
    }

    @Test
    void withoutItemsTheDeviceTellsWhatItKnows() {
        Device device = new Device(storage, history, ZONE);
        LocalDate today = LocalDate.parse("2026-12-29");
        CurrentDataDTO data = data(1300, 1000, 0, 0);
        data.waterTreatedCurrentDay = 200;
        device.update(data, at("2026-12-29T12:00"));
        device.deviceDays(Map.of("Day05_l", 100, "Day06_l", 0, "Day29_l", 50, "Day31_l", 70));
        device.deviceMonths(Map.of("Month11_l", 9000, "Month12_l", 8000));
        assertEquals(java.util.Set.of("2026-12-05", "2026-12-29"), device.days(today).keySet());
        assertEquals(130.0, device.days(today).get("2026-12-05").get("water"));
        assertEquals(260.0, device.days(today).get("2026-12-29").get("water"));
        assertEquals(true, device.days(today).get("2026-12-05").get("estimated"));
        assertFalse(device.days(today).get("2026-12-05").containsKey("salt"));
        assertEquals(java.util.Set.of("2026-11"), device.months(today).keySet());
        assertNull(device.usual(today));
        assertEquals(0, storage.written, "answers of the device are not stored");
    }

    @Test
    void devicesWithoutACounterForTheBlendedWater() {
        assertEquals(700.0, Device.valuesOf(data(0, 700, 0, 0)).get(Kind.WATER));
    }

    @Test
    void theLastRegenerationIsTheLaterOneOfTheColumns() {
        Device device = new Device(storage, history, ZONE);
        assertNull(device.lastRegeneration());
        device.update(data(1, 1, 0, 0), at("2026-12-29T12:00"));
        assertEquals(at("2026-12-28T04:04") + 22_000, device.lastRegeneration());
        assertEquals(at("2026-12-28T04:04"), Device.time("28.12.2026 04:04", ZONE));
        assertEquals(0, Device.time("nonsense", ZONE));
    }

    @Test
    void theNextMaintenanceIsCalculated() {
        assertEquals(Map.of("last", at("2026-01-31T10:00"), "next", at("2026-02-28T10:00")), Device.service("2026-01-31 10:00:00", 1, ZONE));
        assertNull(Device.service("2026-01-31 10:00:00", 0, ZONE));
        assertNull(Device.service("1970-01-01 00:59:59", 6, ZONE));
        assertNull(Device.service(null, 6, ZONE));
    }

    @Test
    void aMaintenanceIsToldOnceWhenItIsDue() {
        Settings settings = Settings.of(Map.of("notification", "true"));
        Device device = new Device(storage, history, ZONE);
        CurrentDataDTO data = data(1000, 800, 0, 0);
        data.regenerativLevel = 80;
        data.lastServiceCustomer = "2026-06-29 11:00:00";
        data.lastServiceTechnician = "2025-04-17 09:13:39";
        device.update(data, at("2026-12-29T08:00"));
        assertEquals(List.of(), due(device, settings, "10:59"));
        assertEquals(List.of("customerService"), due(device, settings, "11:00"));
        assertEquals(List.of(), due(new Device(storage, history, ZONE), settings, "11:01"));
        assertEquals(List.of(), due(device, settings, "12:00"));
        data.lastServiceTechnician = "2025-01-18 12:30:00"; // due in 20 days
        assertEquals(List.of(), due(device, settings, "12:29"));
        assertEquals(List.of(), due(device, settings, "20:00"), "it can wait until the morning");
        assertEquals(List.of(), due(device, Settings.of(Map.of("technicianServiceMonths", "0")), "13:00"));
        assertEquals(List.of("technicianService"), due(device, settings, "13:00"));
        data.lastServiceCustomer = "2026-12-29 12:00:00";
        assertEquals(List.of(), due(device, settings, "14:00"));
    }

    @Test
    void notificationsAreDueOnce() {
        Settings settings = Settings.of(Map.of("notification", "true"));
        Device device = new Device(storage, history, ZONE);
        CurrentDataDTO low = data(1000, 800, 0, 0);
        low.regenerativLevel = 15;
        device.update(low, at("2026-12-29T03:00"));
        assertEquals(List.of(), due(device, settings, "03:00"), "salt can wait until the morning");
        assertEquals(List.of("salt"), due(device, settings, "09:00"));
        assertEquals(List.of(), due(device, settings, "10:00"));
        long t = at("2026-12-29T12:00");
        for (int i = 0; i <= 150; i++) {
            CurrentDataDTO data = data(1000 + i / 4, 800, 0, 0);
            data.regenerativLevel = 15;
            device.update(data, t + i * MINUTE);
        }
        assertEquals(List.of("running"), due(device, settings, "14:30"));
        assertEquals(List.of(), due(device, settings, "14:31"));
    }

    private static List<String> due(Device device, Settings settings, String time) {
        return WaterService.due(device, settings, ZonedDateTime.parse("2026-12-29T" + time + ":00+01:00[Europe/Berlin]"), null);
    }

    @Test
    void waterWhileNobodyIsAtHomeIsToldEveryThreeHours() {
        Settings settings = Settings.of(Map.of("notification", "true"));
        Device device = new Device(storage, history, ZONE);
        long start = at("2026-12-29T08:00");
        List<Integer> told = new ArrayList<>();
        for (int i = 0; i <= 480; i++) { // somebody comes back after 7 hours; a tap is running from the 20th minute on
            CurrentDataDTO data = data(1000 + Math.max(0, i - 20) * 3, 800, 0, 0);
            data.regenerativLevel = 80;
            device.update(data, start + i * MINUTE);
            if (WaterService.due(device, settings, java.time.Instant.ofEpochMilli(start + i * MINUTE).atZone(ZONE), i < 420).contains("absence")) {
                told.add(i);
            }
        }
        assertEquals(List.of(21, 201, 381), told);
        assertEquals(start + 381 * MINUTE, new Device(storage, history, ZONE).absenceNotified(), "known after a restart");
    }

    @Test
    void thePartsOfTheWaterFollowTheSettings() {
        Device device = new Device(storage, history, ZONE);
        CurrentDataDTO data = data(613_000, 488_500, 0, 0);
        device.update(data, at("2026-12-10T12:00"));
        assertEquals(0.8, device.softShareExpected(), 0.01, "without the hardness the mean of all years");
        data.hardnessInDH = 14;
        data.hardnessOutDH = 6;
        assertEquals(0.571, device.softShareExpected(), 0.001);
        assertNull(device.softShareToday(TODAY));
        history.add(Kind.WATER, at("2026-12-10T00:01"), 0).add(Kind.WATER, at("2026-12-10T10:00"), 100);
        history.add(Kind.SOFT, at("2026-12-10T00:01"), 0).add(Kind.SOFT, at("2026-12-10T10:00"), 57);
        assertEquals(0.57, new Device(storage, history, ZONE).softShareToday(TODAY), 0.001);
    }

    @Test
    void howOftenItRegeneratesLately() {
        for (int d = 1; d <= 9; d++) {
            history.add(Kind.WATER, at("2026-12-0" + d + "T00:00"), d * 100).add(Kind.REGENERATIONS, at("2026-12-0" + d + "T00:00"), d / 2);
        }
        Device device = new Device(storage, history, ZONE);
        assertNull(device.regenerationDays(TODAY));
        device.totals.step(TODAY);
        assertEquals(2, device.regenerationDays(TODAY), 0.3);
    }

    private static CurrentDataDTO resin(String last, double capacity) {
        CurrentDataDTO data = data(1000, 800, 0, 100);
        data.lastRegenerationColumn1 = last;
        data.capacityColumn1 = capacity;
        data.regenerationCountColumn2 = -1;
        data.hardnessInDH = 14;
        data.hardnessOutDH = 7;
        return data;
    }

    @Test
    void whatIsLeftAfterARegenerationIsTakenAsFull() {
        Device device = new Device(storage, history, ZONE);
        device.update(resin("2026-12-28 04:04:22", 3_000_000), at("2026-12-30T12:00"));
        assertNull(device.resinLeft());
        assertEquals(new Resin.Next(at("2026-12-31T04:04") + 22_000, false), device.nextRegeneration(TODAY, at("2026-12-30T12:00")));
        assertEquals(3_000_000 / 1000.0 / 14 / 0.5, device.litresLeft(), 1e-6);
        device.update(resin("2026-12-31 03:00:00", 2_000_000), at("2026-12-31T03:01"));
        device.update(resin("2026-12-31 03:00:00", 10_000_000), at("2026-12-31T03:40"));
        device.update(resin("2026-12-31 03:00:00", 4_000_000), at("2026-12-31T20:00"));
        assertEquals(0.4, device.resinLeft(), 1e-9);
        Device later = new Device(storage, history, ZONE); // after a restart
        later.update(resin("2026-12-31 03:00:00", 2_500_000), at("2026-12-31T21:00"));
        assertEquals(0.25, later.resinLeft(), 1e-9);
        assertNull(later.regeneratingSince(at("2026-12-31T21:00")));
        later.update(resin("2026-12-31 03:00:00", 0), at("2027-01-01T02:00"));
        later.update(resin("2026-12-31 03:00:00", 0), at("2027-01-01T02:30"));
        assertEquals(at("2027-01-01T02:00"), later.regeneratingSince(at("2027-01-01T02:30")));
        assertNull(later.regeneratingSince(at("2027-01-01T06:00")), "it never takes that long");
        Device started = new Device(storage, history, ZONE);
        started.update(resin("2026-12-31 03:00:00", 0), at("2027-01-01T02:30"));
        assertEquals(1, started.regeneratingSince(at("2027-01-01T02:31")), "running, but since when?");
        Device without = new Device(new MemoryStorage(), history, ZONE);
        without.update(resin("2026-12-31 03:00:00", 0), at("2027-01-01T02:30"));
        assertNull(without.regeneratingSince(at("2027-01-01T02:31")), "it may never tell a capacity");
        without.update(resin("2026-12-31 03:00:00", 5), at("2027-01-01T02:32"));
        without.update(resin("2026-12-31 03:00:00", 0), at("2027-01-01T02:33"));
        assertEquals(at("2027-01-01T02:33"), without.regeneratingSince(at("2027-01-01T02:34")));
        CurrentDataDTO two = resin("2026-12-31 03:00:00", 2_500_000);
        two.regenerationCountColumn2 = 90;
        later.update(two, at("2026-12-31T21:01"));
        assertNull(later.resinLeft());
        assertNull(later.nextRegeneration(TODAY, at("2026-12-31T21:01")));
    }

    @Test
    void theNextRegenerationFollowsTheRules() {
        long last = at("2026-12-28T04:00"), noon = at("2026-12-28T12:00");
        assertEquals(new Resin.Next(at("2026-12-29T02:00"), false), Resin.next(noon, last, 0.5, 0.3, ZONE), "less than 40 % at night");
        assertEquals(new Resin.Next(at("2026-12-30T02:00"), false), Resin.next(noon, last, 0.8, 0.3, ZONE), "not in the first night");
        assertEquals(new Resin.Next(at("2026-12-31T04:00"), false), Resin.next(noon, last, 1.0, 0.1, ZONE), "after 72 hours");
        assertEquals(new Resin.Next(at("2026-12-31T04:00"), false), Resin.next(noon, last, 0.9, 0.0, ZONE), "nobody at home");
        Resin.Next used = Resin.next(noon, last, 0.1, 0.34, ZONE); // 2 % an hour
        assertTrue(used.daytime() && Math.abs(used.time() - at("2026-12-28T17:00")) <= 15 * MINUTE, used.toString());
        assertNull(Resin.next(at("2026-12-31T04:01"), last, 0.5, 0.3, ZONE), "it is late");
    }
}
