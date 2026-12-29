package org.openhab.binding.bwtperla.internal.dashboard;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;

class SettingsTest {
    @Test
    void everythingIsOptional() {
        Settings settings = Settings.of(Map.of());
        assertEquals(0, settings.waterPrice());
        assertEquals("EUR", settings.currency());
        assertEquals(2, settings.continuousHours());
        assertEquals(14, settings.saltDays());
        assertFalse(settings.notification());
    }

    @Test
    void nonsenseIsIgnored() {
        Settings settings = Settings.of(Map.of("waterPrice", "2,15", "saltPrice", "-3", "currency", "<b>", "continuousHours",
                new BigDecimal("0"), "notificationRecipients", " a@example.org; b@example.org,a@example.org"));
        assertEquals(2.15, settings.waterPrice());
        assertEquals(0, settings.saltPrice());
        assertEquals("EUR", settings.currency());
        assertEquals(0.5, settings.continuousHours());
        assertEquals(List.of("a@example.org", "b@example.org"), settings.recipients());
    }

    @Test
    void storedStatesMayHaveAnyUnit() {
        assertEquals(612798, HistoryImport.value(new QuantityType<>("612.798 m³"), Kind.WATER), 1e-6);
        assertEquals(448257, HistoryImport.value(new QuantityType<>("448.257 kg"), Kind.SALT), 1e-6);
        assertEquals(1366, HistoryImport.value(new DecimalType(1366), Kind.REGENERATIONS));
        assertNull(HistoryImport.value(new StringType("x"), Kind.WATER));
        assertNull(HistoryImport.value(new QuantityType<>("5 °C"), Kind.WATER));
    }
}
