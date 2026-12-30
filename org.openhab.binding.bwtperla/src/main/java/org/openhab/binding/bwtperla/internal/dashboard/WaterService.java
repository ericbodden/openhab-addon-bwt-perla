package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.binding.bwtperla.internal.handler.DeviceListener;
import org.openhab.binding.bwtperla.internal.kit.CloudConnector;
import org.openhab.binding.bwtperla.internal.kit.Startup;
import org.openhab.core.common.ThreadPoolManager;
import org.openhab.core.config.core.ConfigurableService;
import org.openhab.core.i18n.LocaleProvider;
import org.openhab.core.i18n.TimeZoneProvider;
import org.openhab.core.i18n.TranslationProvider;
import org.openhab.core.items.Item;
import org.openhab.core.items.ItemRegistry;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.persistence.PersistenceServiceRegistry;
import org.openhab.core.persistence.registry.PersistenceServiceConfigurationRegistry;
import org.openhab.core.service.StartLevelService;
import org.openhab.core.storage.Storage;
import org.openhab.core.storage.StorageService;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.link.ItemChannelLinkRegistry;
import org.openhab.core.types.State;
import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Knows all devices, keeps the totals of their days up to date and sends notifications if the user wants them.
 */
@Component(service = { WaterService.class, DeviceListener.class }, configurationPid = WaterService.PID, //
        property = Constants.SERVICE_PID + "=" + WaterService.PID)
@ConfigurableService(category = "ui", label = "Water Dashboard", description_uri = "ui:waterdashboard")
@NonNullByDefault
public class WaterService implements DeviceListener {
    static final String PID = "org.openhab.waterdashboard";
    private static final String STORAGE = "org.openhab.bwtperla.";
    /** The page may ask more often, the device is not bothered */
    private static final long REFRESH = 9_000;

    /** A device with a page to look at */
    record Connected(String label, Runnable refresh, Device device) {
    }

    private final Logger logger = LoggerFactory.getLogger(WaterService.class);
    private final Map<String, Connected> devices = new ConcurrentSkipListMap<>();
    private final Map<String, Long> asked = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = ThreadPoolManager
            .getScheduledPool(ThreadPoolManager.THREAD_POOL_NAME_COMMON);
    private final ScheduledFuture<?> job;
    private final BundleContext context;
    private final StorageService storage;
    private final TimeZoneProvider timeZone;
    private final ItemRegistry items;
    private final ItemChannelLinkRegistry links;
    private final PersistenceServiceRegistry persistence;
    private final PersistenceServiceConfigurationRegistry persistenceConfig;
    private final Startup startup;
    private final LocaleProvider locale;
    private final TranslationProvider translation;
    private volatile Settings settings;
    private String missingItem = "";

    @Activate
    public WaterService(BundleContext context, Map<String, @Nullable Object> config,
            final @Reference StorageService storage, final @Reference TimeZoneProvider timeZone,
            final @Reference StartLevelService startLevel, final @Reference ItemRegistry items,
            final @Reference ItemChannelLinkRegistry links, final @Reference PersistenceServiceRegistry persistence,
            final @Reference PersistenceServiceConfigurationRegistry persistenceConfig,
            final @Reference LocaleProvider locale, final @Reference TranslationProvider translation) {
        this.context = context;
        this.storage = storage;
        this.timeZone = timeZone;
        this.locale = locale;
        this.translation = translation;
        startup = new Startup(startLevel);
        this.items = items;
        this.links = links;
        this.persistence = persistence;
        this.persistenceConfig = persistenceConfig;
        settings = Settings.of(config);
        job = scheduler.scheduleWithFixedDelay(this::run, 20, 60, TimeUnit.SECONDS);
    }

    @Modified
    protected void modified(Map<String, @Nullable Object> config) {
        settings = Settings.of(config);
    }

    @Deactivate
    protected void deactivate() {
        job.cancel(true);
    }

    Settings settings() {
        return settings;
    }

    ZoneId zone() {
        return timeZone.getTimeZone();
    }

    Map<String, Connected> devices() {
        return devices;
    }

    LocalDate currentDate() {
        return LocalDate.now(zone());
    }

    /** Items and persistence services appear one after the other at the start, so wait until all are there */
    private void run() {
        if (!startup.isComplete()) {
            return;
        }
        devices.forEach((id, connected) -> {
            try {
                connected.device().totals.step(currentDate());
                if (settings.notification()) {
                    notify(connected.device());
                }
            } catch (RuntimeException e) {
                logger.warn("The consumption could not be calculated, trying again later: {}", e.toString());
            }
        });
    }

    /** The page is being looked at, so it should show what is happening now */
    void refresh(String id) {
        Connected connected = devices.get(id);
        long now = System.currentTimeMillis();
        if (connected != null && now - Math.max(connected.device().updated, asked.getOrDefault(id, 0L)) >= REFRESH) {
            asked.put(id, now);
            connected.refresh().run();
        }
    }

    // ---- answers of the devices ----

    @Override
    public void started(ThingUID uid, String label, Runnable refresh) {
        String id = uid.getAsString();
        Storage<String> own = storage.getStorage(STORAGE + id.replace(':', '_'), WaterService.class.getClassLoader());
        devices.put(id, new Connected(label, refresh, new Device(own,
                new ItemHistory(uid, items, links, persistence, persistenceConfig, zone()), zone())));
    }

    @Override
    public void stopped(ThingUID uid) {
        devices.remove(uid.getAsString());
    }

