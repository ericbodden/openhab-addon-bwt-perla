package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.measure.Unit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.dashboard.Device.Sample;
import org.openhab.core.items.Item;
import org.openhab.core.items.ItemRegistry;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.unit.SIUnits;
import org.openhab.core.library.unit.Units;
import org.openhab.core.persistence.FilterCriteria;
import org.openhab.core.persistence.FilterCriteria.Ordering;
import org.openhab.core.persistence.HistoricItem;
import org.openhab.core.persistence.PersistenceService;
import org.openhab.core.persistence.PersistenceServiceRegistry;
import org.openhab.core.persistence.QueryablePersistenceService;
import org.openhab.core.persistence.config.PersistenceServiceConfiguration;
import org.openhab.core.persistence.registry.PersistenceServiceConfigurationRegistry;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.link.ItemChannelLinkRegistry;
import org.openhab.core.types.State;

/**
 * Reads the counters a persistence service has stored before the add-on recorded them itself. Needs items linked to
 * the counters; without them there is nothing to import.
 */
@NonNullByDefault
class HistoryImport {
    private static final long DAY = 24 * 60 * 60_000L;
    private static final long HOUR = 60 * 60_000L;
    private static final int WEEKS = 520;
    /** So many weeks without values are the beginning of the history */
    private static final int EMPTY_WEEKS = 13;
    private static final int PAUSE = 40;

    private final ItemRegistry items;
    private final ItemChannelLinkRegistry links;
    private final PersistenceServiceRegistry services;
    private final PersistenceServiceConfigurationRegistry configurations;
    private final ZoneId zone;

    HistoryImport(ItemRegistry items, ItemChannelLinkRegistry links, PersistenceServiceRegistry services,
            PersistenceServiceConfigurationRegistry configurations, ZoneId zone) {
        this.items = items;
        this.links = links;
        this.services = services;
        this.configurations = configurations;
        this.zone = zone;
    }

    /** @return samples of the counters before the given times, oldest first */
    Map<Kind, List<Sample>> read(ThingUID thing, Map<Kind, Long> before) throws InterruptedException {
        Map<Kind, List<Sample>> result = new EnumMap<>(Kind.class);
        for (Map.Entry<Kind, Long> entry : before.entrySet()) {
            Kind kind = entry.getKey();
            List<Sample> best = List.of();
            for (String name : links.getLinkedItemNames(new ChannelUID(thing, "current-data", kind.channel))) {
                Item item = items.get(name);
                for (QueryablePersistenceService service : item == null ? List.<QueryablePersistenceService> of() : queryable()) {
                    List<Sample> samples = read(service, item, kind, entry.getValue());
                    // the longest history is the best one
                    if (!samples.isEmpty() && (best.isEmpty() || samples.get(0).time() < best.get(0).time())) {
                        best = samples;
                    }
                }
            }
            if (!best.isEmpty()) {
                result.put(kind, best);
            }
        }
        return result;
    }

    private List<QueryablePersistenceService> queryable() {
        List<QueryablePersistenceService> list = new ArrayList<>();
        for (PersistenceService service : services.getAll()) {
            if (service instanceof QueryablePersistenceService q && !"mapdb".equals(q.getId())) { // only latest values
                list.add(q);
            }
        }
        return list;
    }

    private List<Sample> read(QueryablePersistenceService service, Item item, Kind kind, long before)
            throws InterruptedException {
        PersistenceServiceConfiguration configuration = configurations.get(service.getId());
        String alias = configuration == null ? null : configuration.getAliases().get(item.getName());
        // rrd4j keeps averages of numbers with a unit and gives them the time at which their period ends
        boolean averages = "rrd4j".equals(service.getId()) && item.getType().contains(":");
        TreeMap<Long, Double> all = new TreeMap<>();
        int empty = 0;
        for (int week = 0; week < WEEKS && empty < EMPTY_WEEKS; week++) {
            // the last week day by day, as rrd4j is more precise for recent times
            long to = before - week * 7 * DAY, step = week == 0 ? DAY : 7 * DAY;
            int found = 0;
            for (long end = to; end > to - 7 * DAY; end -= step) {
                List<Sample> part = query(service, item.getName(), alias, kind, end - step, end + (averages ? HOUR : 0));
                long shift = averages ? period(part) / 2 : 0, from = end - step, until = end;
                part.stream().map(s -> new Sample(s.time() - shift, s.value()))
                        .filter(s -> s.time() >= from && s.time() < until).forEach(s -> all.put(s.time(), s.value()));
                found += part.size();
                Thread.sleep(PAUSE); // other things in openHAB matter more
            }
            empty = found == 0 ? empty + 1 : 0;
        }
        List<Sample> samples = new ArrayList<>();
        all.forEach((time, value) -> samples.add(new Sample(time, value)));
        return samples;
    }

    private List<Sample> query(QueryablePersistenceService service, String item, @Nullable String alias, Kind kind,
            long from, long to) {
        FilterCriteria filter = new FilterCriteria().setItemName(item)
                .setBeginDate(Instant.ofEpochMilli(from).atZone(zone))
                .setEndDate(Instant.ofEpochMilli(Math.min(to, System.currentTimeMillis())).atZone(zone))
                .setOrdering(Ordering.ASCENDING);
        List<Sample> samples = new ArrayList<>();
        for (HistoricItem h : service.query(filter, alias)) {
            Double value = value(h.getState(), kind);
            if (value != null) {
                samples.add(new Sample(h.getInstant().toEpochMilli(), value));
            }
        }
        samples.sort(Comparator.comparingLong(Sample::time));
        return samples;
    }

    /** Median distance, 0 for values stored every few minutes */
    static long period(List<Sample> samples) {
        if (samples.size() < 3) {
            return 0;
        }
        long[] spans = new long[samples.size() - 1];
        for (int i = 1; i < samples.size(); i++) {
            spans[i - 1] = samples.get(i).time() - samples.get(i - 1).time();
        }
        Arrays.sort(spans);
        long median = spans[spans.length / 2];
        return median < 5 * 60_000 ? 0 : median;
    }

    /** The unit of the state decides; plain numbers count as litres and grams. */
    static @Nullable Double value(State state, Kind kind) {
        double value;
        if (state instanceof QuantityType<?> quantity) {
            Unit<?> unit = switch (kind) {
                case WATER, SOFT -> Units.LITRE;
                case SALT -> SIUnits.GRAM;
                case REGENERATIONS -> Units.ONE;
            };
            QuantityType<?> converted = quantity.toUnit(unit);
            if (converted == null) {
                return null;
            }
            value = converted.doubleValue();
        } else if (state instanceof DecimalType decimal) {
            value = decimal.doubleValue();
        } else {
            return null;
        }
        return Double.isFinite(value) ? value : null;
    }
}
