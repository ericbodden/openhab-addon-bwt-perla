package org.openhab.binding.bwtperla.internal.dashboard;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Settings of the dashboard; everything is optional.
 *
 * @param waterPrice price of a cubic metre, 0 if unknown
 * @param wastewaterPrice price of a cubic metre, 0 if unknown
 * @param saltPrice price of a kilogram, 0 if unknown
 * @param currency code like EUR
 * @param continuousHours after how many hours of running water to give a hint
 * @param saltLevel level in percent from which on salt counts as low, 0 for never
 * @param recipients addresses at myopenHAB, empty for everybody
 */
@NonNullByDefault
record Settings(double waterPrice, double wastewaterPrice, double saltPrice, String currency, double continuousHours,
        double saltLevel, boolean notification, List<String> recipients) {

    static Settings of(Map<String, @Nullable Object> config) {
        String currency = text(config, "currency", "EUR").toUpperCase();
        return new Settings(number(config, "waterPrice", 0, 0), number(config, "wastewaterPrice", 0, 0),
                number(config, "saltPrice", 0, 0), currency.matches("[A-Z]{3}") ? currency : "EUR",
                number(config, "continuousHours", 2, 0.5), Math.min(100, number(config, "saltLevel", 20, 0)),
                Boolean.parseBoolean(text(config, "notification", "false")),
                Stream.of(text(config, "notificationRecipients", "").split("[,;\\s]+")).filter(r -> !r.isEmpty())
                        .distinct().toList());
    }

    boolean isSaltLow(double level) {
        return saltLevel > 0 && level >= 0 && level <= saltLevel;
    }

    private static double number(Map<String, @Nullable Object> config, String key, double otherwise, double min) {
        try {
            double value = Double.parseDouble(text(config, key, "").replace(',', '.'));
            return Double.isFinite(value) ? Math.max(min, value) : otherwise;
        } catch (NumberFormatException e) {
            return otherwise;
        }
    }

    private static String text(Map<String, @Nullable Object> config, String key, String otherwise) {
        Object value = config.get(key);
        String text = value == null ? "" : value.toString().trim();
        return text.isEmpty() ? otherwise : text;
    }
}
