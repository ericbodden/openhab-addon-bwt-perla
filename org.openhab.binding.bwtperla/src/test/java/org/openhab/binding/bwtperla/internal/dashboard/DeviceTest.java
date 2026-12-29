package org.openhab.binding.bwtperla.internal.dashboard;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.binding.bwtperla.internal.dashboard.Device.Sample;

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

    private static WaterBook.Day day(Device device, String date) {
        WaterBook.Day day = device.book.days.get(LocalDate.parse(date));
        assertNotNull(day, date);
        return day;
    }

    @Test
    void theFirstValueIsNoConsumption() {
        Device device = new Device(storage, ZONE);
        device.update(data(612802, 488416, 448257, 1366), at("2026-12-29T10:00"));
        assertTrue(device.book.days.isEmpty());
        device.update(data(612812, 488424, 448257, 1366), at("2026-12-29T10:01"));
        assertEquals(10, day(device, "2026-12-29").water, 1e-9);
        assertEquals(8, day(device, "2026-12-29").soft, 1e-9);
        assertEquals(10, day(device, "2026-12-29").waterSlots[20], 1e-9);
    }

    @Test
    void nothingIsLostWhileOpenhabIsNotRunning() {
        Device device = new Device(storage, ZONE);
        device.update(data(1000, 800, 0, 0), at("2026-12-28T20:00"));
        device.update(data(1010, 808, 0, 0), at("2026-12-28T20:01"));
        device.save(at("2026-12-28T20:01"));
        Device later = new Device(storage, ZONE);
        later.update(data(1250, 1000, 330, 1), at("2026-12-29T04:01"));
        assertEquals(10 + 240.0 * 239 / 480, day(later, "2026-12-28").water, 1e-6);
        assertEquals(240.0 * 241 / 480, day(later, "2026-12-29").water, 1e-6);
        assertTrue(day(later, "2026-12-29").estimated);
        assertNull(day(later, "2026-12-29").waterSlots, "nobody knows when it was used");
        assertEquals(330, day(later, "2026-12-28").salt + day(later, "2026-12-29").salt, 1e-6);
    }

    @Test
    void aWrongValueInBetweenIsIgnoredButANewDeviceIsAccepted() {
        Device device = new Device(storage, ZONE);
        long t = at("2026-12-29T10:00");
        device.update(data(5000, 4000, 0, 0), t);
        device.update(data(0, 0, 0, 0), t + MINUTE);
        device.update(data(5012, 4010, 0, 0), t + 2 * MINUTE);
        assertEquals(12, day(device, "2026-12-29").water, 1e-9);
        for (int i = 3; i < 8; i++) {
            device.update(data(i, i, 0, 0), t + i * MINUTE);
        }
        assertEquals(12 + 2, day(device, "2026-12-29").water, 1e-9);
    }

    @Test
    void itWritesAtMostOnceAnHour() {
        Device device = new Device(storage, ZONE);
        long t = at("2026-12-29T10:00");
        for (int i = 0; i < 180; i++) {
            device.update(data(i, i, 0, 0), t + i * MINUTE);
        }
        assertTrue(storage.written <= 6, "written " + storage.written);
        device.save(t + 180 * MINUTE);
        assertEquals(179, day(new Device(storage, ZONE), "2026-12-29").water, 1e-6);
    }

    @Test
    void aDamagedMonthDoesNotStopTheRest() {
        storage.put("2026-11", "{broken");
        storage.put("2026-12", "{\"2026-12-01\":{\"water\":120.0,\"soft\":90.0,\"salt\":0.0,\"regenerations\":0.0,\"estimated\":false}}");
        assertEquals(120, day(new Device(storage, ZONE), "2026-12-01").water);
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
            assertEquals(day.water, Arrays.stream(day.waterSlots).sum(), 1e-9);
        }
    }

    @Test
    void olderValuesEndWhereTheRecordingBegins() {
        Device device = new Device(storage, ZONE);
        long begin = at("2026-12-29T12:00");
        device.update(data(10_000, 8000, 5000, 20), begin);
        device.update(data(10_006, 8004, 5000, 20), begin + MINUTE);
        List<Sample> water = new ArrayList<>();
        for (int h = 60; h > 0; h--) {
            water.add(new Sample(begin - h * 60 * MINUTE, 10_000 - h * 10));
        }
        water.add(new Sample(begin + 5 * MINUTE, 10_050)); // recorded by ourselves already
        device.importOlder(Map.of(Kind.WATER, water), begin + 6 * MINUTE);
        assertEquals(120 + 6, day(device, "2026-12-29").water, 1e-6);
        assertEquals(240, day(device, "2026-12-28").water, 1e-6);
        assertFalse(day(device, "2026-12-28").estimated);
        assertTrue(new Device(storage, ZONE).state.imported);
    }

    @Test
    void theDeviceFillsInDaysAndMonthsNobodyRecorded() {
        Device device = new Device(storage, ZONE);
        long now = at("2026-12-29T12:00");
        device.update(data(1300, 1000, 0, 0), now);
        device.deviceDays(Map.of("Day05_l", 100, "Day06_l", 0, "Day29_l", 50, "Day31_l", 70), now);
        device.deviceMonths(Map.of("Month11_l", 9000, "Month12_l", 8000), now);
        assertEquals(1, device.days().size());
        assertEquals(130.0, device.days().get("2026-12-05").get("water"));
        assertEquals(true, device.days().get("2026-12-05").get("estimated"));
        assertFalse(device.days().get("2026-12-05").containsKey("salt"));
        assertEquals(java.util.Set.of("2026-11"), device.months().keySet());
        device.update(data(1301, 1001, 0, 0), now + MINUTE);
        assertEquals(1.0, device.days().get("2026-12-29").get("water"));
    }

    @Test
    void devicesWithoutACounterForTheBlendedWater() {
        assertEquals(700.0, Device.valuesOf(data(0, 700, 0, 0)).get(Kind.WATER));
    }

    @Test
    void theLastRegenerationIsTheLaterOneOfTheColumns() {
        Device device = new Device(storage, ZONE);
        assertNull(device.lastRegeneration());
        device.update(data(1, 1, 0, 0), at("2026-12-29T12:00"));
        assertEquals(at("2026-12-28T04:04") + 22_000, device.lastRegeneration());
        assertEquals(at("2026-12-28T04:04"), Device.time("28.12.2026 04:04", ZONE));
        assertEquals(0, Device.time("nonsense", ZONE));
    }

    @Test
    void notificationsAreDueOnce() {
        Settings settings = Settings.of(Map.of("notification", "true"));
        Device device = new Device(storage, ZONE);
        CurrentDataDTO low = data(1000, 800, 0, 0);
        low.regenerativRemainingDays = 10;
        device.update(low, at("2026-12-29T03:00"));
        assertEquals(List.of(), due(device, settings, "03:00"), "salt can wait until the morning");
        assertEquals(List.of("salt"), due(device, settings, "09:00"));
        assertEquals(List.of(), due(device, settings, "10:00"));
        long t = at("2026-12-29T12:00");
        for (int i = 0; i <= 150; i++) {
            CurrentDataDTO data = data(1000 + i / 4, 800, 0, 0);
            data.regenerativRemainingDays = 10;
            device.update(data, t + i * MINUTE);
        }
        assertEquals(List.of("running"), due(device, settings, "14:30"));
        assertEquals(List.of(), due(device, settings, "14:31"));
    }

    private static List<String> due(Device device, Settings settings, String time) {
        return WaterService.due(device, settings, ZonedDateTime.parse("2026-12-29T" + time + ":00+01:00[Europe/Berlin]"));
    }
}
