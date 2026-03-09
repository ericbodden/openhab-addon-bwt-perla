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
package org.openhab.binding.bwtperla.internal.api;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

/**
 * Tests for {@link BWTPerlaApiClient}.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@NonNullByDefault
class BWTPerlaApiClientTest {

    private static final String SAMPLE_CURRENT_DATA = """
            {
                "ActiveErrorIDs": "5,32",
                "ShowError": 1,
                "OutOfService": 0,
                "FirmwareVersion": "2.0291",
                "CurrentFlowrate_l_h": 120,
                "BlendedWaterSinceSetup_l": 500000,
                "WaterSinceSetup_l": 600000,
                "WaterTreatedCurrentDay_l": 350,
                "WaterTreatedCurrentMonth_l": 8500,
                "WaterTreatedCurrentYear_l": 95000,
                "HardnessIN_dH": 21,
                "HardnessIN_fH": 37,
                "HardnessIN_mmol_l": 4,
                "HardnessIN_CaCO3": 375,
                "HardnessOUT_dH": 4,
                "HardnessOUT_fH": 7,
                "HardnessOUT_mmol_l": 1,
                "HardnessOUT_CaCO3": 71,
                "CapacityColumn1_ml_dH": 250000,
                "CapacityColumn2_ml_dH": 180000,
                "RegenerativLevel": 65,
                "RegenerativRemainingDays": 42,
                "RegenerativSinceSetup_g": 85000,
                "RegenerationCounterColumn1": 156,
                "RegenerationCounterColumn2": 154,
                "RegenerationCountSinceSetup": 310,
                "LastRegenerationColumn1": "2025-03-07 03:15:00",
                "LastRegenerationColumn2": "2025-03-06 03:20:00",
                "LastServiceCustomer": "2024-12-01 10:00:00",
                "LastServiceTechnican": "2024-06-15 14:30:00",
                "HolidayModeStartTime": 0,
                "DosingSinceSetup_ml": 12500
            }
            """;

    private static final String SAMPLE_DAILY_DATA = """
            {
                "0000_0029_l": 0,
                "0030_0059_l": 0,
                "0100_0129_l": 0,
                "0600_0629_l": 15,
                "0630_0659_l": 42,
                "0700_0729_l": 28,
                "1200_1229_l": 8,
                "2330_2359_l": 0
            }
            """;

    private static final String SAMPLE_MONTHLY_DATA = """
            {
                "Day01_l": 320,
                "Day02_l": 285,
                "Day15_l": 410,
                "Day31_l": 0
            }
            """;

    private static final String SAMPLE_YEARLY_DATA = """
            {
                "Month01_l": 9500,
                "Month02_l": 8200,
                "Month06_l": 12000,
                "Month12_l": 10500
            }
            """;

    @Test
    void testUrlConstruction() {
        BWTPerlaApiClient client = new BWTPerlaApiClient("192.168.1.100", 8080, "mypassword");
        assertEquals("http://192.168.1.100:8080/api/", client.getBaseUrl());
    }

    @Test
    void testUrlConstructionWithHostname() {
        BWTPerlaApiClient client = new BWTPerlaApiClient("bwt-device.local", 9090, "pass");
        assertEquals("http://bwt-device.local:9090/api/", client.getBaseUrl());
    }

    @Test
    void testAuthHeaderConstruction() {
        BWTPerlaApiClient client = new BWTPerlaApiClient("host", 8080, "testpass");
        String expectedEncoded = Base64.getEncoder()
                .encodeToString("user:testpass".getBytes(StandardCharsets.UTF_8));
        assertEquals("Basic " + expectedEncoded, client.getAuthHeader());
    }

    @Test
    void testAuthHeaderWithSpecialCharacters() {
        BWTPerlaApiClient client = new BWTPerlaApiClient("host", 8080, "p@ss:w0rd!");
        String expectedEncoded = Base64.getEncoder()
                .encodeToString("user:p@ss:w0rd!".getBytes(StandardCharsets.UTF_8));
        assertEquals("Basic " + expectedEncoded, client.getAuthHeader());
    }

    @Test
    void testCurrentDataDeserialization() {
        Gson gson = new Gson();
        CurrentDataDTO dto = gson.fromJson(SAMPLE_CURRENT_DATA, CurrentDataDTO.class);

        assertNotNull(dto);
        assertEquals("5,32", dto.activeErrorIDs);
        assertEquals(1, dto.showError);
        assertEquals(0, dto.outOfService);
        assertEquals("2.0291", dto.firmwareVersion);
        assertEquals(120, dto.currentFlowrate);
        assertEquals(500000, dto.blendedWaterSinceSetup);
        assertEquals(600000, dto.waterSinceSetup);
        assertEquals(350, dto.waterTreatedCurrentDay);
        assertEquals(8500, dto.waterTreatedCurrentMonth);
        assertEquals(95000, dto.waterTreatedCurrentYear);
        assertEquals(21, dto.hardnessInDH);
        assertEquals(37, dto.hardnessInFH);
        assertEquals(4, dto.hardnessInMmol);
        assertEquals(375, dto.hardnessInCaCO3);
        assertEquals(4, dto.hardnessOutDH);
        assertEquals(7, dto.hardnessOutFH);
        assertEquals(1, dto.hardnessOutMmol);
        assertEquals(71, dto.hardnessOutCaCO3);
        assertEquals(250000, dto.capacityColumn1);
        assertEquals(180000, dto.capacityColumn2);
        assertEquals(65, dto.regenerativLevel);
        assertEquals(42, dto.regenerativRemainingDays);
        assertEquals(85000, dto.regenerativSinceSetup);
        assertEquals(156, dto.regenerationCountColumn1);
        assertEquals(154, dto.regenerationCountColumn2);
        assertEquals(310, dto.regenerationCountSinceSetup);
        assertEquals("2025-03-07 03:15:00", dto.lastRegenerationColumn1);
        assertEquals("2025-03-06 03:20:00", dto.lastRegenerationColumn2);
        assertEquals("2024-12-01 10:00:00", dto.lastServiceCustomer);
        assertEquals("2024-06-15 14:30:00", dto.lastServiceTechnician);
        assertEquals(0, dto.holidayModeStartTime);
        assertEquals(12500, dto.dosingSinceSetup);
    }

    @Test
    void testCurrentDataDeserializationWithNullStrings() {
        String json = """
                {
                    "ActiveErrorIDs": null,
                    "ShowError": 0,
                    "OutOfService": 0,
                    "FirmwareVersion": null,
                    "CurrentFlowrate_l_h": 0,
                    "BlendedWaterSinceSetup_l": 0,
                    "WaterSinceSetup_l": 0,
                    "WaterTreatedCurrentDay_l": 0,
                    "WaterTreatedCurrentMonth_l": 0,
                    "WaterTreatedCurrentYear_l": 0,
                    "HardnessIN_dH": 0,
                    "HardnessIN_fH": 0,
                    "HardnessIN_mmol_l": 0,
                    "HardnessIN_CaCO3": 0,
                    "HardnessOUT_dH": 0,
                    "HardnessOUT_fH": 0,
                    "HardnessOUT_mmol_l": 0,
                    "HardnessOUT_CaCO3": 0,
                    "CapacityColumn1_ml_dH": 0,
                    "CapacityColumn2_ml_dH": 0,
                    "RegenerativLevel": 0,
                    "RegenerativRemainingDays": 0,
                    "RegenerativSinceSetup_g": 0,
                    "RegenerationCounterColumn1": 0,
                    "RegenerationCounterColumn2": 0,
                    "RegenerationCountSinceSetup": 0,
                    "LastRegenerationColumn1": null,
                    "LastRegenerationColumn2": null,
                    "LastServiceCustomer": null,
                    "LastServiceTechnican": null,
                    "HolidayModeStartTime": -1,
                    "DosingSinceSetup_ml": 0
                }
                """;
        Gson gson = new Gson();
        CurrentDataDTO dto = gson.fromJson(json, CurrentDataDTO.class);

        assertNotNull(dto);
        assertNull(dto.activeErrorIDs);
        assertNull(dto.firmwareVersion);
        assertNull(dto.lastRegenerationColumn1);
        assertEquals(-1, dto.holidayModeStartTime);
    }

    @Test
    void testDailyDataDeserialization() {
        Gson gson = new Gson();
        Map<String, Integer> data = gson.fromJson(SAMPLE_DAILY_DATA,
                new TypeToken<Map<String, Integer>>() {
                }.getType());

        assertNotNull(data);
        assertEquals(0, data.get("0000_0029_l"));
        assertEquals(15, data.get("0600_0629_l"));
        assertEquals(42, data.get("0630_0659_l"));
        assertEquals(28, data.get("0700_0729_l"));
        assertEquals(0, data.get("2330_2359_l"));
    }

    @Test
    void testMonthlyDataDeserialization() {
        Gson gson = new Gson();
        Map<String, Integer> data = gson.fromJson(SAMPLE_MONTHLY_DATA,
                new TypeToken<Map<String, Integer>>() {
                }.getType());

        assertNotNull(data);
        assertEquals(320, data.get("Day01_l"));
        assertEquals(285, data.get("Day02_l"));
        assertEquals(410, data.get("Day15_l"));
        assertEquals(0, data.get("Day31_l"));
    }

    @Test
    void testYearlyDataDeserialization() {
        Gson gson = new Gson();
        Map<String, Integer> data = gson.fromJson(SAMPLE_YEARLY_DATA,
                new TypeToken<Map<String, Integer>>() {
                }.getType());

        assertNotNull(data);
        assertEquals(9500, data.get("Month01_l"));
        assertEquals(8200, data.get("Month02_l"));
        assertEquals(12000, data.get("Month06_l"));
        assertEquals(10500, data.get("Month12_l"));
    }

    @Test
    void testMalformedJsonThrowsException() {
        Gson gson = new Gson();
        assertThrows(Exception.class, () -> {
            gson.fromJson("not valid json {{{", CurrentDataDTO.class);
        });
    }

    @Test
    void testEmptyJsonObject() {
        Gson gson = new Gson();
        CurrentDataDTO dto = gson.fromJson("{}", CurrentDataDTO.class);
        assertNotNull(dto);
        assertNull(dto.activeErrorIDs);
        assertEquals(0, dto.showError);
        assertEquals(0, dto.currentFlowrate);
    }
}
