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
package org.openhab.binding.bwtperla.internal.api.dto;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * DTO for the GetCurrentData API response.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@NonNullByDefault
public class CurrentDataDTO {

    @SerializedName("ActiveErrorIDs")
    public @Nullable String activeErrorIDs;

    @SerializedName("ShowError")
    public int showError;

    @SerializedName("OutOfService")
    public int outOfService;

    @SerializedName("FirmwareVersion")
    public @Nullable String firmwareVersion;

    @SerializedName("CurrentFlowrate_l_h")
    public int currentFlowrate;

    @SerializedName("BlendedWaterSinceSetup_l")
    public int blendedWaterSinceSetup;

    @SerializedName("WaterSinceSetup_l")
    public int waterSinceSetup;

    @SerializedName("WaterTreatedCurrentDay_l")
    public int waterTreatedCurrentDay;

    @SerializedName("WaterTreatedCurrentMonth_l")
    public int waterTreatedCurrentMonth;

    @SerializedName("WaterTreatedCurrentYear_l")
    public int waterTreatedCurrentYear;

    @SerializedName("HardnessIN_dH")
    public int hardnessInDH;

    @SerializedName("HardnessIN_fH")
    public int hardnessInFH;

    @SerializedName("HardnessIN_mmol_l")
    public int hardnessInMmol;

    @SerializedName("HardnessIN_CaCO3")
    public int hardnessInCaCO3;

    @SerializedName("HardnessOUT_dH")
    public int hardnessOutDH;

    @SerializedName("HardnessOUT_fH")
    public int hardnessOutFH;

    @SerializedName("HardnessOUT_mmol_l")
    public int hardnessOutMmol;

    @SerializedName("HardnessOUT_CaCO3")
    public int hardnessOutCaCO3;

    @SerializedName("CapacityColumn1_ml_dH")
    public int capacityColumn1;

    @SerializedName("CapacityColumn2_ml_dH")
    public int capacityColumn2;

    @SerializedName("RegenerativLevel")
    public int regenerativLevel;

    @SerializedName("RegenerativRemainingDays")
    public int regenerativRemainingDays;

    @SerializedName("RegenerativSinceSetup_g")
    public int regenerativSinceSetup;

    @SerializedName("RegenerationCounterColumn1")
    public int regenerationCountColumn1;

    @SerializedName("RegenerationCounterColumn2")
    public int regenerationCountColumn2;

    @SerializedName("RegenerationCountSinceSetup")
    public int regenerationCountSinceSetup;

    @SerializedName("LastRegenerationColumn1")
    public @Nullable String lastRegenerationColumn1;

    @SerializedName("LastRegenerationColumn2")
    public @Nullable String lastRegenerationColumn2;

    @SerializedName("LastServiceCustomer")
    public @Nullable String lastServiceCustomer;

    @SerializedName("LastServiceTechnican")
    public @Nullable String lastServiceTechnician;

    @SerializedName("HolidayModeStartTime")
    public int holidayModeStartTime;

    @SerializedName("DosingSinceSetup_ml")
    public int dosingSinceSetup;
}
