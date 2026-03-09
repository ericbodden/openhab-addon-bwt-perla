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
package org.openhab.binding.bwtperla.internal;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.core.thing.ThingTypeUID;

/**
 * The {@link BWTPerlaBindingConstants} class defines common constants used across the binding.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@NonNullByDefault
public class BWTPerlaBindingConstants {

    public static final String BINDING_ID = "bwtperla";

    // Thing Type
    public static final ThingTypeUID THING_TYPE_DEVICE = new ThingTypeUID(BINDING_ID, "device");

    // Channel Group IDs
    public static final String CHANNEL_GROUP_CURRENT_DATA = "current-data";
    public static final String CHANNEL_GROUP_DAILY_DATA = "daily-data";
    public static final String CHANNEL_GROUP_MONTHLY_DATA = "monthly-data";
    public static final String CHANNEL_GROUP_YEARLY_DATA = "yearly-data";

    // Current Data Channel IDs
    public static final String CHANNEL_ACTIVE_ERROR_IDS = "active-error-ids";
    public static final String CHANNEL_SHOW_ERROR = "show-error";
    public static final String CHANNEL_OUT_OF_SERVICE = "out-of-service";
    public static final String CHANNEL_FIRMWARE_VERSION = "firmware-version";
    public static final String CHANNEL_CURRENT_FLOWRATE = "current-flowrate";
    public static final String CHANNEL_BLENDED_WATER_SINCE_SETUP = "blended-water-since-setup";
    public static final String CHANNEL_WATER_SINCE_SETUP = "water-since-setup";
    public static final String CHANNEL_WATER_TREATED_CURRENT_DAY = "water-treated-current-day";
    public static final String CHANNEL_WATER_TREATED_CURRENT_MONTH = "water-treated-current-month";
    public static final String CHANNEL_WATER_TREATED_CURRENT_YEAR = "water-treated-current-year";
    public static final String CHANNEL_HARDNESS_IN_DH = "hardness-in-dh";
    public static final String CHANNEL_HARDNESS_IN_FH = "hardness-in-fh";
    public static final String CHANNEL_HARDNESS_IN_MMOL = "hardness-in-mmol";
    public static final String CHANNEL_HARDNESS_IN_CACO3 = "hardness-in-caco3";
    public static final String CHANNEL_HARDNESS_OUT_DH = "hardness-out-dh";
    public static final String CHANNEL_HARDNESS_OUT_FH = "hardness-out-fh";
    public static final String CHANNEL_HARDNESS_OUT_MMOL = "hardness-out-mmol";
    public static final String CHANNEL_HARDNESS_OUT_CACO3 = "hardness-out-caco3";
    public static final String CHANNEL_CAPACITY_COLUMN1 = "capacity-column1";
    public static final String CHANNEL_CAPACITY_COLUMN2 = "capacity-column2";
    public static final String CHANNEL_REGENERATIV_LEVEL = "regenerativ-level";
    public static final String CHANNEL_REGENERATIV_REMAINING_DAYS = "regenerativ-remaining-days";
    public static final String CHANNEL_REGENERATIV_SINCE_SETUP = "regenerativ-since-setup";
    public static final String CHANNEL_REGENERATION_COUNT_COLUMN1 = "regeneration-count-column1";
    public static final String CHANNEL_REGENERATION_COUNT_COLUMN2 = "regeneration-count-column2";
    public static final String CHANNEL_REGENERATION_COUNT_SINCE_SETUP = "regeneration-count-since-setup";
    public static final String CHANNEL_LAST_REGENERATION_COLUMN1 = "last-regeneration-column1";
    public static final String CHANNEL_LAST_REGENERATION_COLUMN2 = "last-regeneration-column2";
    public static final String CHANNEL_LAST_SERVICE_CUSTOMER = "last-service-customer";
    public static final String CHANNEL_LAST_SERVICE_TECHNICIAN = "last-service-technician";
    public static final String CHANNEL_HOLIDAY_MODE = "holiday-mode";
    public static final String CHANNEL_DOSING_SINCE_SETUP = "dosing-since-setup";
}
