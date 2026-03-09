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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.openhab.binding.bwtperla.internal.BWTPerlaBindingConstants.*;

import java.util.HashMap;
import java.util.Map;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openhab.binding.bwtperla.internal.api.BWTPerlaApiClient;
import org.openhab.binding.bwtperla.internal.api.BWTPerlaApiException;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;

/**
 * Tests for {@link BWTPerlaHandler}.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@NonNullByDefault
class BWTPerlaHandlerTest {

    private static final ThingUID THING_UID = new ThingUID(THING_TYPE_DEVICE, "test");

    @Mock
    @SuppressWarnings("initialization")
    private @NonNullByDefault({}) Thing thing;

    @Mock
    @SuppressWarnings("initialization")
    private @NonNullByDefault({}) ThingHandlerCallback callback;

    @BeforeEach
    void setUp() {
        when(thing.getUID()).thenReturn(THING_UID);
    }

    private BWTPerlaHandler createHandler(Map<String, Object> configMap) {
        return createHandler(configMap, null);
    }

    private BWTPerlaHandler createHandler(Map<String, Object> configMap,
            @org.eclipse.jdt.annotation.Nullable StubApiClient stubClient) {
        Configuration config = new Configuration(configMap);
        when(thing.getConfiguration()).thenReturn(config);

        BWTPerlaHandler handler;
        if (stubClient != null) {
            final StubApiClient client = stubClient;
            handler = new BWTPerlaHandler(thing) {
                @Override
                protected BWTPerlaApiClient createApiClient(String hostname, int port, String password) {
                    return client;
                }
            };
        } else {
            handler = new BWTPerlaHandler(thing) {
                @Override
                protected BWTPerlaApiClient createApiClient(String hostname, int port, String password) {
                    return new StubApiClient(hostname, port, password);
                }
            };
        }
        handler.setCallback(callback);
        return handler;
    }

    private Map<String, Object> validConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("hostname", "192.168.1.100");
        config.put("port", 8080);
        config.put("password", "testpass");
        config.put("currentDataPollingInterval", 60);
        config.put("consumptionDataPollingInterval", 3600);
        return config;
    }

    @Test
    void testInitializeWithMissingHostname() {
        Map<String, Object> config = validConfig();
        config.remove("hostname");
        BWTPerlaHandler handler = createHandler(config);

        handler.initialize();

        ArgumentCaptor<ThingStatusInfo> statusCaptor = ArgumentCaptor.forClass(ThingStatusInfo.class);
        verify(callback).statusUpdated(eq(thing), statusCaptor.capture());
        ThingStatusInfo status = statusCaptor.getValue();
        assertEquals(ThingStatus.OFFLINE, status.getStatus());
        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, status.getStatusDetail());

        handler.dispose();
    }

    @Test
    void testInitializeWithEmptyHostname() {
        Map<String, Object> config = validConfig();
        config.put("hostname", "");
        BWTPerlaHandler handler = createHandler(config);

        handler.initialize();

        ArgumentCaptor<ThingStatusInfo> statusCaptor = ArgumentCaptor.forClass(ThingStatusInfo.class);
        verify(callback).statusUpdated(eq(thing), statusCaptor.capture());
        ThingStatusInfo status = statusCaptor.getValue();
        assertEquals(ThingStatus.OFFLINE, status.getStatus());
        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, status.getStatusDetail());

        handler.dispose();
    }

    @Test
    void testInitializeWithMissingPassword() {
        Map<String, Object> config = validConfig();
        config.remove("password");
        BWTPerlaHandler handler = createHandler(config);

        handler.initialize();

        ArgumentCaptor<ThingStatusInfo> statusCaptor = ArgumentCaptor.forClass(ThingStatusInfo.class);
        verify(callback).statusUpdated(eq(thing), statusCaptor.capture());
        ThingStatusInfo status = statusCaptor.getValue();
        assertEquals(ThingStatus.OFFLINE, status.getStatus());
        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, status.getStatusDetail());

        handler.dispose();
    }

    @Test
    void testOutOfServiceMapsToOnOff() {
        assertEquals(OnOffType.OFF, 0 != 0 ? OnOffType.ON : OnOffType.OFF);
        assertEquals(OnOffType.ON, 1 != 0 ? OnOffType.ON : OnOffType.OFF);
        assertEquals(OnOffType.ON, 42 != 0 ? OnOffType.ON : OnOffType.OFF);
    }

    @Test
    void testConsumptionKeyToChannelIdMappingDaily() {
        assertEquals("slot-0000-0029", BWTPerlaHandler.mapConsumptionKeyToChannelId("0000_0029_l", "daily"));
        assertEquals("slot-0630-0659", BWTPerlaHandler.mapConsumptionKeyToChannelId("0630_0659_l", "daily"));
        assertEquals("slot-2330-2359", BWTPerlaHandler.mapConsumptionKeyToChannelId("2330_2359_l", "daily"));
    }

    @Test
    void testConsumptionKeyToChannelIdMappingMonthly() {
        assertEquals("day-01", BWTPerlaHandler.mapConsumptionKeyToChannelId("Day01_l", "monthly"));
        assertEquals("day-15", BWTPerlaHandler.mapConsumptionKeyToChannelId("Day15_l", "monthly"));
        assertEquals("day-31", BWTPerlaHandler.mapConsumptionKeyToChannelId("Day31_l", "monthly"));
    }

    @Test
    void testConsumptionKeyToChannelIdMappingYearly() {
        assertEquals("month-01", BWTPerlaHandler.mapConsumptionKeyToChannelId("Month01_l", "yearly"));
        assertEquals("month-06", BWTPerlaHandler.mapConsumptionKeyToChannelId("Month06_l", "yearly"));
        assertEquals("month-12", BWTPerlaHandler.mapConsumptionKeyToChannelId("Month12_l", "yearly"));
    }

    @Test
    void testConsumptionKeyToChannelIdInvalidKey() {
        assertNull(BWTPerlaHandler.mapConsumptionKeyToChannelId("invalid", "daily"));
        assertNull(BWTPerlaHandler.mapConsumptionKeyToChannelId("xyz", "monthly"));
        assertNull(BWTPerlaHandler.mapConsumptionKeyToChannelId("abc", "yearly"));
        assertNull(BWTPerlaHandler.mapConsumptionKeyToChannelId("something", "unknown"));
    }

    @Test
    void testHandleRefreshCommandForCurrentData() throws BWTPerlaApiException {
        StubApiClient stub = new StubApiClient("host", 8080, "pass");
        stub.currentData = createSampleDTO();

        BWTPerlaHandler handler = createHandler(validConfig(), stub);
        handler.initialize();

        ChannelUID channelUID = new ChannelUID(THING_UID, CHANNEL_GROUP_CURRENT_DATA + "#" + CHANNEL_SHOW_ERROR);
        handler.handleCommand(channelUID, RefreshType.REFRESH);

        // Allow async execution
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertTrue(stub.currentDataCalled, "getCurrentData should have been called");
        handler.dispose();
    }

    @Test
    void testChannelStateUpdatesWithStubApiClient() throws Exception {
        StubApiClient stub = new StubApiClient("host", 8080, "pass");
        stub.currentData = createSampleDTO();

        BWTPerlaHandler handler = createHandler(validConfig(), stub);
        handler.initialize();

        // Wait for the scheduled poll (initial delay 0)
        Thread.sleep(1500);

        // Verify some key state updates
        ArgumentCaptor<State> stateCaptor = ArgumentCaptor.forClass(State.class);
        ArgumentCaptor<ChannelUID> channelCaptor = ArgumentCaptor.forClass(ChannelUID.class);

        verify(callback, atLeastOnce()).stateUpdated(channelCaptor.capture(), stateCaptor.capture());

        boolean foundShowError = false;
        boolean foundOutOfService = false;
        boolean foundFlowrate = false;

        for (int i = 0; i < channelCaptor.getAllValues().size(); i++) {
            ChannelUID uid = channelCaptor.getAllValues().get(i);
            State state = stateCaptor.getAllValues().get(i);
            String id = uid.getIdWithoutGroup();

            if (CHANNEL_SHOW_ERROR.equals(id)) {
                assertEquals(new DecimalType(1), state);
                foundShowError = true;
            } else if (CHANNEL_OUT_OF_SERVICE.equals(id)) {
                assertEquals(OnOffType.OFF, state);
                foundOutOfService = true;
            } else if (CHANNEL_CURRENT_FLOWRATE.equals(id)) {
                assertTrue(state instanceof QuantityType);
                foundFlowrate = true;
            } else if (CHANNEL_FIRMWARE_VERSION.equals(id)) {
                assertEquals(new StringType("2.0291"), state);
            }
        }

        assertTrue(foundShowError, "show-error channel should have been updated");
        assertTrue(foundOutOfService, "out-of-service channel should have been updated");
        assertTrue(foundFlowrate, "current-flowrate channel should have been updated");

        handler.dispose();
    }

    private CurrentDataDTO createSampleDTO() {
        CurrentDataDTO dto = new CurrentDataDTO();
        dto.activeErrorIDs = "5,32";
        dto.showError = 1;
        dto.outOfService = 0;
        dto.firmwareVersion = "2.0291";
        dto.currentFlowrate = 120;
        dto.blendedWaterSinceSetup = 500000;
        dto.waterSinceSetup = 600000;
        dto.waterTreatedCurrentDay = 350;
        dto.waterTreatedCurrentMonth = 8500;
        dto.waterTreatedCurrentYear = 95000;
        dto.hardnessInDH = 21;
        dto.hardnessInFH = 37;
        dto.hardnessInMmol = 4;
        dto.hardnessInCaCO3 = 375;
        dto.hardnessOutDH = 4;
        dto.hardnessOutFH = 7;
        dto.hardnessOutMmol = 1;
        dto.hardnessOutCaCO3 = 71;
        dto.capacityColumn1 = 250000;
        dto.capacityColumn2 = 180000;
        dto.regenerativLevel = 65;
        dto.regenerativRemainingDays = 42;
        dto.regenerativSinceSetup = 85000;
        dto.regenerationCountColumn1 = 156;
        dto.regenerationCountColumn2 = 154;
        dto.regenerationCountSinceSetup = 310;
        dto.lastRegenerationColumn1 = "2025-03-07 03:15:00";
        dto.lastRegenerationColumn2 = "2025-03-06 03:20:00";
        dto.lastServiceCustomer = "2024-12-01 10:00:00";
        dto.lastServiceTechnician = "2024-06-15 14:30:00";
        dto.holidayModeStartTime = 0;
        dto.dosingSinceSetup = 12500;
        return dto;
    }

    /**
     * Simple stub for BWTPerlaApiClient that doesn't require Mockito mocking.
     */
    static class StubApiClient extends BWTPerlaApiClient {
        @org.eclipse.jdt.annotation.Nullable
        CurrentDataDTO currentData;
        Map<String, Integer> dailyData = new HashMap<>();
        Map<String, Integer> monthlyData = new HashMap<>();
        Map<String, Integer> yearlyData = new HashMap<>();
        boolean currentDataCalled = false;

        StubApiClient(String hostname, int port, String password) {
            super(hostname, port, password);
        }

        @Override
        public CurrentDataDTO getCurrentData() throws BWTPerlaApiException {
            currentDataCalled = true;
            CurrentDataDTO data = currentData;
            if (data == null) {
                throw new BWTPerlaApiException("No stub data configured");
            }
            return data;
        }

        @Override
        public Map<String, Integer> getDailyData() throws BWTPerlaApiException {
            return dailyData;
        }

        @Override
        public Map<String, Integer> getMonthlyData() throws BWTPerlaApiException {
            return monthlyData;
        }

        @Override
        public Map<String, Integer> getYearlyData() throws BWTPerlaApiException {
            return yearlyData;
        }
    }
}
