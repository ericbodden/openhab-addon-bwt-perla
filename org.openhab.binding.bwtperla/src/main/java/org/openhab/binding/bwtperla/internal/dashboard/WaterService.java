package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ExecutorService;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.binding.bwtperla.internal.dashboard.Device.Sample;
import org.openhab.binding.bwtperla.internal.handler.DeviceListener;
import org.openhab.binding.bwtperla.internal.kit.CloudConnector;
import org.openhab.binding.bwtperla.internal.kit.Startup;
import org.openhab.core.common.ThreadPoolManager;
import org.openhab.core.i18n.LocaleProvider;
import org.openhab.core.i18n.TimeZoneProvider;
import org.openhab.core.i18n.TranslationProvider;
import org.openhab.core.items.ItemRegistry;
import org.openhab.core.persistence.PersistenceServiceRegistry;
import org.openhab.core.persistence.registry.PersistenceServiceConfigurationRegistry;
import org.openhab.core.service.StartLevelService;
import org.openhab.core.storage.Storage;
import org.openhab.core.storage.StorageService;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.link.ItemChannelLinkRegistry;
import org.osgi.framework.BundleContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Records all devices, imports what was stored before, and sends notifications if the user wants them.
 */
@Component(service = { WaterService.class, DeviceListener.class }, configurationPid = "binding.bwtperla")
@NonNullByDefault
public class WaterService implements DeviceListener {
    private static final String STORAGE = "org.openhab.bwtperla.";
    /** The page may ask more often, the device is not bothered */
    private static final long REFRESH = 9_000;

    /** A device with a page to look at */
    record Connected(String label, Runnable refresh, Device device) {
    }

    private final Logger logger = LoggerFactory.getLogger(WaterService.class);
    private final Map<String, Connected> devices = new ConcurrentSkipListMap<>();
    private final Set<String> importing = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> asked = new ConcurrentHashMap<>();
    private final ExecutorService pool = ThreadPoolManager.getPool("bwtperla-dashboard");
    private final BundleContext context;
    private final StorageService storage;
    private final TimeZoneProvider timeZone;
    private final HistoryImport history;
    private final Startup startup;
    private final LocaleProvider locale;
    private final TranslationProvider translation;
    private volatile Settings settings;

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
        history = new HistoryImport(items, links, persistence, persistenceConfig, timeZone.getTimeZone());
        settings = Settings.of(config);
    }

    @Modified
    protected void modified(Map<String, @Nullable Object> config) {
        settings = Settings.of(config);
    }

    @Deactivate
    protected void deactivate() {
        devices.values().forEach(c -> c.device().save(System.currentTimeMillis()));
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

    boolean isImporting(String device) {
        return importing.contains(device);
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
        devices.put(id, new Connected(label, refresh, new Device(own, zone())));
    }

    @Override
    public void stopped(ThingUID uid) {
        Connected connected = devices.remove(uid.getAsString());
        if (connected != null) {
            connected.device().save(System.currentTimeMillis());
        }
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
        if (connected == null) {
            return;
        }
        Device device = connected.device();
        device.update(data, System.currentTimeMillis());
        if (startup.isComplete()) {
            if (!device.state.imported && importing.add(uid.getAsString())) {
                pool.execute(() -> importOlder(uid, device));
            }
            if (settings.notification()) {
                pool.execute(() -> notify(device));
            }
        }
    }

    @Override
    public void monthly(ThingUID uid, Map<String, Integer> litres) {
        Connected connected = devices.get(uid.getAsString());
        if (connected != null) {
            connected.device().deviceDays(litres, System.currentTimeMillis());
        }
    }

    @Override
    public void yearly(ThingUID uid, Map<String, Integer> litres) {
        Connected connected = devices.get(uid.getAsString());
        if (connected != null) {
            connected.device().deviceMonths(litres, System.currentTimeMillis());
        }
    }

    private void importOlder(ThingUID uid, Device device) {
        try {
            Map<Kind, Long> before = new EnumMap<>(Kind.class);
            for (Kind kind : Kind.values()) {
                before.put(kind, device.begin(kind));
            }
            Map<Kind, List<Sample>> older = history.read(uid, before);
            device.importOlder(older, System.currentTimeMillis());
            logger.debug("Imported {} older values", older.values().stream().mapToInt(List::size).sum());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // again after the next start
        } catch (RuntimeException e) {
            logger.warn("Older values could not be imported: {}", e.toString());
        } finally {
            importing.remove(uid.getAsString());
        }
    }

    // ---- notifications ----

    /** Which notifications are due now; they are only due once */
    static List<String> due(Device device, Settings settings, ZonedDateTime now) {
        synchronized (device) {
            CurrentDataDTO data = device.current;
            if (data == null) {
                return List.of();
            }
            boolean running = device.flow.isLongerThan(settings.continuousHours());
            boolean tellRunning = running && !device.continuousNotified;
            device.continuousNotified = running;
            double days = data.regenerativRemainingDays;
            LocalTime time = now.toLocalTime(); // salt can wait until the morning
            boolean tellSalt = !device.state.saltNotified && days >= 0 && days <= settings.saltDays()
                    && time.getHour() >= 9 && time.getHour() < 20;
            if (tellSalt) {
                device.state.saltNotified = true;
            } else if (days > settings.saltDays() + 3) {
                device.state.saltNotified = false;
            }
            return tellRunning && tellSalt ? List.of("running", "salt")
                    : tellRunning ? List.of("running") : tellSalt ? List.of("salt") : List.of();
        }
    }

    private void notify(Device device) {
        for (String what : due(device, settings, ZonedDateTime.now(zone()))) {
            CurrentDataDTO data = device.current;
            if (data == null) {
                return;
            }
            device.save(System.currentTimeMillis()); // so that a restart does not send it again
            long hours = Math.max(1, Math.round((System.currentTimeMillis() - device.flow.since()) / 3_600_000.0));
            String message = "running".equals(what)
                    ? text(what, String.valueOf(hours), String.valueOf(Math.round(device.flow.litres())))
                    : text(what, String.valueOf(Math.round(data.regenerativLevel)),
                            String.valueOf(Math.round(data.regenerativRemainingDays)));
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
