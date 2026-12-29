/**
 * Copyright (c) 2010-2025 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.bwtperla.internal.handler;

import static org.openhab.binding.bwtperla.internal.BWTPerlaBindingConstants.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.measure.Unit;
import javax.measure.quantity.Dimensionless;
import javax.measure.quantity.Mass;
import javax.measure.quantity.Time;
import javax.measure.quantity.Volume;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.BWTPerlaConfiguration;
import org.openhab.binding.bwtperla.internal.api.BWTPerlaApiClient;
import org.openhab.binding.bwtperla.internal.api.BWTPerlaApiException;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.core.library.dimension.VolumetricFlowRate;
import org.openhab.core.library.types.DateTimeType;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.library.unit.SIUnits;
import org.openhab.core.library.unit.Units;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link BWTPerlaHandler} handles communication with the BWT Perla water softener.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@NonNullByDefault
public class BWTPerlaHandler extends BaseThingHandler {

    private final Logger logger = LoggerFactory.getLogger(BWTPerlaHandler.class);

    private static final DateTimeFormatter[] DATE_FORMATTERS = {
            DateTimeFormatter.ISO_DATE_TIME,
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    };

    @SuppressWarnings("unchecked")
    private static final Unit<VolumetricFlowRate> LITRE_PER_HOUR = (Unit<VolumetricFlowRate>) Units.LITRE
            .divide(Units.HOUR);

    @SuppressWarnings("unchecked")
    private static final Unit<Volume> MILLILITRE = (Unit<Volume>) Units.LITRE.divide(1000);

    private @Nullable BWTPerlaApiClient apiClient;
    private @Nullable ScheduledFuture<?> currentDataJob;
    private @Nullable ScheduledFuture<?> consumptionDataJob;

    private final @Nullable DeviceListener listener;

    public BWTPerlaHandler(Thing thing) {
        this(thing, null);
    }

    /** @param listener gets all answers of the device for the dashboard */
    public BWTPerlaHandler(Thing thing, @Nullable DeviceListener listener) {
        super(thing);
        this.listener = listener;
    }

    @Override
    public void initialize() {
        BWTPerlaConfiguration config = getConfigAs(BWTPerlaConfiguration.class);

        String hostname = config.hostname;
        if (hostname == null || hostname.isBlank()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR,
                    "Hostname must be configured");
            return;
        }

        String password = config.password;
        if (password == null || password.isBlank()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR,
                    "Password (login code) must be configured");
            return;
        }

        updateStatus(ThingStatus.UNKNOWN);

        apiClient = createApiClient(hostname, config.port, password);

        DeviceListener listener = this.listener;
        if (listener != null) {
            String label = getThing().getLabel();
            listener.started(getThing().getUID(), label == null ? "BWT" : label,
                    () -> scheduler.execute(this::pollCurrentData));
        }

        currentDataJob = scheduler.scheduleWithFixedDelay(this::pollCurrentData, 0,
                config.currentDataPollingInterval, TimeUnit.SECONDS);

        consumptionDataJob = scheduler.scheduleWithFixedDelay(this::pollConsumptionData, 5,
                config.consumptionDataPollingInterval, TimeUnit.SECONDS);
    }

    // Visible for testing
    protected BWTPerlaApiClient createApiClient(String hostname, int port, String password) {
        return new BWTPerlaApiClient(hostname, port, password);
    }

    @Override
    public void dispose() {
        ScheduledFuture<?> job = currentDataJob;
        if (job != null) {
            job.cancel(true);
            currentDataJob = null;
        }
        job = consumptionDataJob;
        if (job != null) {
            job.cancel(true);
            consumptionDataJob = null;
        }
        apiClient = null;
        DeviceListener listener = this.listener;
        if (listener != null) {
            listener.stopped(getThing().getUID());
        }
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        if (command instanceof RefreshType) {
            String groupId = channelUID.getGroupId();
            if (groupId != null) {
                switch (groupId) {
                    case CHANNEL_GROUP_CURRENT_DATA:
                        scheduler.execute(this::pollCurrentData);
                        break;
                    case CHANNEL_GROUP_DAILY_DATA:
                    case CHANNEL_GROUP_MONTHLY_DATA:
                    case CHANNEL_GROUP_YEARLY_DATA:
                        scheduler.execute(this::pollConsumptionData);
                        break;
                    default:
                        break;
                }
            }
        }
    }

    private synchronized void pollCurrentData() {
        BWTPerlaApiClient client = apiClient;
        if (client == null) {
            return;
        }

        try {
            CurrentDataDTO data = client.getCurrentData();
            updateStatus(ThingStatus.ONLINE);
            updateCurrentDataChannels(data);
            tell(l -> l.current(getThing().getUID(), data));
        } catch (BWTPerlaApiException e) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR, e.getMessage());
            tell(l -> l.offline(getThing().getUID()));
        }
    }

    /** A problem of the dashboard must not stop the polling */
    private void tell(Consumer<DeviceListener> message) {
        DeviceListener listener = this.listener;
        if (listener != null) {
            try {
                message.accept(listener);
            } catch (RuntimeException e) {
                logger.warn("The dashboard could not take over the values: {}", e.toString());
            }
        }
    }

    private void pollConsumptionData() {
        BWTPerlaApiClient client = apiClient;
        if (client == null) {
            return;
        }

        try {
            Map<String, Integer> dailyData = client.getDailyData();
            updateConsumptionChannels(CHANNEL_GROUP_DAILY_DATA, dailyData, "daily");
        } catch (BWTPerlaApiException e) {
            logger.warn("Failed to poll daily data: {}", e.getMessage());
        }

        try {
            Map<String, Integer> monthlyData = client.getMonthlyData();
            updateConsumptionChannels(CHANNEL_GROUP_MONTHLY_DATA, monthlyData, "monthly");
            tell(l -> l.monthly(getThing().getUID(), monthlyData));
        } catch (BWTPerlaApiException e) {
            logger.warn("Failed to poll monthly data: {}", e.getMessage());
        }

        try {
            Map<String, Integer> yearlyData = client.getYearlyData();
            updateConsumptionChannels(CHANNEL_GROUP_YEARLY_DATA, yearlyData, "yearly");
            tell(l -> l.yearly(getThing().getUID(), yearlyData));
        } catch (BWTPerlaApiException e) {
            logger.warn("Failed to poll yearly data: {}", e.getMessage());
        }
    }

    private void updateCurrentDataChannels(CurrentDataDTO data) {
        // String channels
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_ACTIVE_ERROR_IDS,
                new StringType(data.activeErrorIDs != null ? data.activeErrorIDs : ""));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_FIRMWARE_VERSION,
                new StringType(data.firmwareVersion != null ? data.firmwareVersion : ""));

        // Error state
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_SHOW_ERROR,
                new DecimalType(data.showError));

        // Out of service (Switch)
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_OUT_OF_SERVICE,
                data.outOfService != 0 ? OnOffType.ON : OnOffType.OFF);

        // Flow rate
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_CURRENT_FLOWRATE,
                new QuantityType<>(data.currentFlowrate, LITRE_PER_HOUR));

        // Volume channels
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_BLENDED_WATER_SINCE_SETUP,
                new QuantityType<>(data.blendedWaterSinceSetup, Units.LITRE));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_WATER_SINCE_SETUP,
                new QuantityType<>(data.waterSinceSetup, Units.LITRE));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_WATER_TREATED_CURRENT_DAY,
                new QuantityType<>(data.waterTreatedCurrentDay, Units.LITRE));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_WATER_TREATED_CURRENT_MONTH,
                new QuantityType<>(data.waterTreatedCurrentMonth, Units.LITRE));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_WATER_TREATED_CURRENT_YEAR,
                new QuantityType<>(data.waterTreatedCurrentYear, Units.LITRE));

        // Water hardness (plain Number, no UoM)
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_IN_DH,
                new DecimalType(data.hardnessInDH));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_IN_FH,
                new DecimalType(data.hardnessInFH));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_IN_MMOL,
                new DecimalType(data.hardnessInMmol));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_IN_CACO3,
                new DecimalType(data.hardnessInCaCO3));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_OUT_DH,
                new DecimalType(data.hardnessOutDH));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_OUT_FH,
                new DecimalType(data.hardnessOutFH));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_OUT_MMOL,
                new DecimalType(data.hardnessOutMmol));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HARDNESS_OUT_CACO3,
                new DecimalType(data.hardnessOutCaCO3));

        // Capacity (plain Number, compound unit)
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_CAPACITY_COLUMN1,
                new DecimalType(data.capacityColumn1));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_CAPACITY_COLUMN2,
                new DecimalType(data.capacityColumn2));

        // Regenerative
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_REGENERATIV_LEVEL,
                new QuantityType<Dimensionless>(data.regenerativLevel, Units.PERCENT));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_REGENERATIV_REMAINING_DAYS,
                new QuantityType<Time>(data.regenerativRemainingDays, Units.DAY));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_REGENERATIV_SINCE_SETUP,
                new QuantityType<Mass>(data.regenerativSinceSetup, SIUnits.GRAM));

        // Regeneration counts
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_REGENERATION_COUNT_COLUMN1,
                new DecimalType(data.regenerationCountColumn1));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_REGENERATION_COUNT_COLUMN2,
                new DecimalType(data.regenerationCountColumn2));
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_REGENERATION_COUNT_SINCE_SETUP,
                new DecimalType(data.regenerationCountSinceSetup));

        // DateTime channels
        updateDateTimeChannel(CHANNEL_LAST_REGENERATION_COLUMN1, data.lastRegenerationColumn1);
        updateDateTimeChannel(CHANNEL_LAST_REGENERATION_COLUMN2, data.lastRegenerationColumn2);
        updateDateTimeChannel(CHANNEL_LAST_SERVICE_CUSTOMER, data.lastServiceCustomer);
        updateDateTimeChannel(CHANNEL_LAST_SERVICE_TECHNICIAN, data.lastServiceTechnician);

        // Holiday mode
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_HOLIDAY_MODE,
                new DecimalType(data.holidayModeStartTime));

        // Dosing
        updateGroupState(CHANNEL_GROUP_CURRENT_DATA, CHANNEL_DOSING_SINCE_SETUP,
                new QuantityType<>(data.dosingSinceSetup, MILLILITRE));
    }

    private void updateDateTimeChannel(String channelId, @Nullable String dateString) {
        if (dateString == null || dateString.isBlank()) {
            return;
        }
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                ZonedDateTime zdt;
                try {
                    zdt = ZonedDateTime.parse(dateString, formatter);
                } catch (DateTimeParseException e) {
                    java.time.LocalDateTime ldt = java.time.LocalDateTime.parse(dateString, formatter);
                    zdt = ldt.atZone(ZoneId.systemDefault());
                }
                updateGroupState(CHANNEL_GROUP_CURRENT_DATA, channelId, new DateTimeType(zdt));
                return;
            } catch (DateTimeParseException e) {
                // Try next formatter
            }
        }
        logger.debug("Could not parse date/time string '{}' for channel {}", dateString, channelId);
    }

    private void updateConsumptionChannels(String groupId, Map<String, Integer> data, String dataType) {
        for (Map.Entry<String, Integer> entry : data.entrySet()) {
            String jsonKey = entry.getKey();
            String channelId = mapConsumptionKeyToChannelId(jsonKey, dataType);
            if (channelId != null) {
                updateGroupState(groupId, channelId,
                        new QuantityType<>(entry.getValue(), Units.LITRE));
            }
        }
    }

    static @Nullable String mapConsumptionKeyToChannelId(String jsonKey, String dataType) {
        switch (dataType) {
            case "daily":
                // JSON: "0000_0029_l" -> Channel: "slot-0000-0029"
                if (jsonKey.endsWith("_l") && jsonKey.length() >= 11) {
                    String withoutSuffix = jsonKey.substring(0, jsonKey.length() - 2);
                    return "slot-" + withoutSuffix.replace('_', '-');
                }
                break;
            case "monthly":
                // JSON: "Day01_l" -> Channel: "day-01"
                if (jsonKey.startsWith("Day") && jsonKey.endsWith("_l")) {
                    String dayNum = jsonKey.substring(3, jsonKey.length() - 2);
                    return "day-" + dayNum;
                }
                break;
            case "yearly":
                // JSON: "Month01_l" -> Channel: "month-01"
                if (jsonKey.startsWith("Month") && jsonKey.endsWith("_l")) {
                    String monthNum = jsonKey.substring(5, jsonKey.length() - 2);
                    return "month-" + monthNum;
                }
                break;
            default:
                break;
        }
        return null;
    }

    private void updateGroupState(String groupId, String channelId, State state) {
        updateState(new ChannelUID(getThing().getUID(), groupId + "#" + channelId), state);
    }
}
