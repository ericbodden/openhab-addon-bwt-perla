# Channel Mappings (122 total)

## Channel Group: `current-data` (31 channels)

| Channel ID | Item Type | JSON Field | Notes |
|---|---|---|---|
| `active-error-ids` | `String` | `ActiveErrorIDs` | Comma-separated |
| `show-error` | `Number` | `ShowError` | 0=OK, 1=Warning, 2=Error |
| `out-of-service` | `Switch` | `OutOfService` | 0→OFF, non-zero→ON |
| `firmware-version` | `String` | `FirmwareVersion` | |
| `current-flowrate` | `Number:VolumetricFlowRate` | `CurrentFlowrate_l_h` | unitHint="l/h" |
| `blended-water-since-setup` | `Number:Volume` | `BlendedWaterSinceSetup_l` | unitHint="l" |
| `water-since-setup` | `Number:Volume` | `WaterSinceSetup_l` | unitHint="l" |
| `water-treated-current-day` | `Number:Volume` | `WaterTreatedCurrentDay_l` | unitHint="l" |
| `water-treated-current-month` | `Number:Volume` | `WaterTreatedCurrentMonth_l` | unitHint="l" |
| `water-treated-current-year` | `Number:Volume` | `WaterTreatedCurrentYear_l` | unitHint="l" |
| `hardness-in-dh` | `Number` | `HardnessIN_dH` | No standard UoM |
| `hardness-in-fh` | `Number` | `HardnessIN_fH` | |
| `hardness-in-mmol` | `Number` | `HardnessIN_mmol_l` | |
| `hardness-in-caco3` | `Number` | `HardnessIN_CaCO3` | |
| `hardness-out-dh` | `Number` | `HardnessOUT_dH` | |
| `hardness-out-fh` | `Number` | `HardnessOUT_fH` | |
| `hardness-out-mmol` | `Number` | `HardnessOUT_mmol_l` | |
| `hardness-out-caco3` | `Number` | `HardnessOUT_CaCO3` | |
| `capacity-column1` | `Number` | `CapacityColumn1_ml_dH` | Compound unit, no UoM |
| `capacity-column2` | `Number` | `CapacityColumn2_ml_dH` | |
| `regenerativ-level` | `Number:Dimensionless` | `RegenerativLevel` | unitHint="%" |
| `regenerativ-remaining-days` | `Number:Time` | `RegenerativRemainingDays` | unitHint="d" |
| `regenerativ-since-setup` | `Number:Mass` | `RegenerativSinceSetup_g` | unitHint="g" |
| `regeneration-count-column1` | `Number` | `RegenerationCounterColumn1` | |
| `regeneration-count-column2` | `Number` | `RegenerationCounterColumn2` | |
| `regeneration-count-since-setup` | `Number` | `RegenerationCountSinceSetup` | |
| `last-regeneration-column1` | `DateTime` | `LastRegenerationColumn1` | Parsed from string |
| `last-regeneration-column2` | `DateTime` | `LastRegenerationColumn2` | |
| `last-service-customer` | `DateTime` | `LastServiceCustomer` | |
| `last-service-technician` | `DateTime` | `LastServiceTechnican` | Note API typo |
| `holiday-mode` | `Number` | `HolidayModeStartTime` | -1/0/1/timestamp |
| `dosing-since-setup` | `Number:Volume` | `DosingSinceSetup_ml` | unitHint="ml" |

## Channel Group: `daily-data` (48 channels)
All `Number:Volume` with unitHint="l". Key mapping: `HHMM_HHMM_l` → `slot-HHMM-HHMM`

| Channel ID | JSON Field |
|---|---|
| `slot-0000-0029` | `0000_0029_l` |
| `slot-0030-0059` | `0030_0059_l` |
| ... (every 30 min) | |
| `slot-2330-2359` | `2330_2359_l` |

## Channel Group: `monthly-data` (31 channels)
All `Number:Volume` with unitHint="l". Key mapping: `DayDD_l` → `day-DD`

| Channel ID | JSON Field |
|---|---|
| `day-01` | `Day01_l` |
| `day-02` | `Day02_l` |
| ... | |
| `day-31` | `Day31_l` |

## Channel Group: `yearly-data` (12 channels)
All `Number:Volume` with unitHint="l". Key mapping: `MonthMM_l` → `month-MM`

| Channel ID | JSON Field |
|---|---|
| `month-01` | `Month01_l` |
| `month-02` | `Month02_l` |
| ... | |
| `month-12` | `Month12_l` |
