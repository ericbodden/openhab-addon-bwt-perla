package org.openhab.binding.bwtperla.internal.dashboard;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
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
 * @param customerMonths months between two maintenances by the operator, 0 to show none
 * @param technicianMonths the same for a service technician
 * @param technicianLeadDays how many days earlier to tell that a technician is needed
 * @param colors by theme (light, dark) and part (soft, mixed, salt) as #rrggbb
 * @param presenceItem item that is OFF while nobody is at home, empty for none
 * @param recipients addresses at myopenHAB, empty for everybody
 */
@NonNullByDefault
record Settings(double waterPrice, double wastewaterPrice, double saltPrice, String currency, double continuousHours,
        double saltLevel, int customerMonths, int technicianMonths, int technicianLeadDays,
        Map<String, Map<String, String>> colors, boolean notification, String presenceItem,
        List<String> recipients) {
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    static Settings of(Map<String, @Nullable Object> config) {
        String currency = text(config, "currency", "EUR").toUpperCase();
        return new Settings(number(config, "waterPrice", 0, 0), number(config, "wastewaterPrice", 0, 0),
                number(config, "saltPrice", 0, 0), currency.matches("[A-Z]{3}") ? currency : "EUR",
                number(config, "continuousHours", 2, 0.5), Math.min(100, number(config, "saltLevel", 20, 0)),
                months(config, "customerServiceMonths", 6), months(config, "technicianServiceMonths", 24),
                (int) Math.min(365, number(config, "technicianServiceLeadDays", 20, 0)),
                Map.of("light", colors(config, "color.light."), "dark", colors(config, "color.dark.")),
                Boolean.parseBoolean(text(config, "notification", "false")), text(config, "presenceItem", ""),
                Stream.of(text(config, "notificationRecipients", "").split("[,;\\s]+")).filter(r -> !r.isEmpty())
                        .distinct().toList());
    }

    private static Map<String, String> colors(Map<String, @Nullable Object> config, String prefix) {
        Map<String, String> colors = new TreeMap<>();
        for (String part : List.of("soft", "mixed", "salt")) {
            String color = text(config, prefix + part, "");
            if (COLOR.matcher(color).matches()) { // ends up in a style sheet
                colors.put(part, color);
            }
        }
        return colors;
    }

    boolean isSaltLow(double level) {
        return saltLevel > 0 && level >= 0 && level <= saltLevel;
    }

    private static int months(Map<String, @Nullable Object> config, String key, int otherwise) {
        return (int) Math.min(120, number(config, key, otherwise, 0));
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
