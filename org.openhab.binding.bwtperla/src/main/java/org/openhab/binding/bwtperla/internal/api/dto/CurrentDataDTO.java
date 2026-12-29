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
    public double currentFlowrate;

    @SerializedName("BlendedWaterSinceSetup_l")
    public double blendedWaterSinceSetup;

    @SerializedName("WaterSinceSetup_l")
    public double waterSinceSetup;

    @SerializedName("WaterTreatedCurrentDay_l")
    public double waterTreatedCurrentDay;

    @SerializedName("WaterTreatedCurrentMonth_l")
    public double waterTreatedCurrentMonth;

    @SerializedName("WaterTreatedCurrentYear_l")
    public double waterTreatedCurrentYear;

    @SerializedName("HardnessIN_dH")
    public double hardnessInDH;

    @SerializedName("HardnessIN_fH")
    public double hardnessInFH;

    @SerializedName("HardnessIN_mmol_l")
    public double hardnessInMmol;

    @SerializedName("HardnessIN_CaCO3")
    public double hardnessInCaCO3;

    @SerializedName("HardnessOUT_dH")
    public double hardnessOutDH;

    @SerializedName("HardnessOUT_fH")
    public double hardnessOutFH;

    @SerializedName("HardnessOUT_mmol_l")
    public double hardnessOutMmol;

    @SerializedName("HardnessOUT_CaCO3")
    public double hardnessOutCaCO3;

    @SerializedName("CapacityColumn1_ml_dH")
    public double capacityColumn1;

    @SerializedName("CapacityColumn2_ml_dH")
    public double capacityColumn2;

    @SerializedName("RegenerativLevel")
    public double regenerativLevel;

    @SerializedName("RegenerativRemainingDays")
    public double regenerativRemainingDays;

    @SerializedName("RegenerativSinceSetup_g")
    public double regenerativSinceSetup;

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
    public double dosingSinceSetup;
}
