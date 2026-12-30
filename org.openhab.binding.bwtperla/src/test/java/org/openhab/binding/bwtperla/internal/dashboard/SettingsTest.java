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
        assertEquals(20, settings.saltLevel());
        assertTrue(settings.isSaltLow(20));
        assertFalse(settings.isSaltLow(21));
        assertFalse(Settings.of(Map.of("saltLevel", "0")).isSaltLow(0), "0 switches it off");
        assertFalse(settings.notification());
        assertEquals("", settings.presenceItem());
        assertEquals(6, settings.customerMonths());
        assertEquals(20, settings.technicianLeadDays());
        assertEquals(0, Settings.of(Map.of("technicianServiceMonths", new BigDecimal("0"))).technicianMonths());
    }

    @Test
    void onlyColorsReachTheStyleSheet() {
        Settings settings = Settings.of(Map.of("color.light.soft", "#112233", "color.dark.salt", "red;}body{display:none"));
        assertEquals(Map.of("light", Map.of("soft", "#112233"), "dark", Map.of()), settings.colors());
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
        assertEquals(612798, ItemHistory.value(new QuantityType<>("612.798 m³"), Kind.WATER), 1e-6);
        assertEquals(448257, ItemHistory.value(new QuantityType<>("448.257 kg"), Kind.SALT), 1e-6);
        assertEquals(1366, ItemHistory.value(new DecimalType(1366), Kind.REGENERATIONS));
        assertEquals(37, ItemHistory.value(new QuantityType<>("0.37"), Kind.LEVEL), 1e-9);
        assertEquals(37, ItemHistory.value(new QuantityType<>("37 %"), Kind.LEVEL), 1e-9);
        assertNull(ItemHistory.value(new StringType("x"), Kind.WATER));
        assertNull(ItemHistory.value(new QuantityType<>("5 °C"), Kind.WATER));
    }
}
