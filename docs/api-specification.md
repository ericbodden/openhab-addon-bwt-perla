# BWT Perla API Specification

## Connection
- **Protocol**: HTTP (plain, not HTTPS)
- **Port**: 8080 (default)
- **Auth**: HTTP Basic Auth, username=`user`, password=Login-Code
- **Method**: GET only
- **Response**: JSON
- **Timeout**: 10 seconds recommended
- **Prereqs**: Firmware >= 2.02xx, API enabled in device menu (*Einstellungen > Allgemeines > Verbindung*)

## Endpoints

### GET /api/GetCurrentData
Returns JSON object with 31 fields:

| Field | Type | Unit | Description |
|---|---|---|---|
| `ActiveErrorIDs` | String | - | Comma-separated error IDs |
| `BlendedWaterSinceSetup_l` | int | l | Output water since setup |
| `CapacityColumn1_ml_dH` | int | ml*°dH | Remaining capacity column 1 |
| `CapacityColumn2_ml_dH` | int | ml*°dH | Remaining capacity column 2 |
| `CurrentFlowrate_l_h` | int | l/h | Current flow rate |
| `DosingSinceSetup_ml` | int | ml | Dosing agent since setup (Hybrid only) |
| `FirmwareVersion` | String | - | Software version |
| `HardnessIN_CaCO3` | int | ppm | Input hardness CaCO3 |
| `HardnessIN_dH` | int | °dH | Input hardness German degrees |
| `HardnessIN_fH` | int | °fH | Input hardness French degrees |
| `HardnessIN_mmol_l` | int | mmol/l | Input hardness mmol/l |
| `HardnessOUT_CaCO3` | int | ppm | Output hardness CaCO3 |
| `HardnessOUT_dH` | int | °dH | Output hardness German degrees |
| `HardnessOUT_fH` | int | °fH | Output hardness French degrees |
| `HardnessOUT_mmol_l` | int | mmol/l | Output hardness mmol/l |
| `HolidayModeStartTime` | int | - | -1/0=disabled, 1=active, >1=UNIX timestamp |
| `LastRegenerationColumn1` | String | - | DateTime of last regen column 1 |
| `LastRegenerationColumn2` | String | - | DateTime of last regen column 2 |
| `LastServiceCustomer` | String | - | DateTime of last customer maintenance |
| `LastServiceTechnican` | String | - | DateTime of last expert service (API TYPO) |
| `OutOfService` | int | - | 0=normal, non-zero=out of service |
| `RegenerationCounterColumn1` | int | - | Regen count column 1 |
| `RegenerationCounterColumn2` | int | - | Regen count column 2 |
| `RegenerationCountSinceSetup` | int | - | Total regen count |
| `RegenerativLevel` | int | % | Salt fill level |
| `RegenerativRemainingDays` | int | days | Days until salt empty |
| `RegenerativSinceSetup_g` | int | g | Salt consumed since setup |
| `ShowError` | int | - | 0=OK(blue), 1=Warning(yellow), 2=Error(red) |
| `WaterSinceSetup_l` | int | l | Total water since setup |
| `WaterTreatedCurrentDay_l` | int | l | Water treated today |
| `WaterTreatedCurrentMonth_l` | int | l | Water treated this month |
| `WaterTreatedCurrentYear_l` | int | l | Water treated this year |

### GET /api/GetDailyData
48 fields, one per half-hour slot. Pattern: `HHMM_HHMM_l` → integer (liters).
Example: `"0000_0029_l": 0, "0030_0059_l": 0, ... "2330_2359_l": 0`

### GET /api/GetMonthlyData
31 fields, one per day. Pattern: `DayDD_l` → integer (liters).
Example: `"Day01_l": 320, "Day02_l": 285, ... "Day31_l": 0`

### GET /api/GetYearlyData
12 fields, one per month. Pattern: `MonthMM_l` → integer (liters).
Example: `"Month01_l": 9500, ... "Month12_l": 10500`

## Nomenclature
| German | English |
|---|---|
| Aufbereitetes Wasser | Fully softened water (0°dH) |
| Ausgangswasser | Output/blended water |
| Eingangswasserhärte | Input water hardness |
| Regeneriermittel | Regenerative salt (NaCl) |
| Rest-Kapazität | Remaining capacity |
| Säule 1/2 | Column 1/2 (left/right) |
| Vollenthärtetes Wasser | Fully softened water (0°dH) |