    @Override
    public void offline(ThingUID uid) {
        Connected connected = devices.get(uid.getAsString());
        if (connected != null) {
            connected.device().online = false;
        }
    }

    @Override
    public void current(ThingUID uid, CurrentDataDTO data) {
        Connected connected = devices.get(uid.getAsString());
        if (connected != null) {
            connected.device().update(data, System.currentTimeMillis());
        }
    }

    @Override
    public void monthly(ThingUID uid, Map<String, Integer> litres) {
        Connected connected = devices.get(uid.getAsString());
        if (connected != null) {
            connected.device().deviceDays(litres);
        }
    }

    @Override
    public void yearly(ThingUID uid, Map<String, Integer> litres) {
        Connected connected = devices.get(uid.getAsString());
        if (connected != null) {
            connected.device().deviceMonths(litres);
        }
    }

    // ---- notifications ----

    /** @return whether nobody is at home, null if this is not known */
    private @Nullable Boolean away() {
        String name = settings.presenceItem();
        Item item = name.isEmpty() ? null : items.get(name);
        if (!name.isEmpty() && item == null && !name.equals(missingItem)) {
            logger.warn("The item '{}' for the presence does not exist, so there are no notifications about water while nobody is at home", name);
        }
        missingItem = item == null ? name : "";
        return item == null ? null : isAway(item.getState());
    }

    static @Nullable Boolean isAway(State state) {
        OnOffType present = state.as(OnOffType.class);
        return present == null ? null : (Boolean) (present == OnOffType.OFF);
    }

    /** Which notifications are due now; those about running water, salt and maintenance are only due once */
    static List<String> due(Device device, Settings settings, ZonedDateTime now, @Nullable Boolean away) {
        synchronized (device) {
            CurrentDataDTO data = device.current;
            if (data == null) {
                return List.of();
            }
            boolean running = device.flow.isLongerThan(settings.continuousHours());
            boolean tellRunning = running && !device.continuousNotified;
            device.continuousNotified = running;
            double level = data.regenerativLevel;
            LocalTime time = now.toLocalTime(); // salt and maintenance can wait until the morning
            boolean daytime = time.getHour() >= 9 && time.getHour() < 20;
            boolean tellSalt = !device.isSaltNotified() && settings.isSaltLow(level) && daytime;
            if (tellSalt) {
                device.setSaltNotified(true);
            } else if (level > settings.saltLevel() + 5) {
                device.setSaltNotified(false);
            }
            long millis = now.toInstant().toEpochMilli();
            boolean tellAbsence = device.absence.isDue(millis, away,
                    Device.valuesOf(data).getOrDefault(Kind.WATER, 0.0), device.absenceNotified());
            if (tellAbsence) {
                device.setAbsenceNotified(millis);
            }
            List<String> due = new ArrayList<>();
            if (tellAbsence) {
                due.add("absence");
            }
            if (tellRunning) {
                due.add("running");
            }
            if (tellSalt) {
                due.add("salt");
            }
            for (String which : List.of("customerService", "technicianService")) {
                int leadDays = "technicianService".equals(which) ? settings.technicianLeadDays() : 0; // it takes an appointment
                if (daytime && device.isServiceToTell(which, service(which, data, settings, now.getZone()), leadDays, millis)) {
                    due.add(which);
                }
            }
            return due;
        }
    }

    /** Last and next maintenance, null if unknown or not wanted */
    static @Nullable Map<String, Long> service(String which, CurrentDataDTO data, Settings settings, ZoneId zone) {
        return "customerService".equals(which) ? Device.service(data.lastServiceCustomer, settings.customerMonths(), zone)
                : Device.service(data.lastServiceTechnician, settings.technicianMonths(), zone);
    }

    private String dateOfService(String which, CurrentDataDTO data) {
        Map<String, Long> service = service(which, data, settings, zone());
        Long next = service == null ? null : service.get("next");
        return next == null ? "" : Instant.ofEpochMilli(next).atZone(zone())
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale.getLocale()));
    }

    private void notify(Device device) {
        for (String what : due(device, settings, ZonedDateTime.now(zone()), away())) {
            CurrentDataDTO data = device.current;
            if (data == null) {
                return;
            }
            long hours = Math.max(1, Math.round((System.currentTimeMillis() - device.flow.since()) / 3_600_000.0));
            String message = switch (what) {
                case "absence" -> text(what, String.valueOf(Math.round(device.absence.litres())));
                case "customerService", "technicianService" -> text(what, dateOfService(what, data));
                case "running" -> text(what, String.valueOf(hours), String.valueOf(Math.round(device.flow.litres())));
                default -> text(what, String.valueOf(Math.round(data.regenerativLevel)),
                        String.valueOf(Math.round(data.regenerativRemainingDays)));
            };
            Class<?> action = CloudConnector.find(context);
            if (action == null) {
                logger.warn("Notifications need the openHAB Cloud Connector. Install it in the add-on store or switch the notifications off.");
                return;
            }
            String id = "waterdashboard-" + what;
            int failed = CloudConnector.send(action, new CloudConnector.Notification(message, "oh:water", id,
                    DashboardTile.NAME, id, "ui:" + DashboardTile.RESOURCE_PATH + "/index.html"), settings.recipients());
            if (failed > 0) {
                logger.warn("A notification could not be sent to {} of {} recipients", failed,
                        Math.max(1, settings.recipients().size()));
            }
        }
    }

    private String text(String key, String... values) {
        String text = translation.getText(context.getBundle(), "notification." + key, null, locale.getLocale(), (Object[]) values);
        return text == null ? String.join(" ", values) : text;
    }
}
