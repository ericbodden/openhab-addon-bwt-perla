package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import javax.measure.Unit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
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
import org.openhab.core.persistence.registry.PersistenceServiceConfiguration;
import org.openhab.core.persistence.registry.PersistenceServiceConfigurationRegistry;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.link.ItemChannelLinkRegistry;
import org.openhab.core.types.State;

/**
 * Reads the counters from the persistence service of openHAB, using the items linked to their channels.
 */
@NonNullByDefault
class ItemHistory implements CounterHistory {
    private static final long HOUR = 60 * 60_000L;
    private static final long DAY = 24 * HOUR;
    private static final long CHOICE_VALID = 5 * 60_000L;

    private record Choice(@Nullable String item, long time) {
    }

    private final ThingUID thing;
    private final ItemRegistry items;
    private final ItemChannelLinkRegistry links;
    private final PersistenceServiceRegistry services;
    private final PersistenceServiceConfigurationRegistry configurations;
    private final ZoneId zone;
    private final Map<Kind, Choice> choices = new ConcurrentHashMap<>();

    ItemHistory(ThingUID thing, ItemRegistry items, ItemChannelLinkRegistry links, PersistenceServiceRegistry services,
            PersistenceServiceConfigurationRegistry configurations, ZoneId zone) {
        this.thing = thing;
        this.items = items;
        this.links = links;
        this.services = services;
        this.configurations = configurations;
        this.zone = zone;
    }

    /** The default service, else any that can be queried for a period */
    private @Nullable QueryablePersistenceService service() {
        if (services.getDefault() instanceof QueryablePersistenceService q && !"mapdb".equals(q.getId())) {
            return q;
        }
        TreeMap<String, QueryablePersistenceService> others = new TreeMap<>();
        for (PersistenceService s : services.getAll()) {
            if (s instanceof QueryablePersistenceService q && !"mapdb".equals(q.getId())) { // only latest values
                others.put(q.getId(), q);
            }
        }
        QueryablePersistenceService rrd4j = others.get("rrd4j");
        return rrd4j != null ? rrd4j : others.isEmpty() ? null : others.firstEntry().getValue();
    }

    @Override
    public @Nullable String source(Kind kind) {
        QueryablePersistenceService service = service();
        String item = service == null ? null : item(service, kind);
        return service == null || item == null ? null : service.getId() + ":" + item;
    }

    /** The linked item with a history; the first one by name if there are several */
    private @Nullable String item(QueryablePersistenceService service, Kind kind) {
        long now = System.currentTimeMillis();
        Choice known = choices.get(kind);
        if (known != null && now - known.time() < CHOICE_VALID) {
            return known.item();
        }
        String found = null;
        for (String name : new TreeSet<>(links.getLinkedItemNames(new ChannelUID(thing, "current-data", kind.channel)))) {
            if (found == null && (!query(service, name, kind, now - DAY, now).isEmpty()
                    || !query(service, name, kind, now - 90 * DAY, now).isEmpty())) {
                found = name;
            }
        }
        choices.put(kind, new Choice(found, now));
        return found;
    }

    @Override
    public List<Sample> read(Kind kind, long from, long to) {
        QueryablePersistenceService service = service();
        String name = service == null ? null : item(service, kind);
        Item item = name == null ? null : items.get(name);
        if (service == null || name == null || item == null) {
            return List.of();
        }
        // rrd4j keeps averages of numbers with a unit and gives them the time at which their period ends
        boolean averages = "rrd4j".equals(service.getId()) && item.getType().contains(":");
        List<Sample> samples = query(service, name, kind, from, to + (averages ? HOUR : 0));
        long shift = averages ? period(samples) / 2 : 0;
        return samples.stream().map(s -> new Sample(s.time() - shift, s.value()))
                .filter(s -> s.time() >= from && s.time() < to).toList();
    }

    private List<Sample> query(QueryablePersistenceService service, String item, Kind kind, long from, long to) {
        PersistenceServiceConfiguration configuration = configurations.get(service.getId());
        String alias = configuration == null ? null : configuration.getAliases().get(item);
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
                case LEVEL -> Units.PERCENT;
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
