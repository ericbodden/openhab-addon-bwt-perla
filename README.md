# BWT Perla Binding with Dashboard for OpenHAB

<img align="right" src="doc/tour.gif" alt="Tour of the Water Dashboard with sample data: water flowing through the house, months and years, salt and hints" width="286">

Connects **BWT Perla** and **Rondomat Duo** water softeners to openHAB, using the local interface of the device. It only reads values and needs no cloud; only the optional notifications use the openHAB Cloud.

Since version 2.0 it brings the **Water Dashboard**: what is flowing right now, and how much water and salt you used, per week, month, year and in total. Install it, add your device, open the page.

- **Live view** of the water through the house, softened and mixed in. No items needed.
- **History** of water, salt, regenerations and salt level, from the items you store anyway, also from before the installation.
- **Hints** about running water, low salt and problems of the device, on request as a notification on your phone, also if water is used while nobody is at home.
- English and German, light and dark, for phones, tablets and computers.

| Now | Water in a year | Salt in a year |
|---|---|---|
| ![House with flowing water, water today, salt, last regeneration and next maintenance](doc/live.png) | ![Bars with softened and mixed-in water per month](doc/year.png) | ![Bars with the salt per month, below them the salt level](doc/salt.png) |

_All pictures show sample data._

> The dashboard has been running on one real device so far, a Perla with one column. If you have two columns, a Rondomat Duo or a Perla Hybrid, please [tell me](../../issues) how it works for you.

## Supported Devices

- BWT Perla (all variants including Perla Hybrid)
- BWT Rondomat Duo

The device must have firmware version **2.02xx or higher** and the local API must be enabled.

## Prerequisites

- **openHAB 5.3** or a later 5.x version. For 5.1 and 5.2 use version 1.0.x, which has the same channels but no dashboard
- The BWT device must be on the **same local network** as openHAB
- The local API must be enabled on the device:
  *Einstellungen > Allgemeines > Verbindung*
- You need the **Login Code** (sent via email upon product registration with BWT)

## Installation

From the Community Marketplace: install **BWT Perla Binding with Dashboard for OpenHAB** in the Add-on Store.

By hand: download the JAR from [Releases](../../releases) and copy it to the `addons` folder of openHAB.

**Updating from 1.0.x:** Remove the old version first, whether it came from the marketplace or from the `addons` folder. Two versions at the same time do not work. Things, items and their history stay as they are, and all channels are the same.

## Configuration

### Thing Configuration

| Parameter | Required | Default | Description |
|---|---|---|---|
| `hostname` | Yes | - | IP address or hostname of the BWT device |
| `port` | No | 8080 | HTTP port of the device API |
| `password` | Yes | - | Login Code for API authentication |
| `currentDataPollingInterval` | No | 60 | Polling interval for current data (seconds) |
| `consumptionDataPollingInterval` | No | 3600 | Polling interval for consumption data (seconds) |

### Example Thing (UI)

1. Go to **Settings > Things > Add Thing**
2. Select **BWT Perla Binding with Dashboard for OpenHAB**
3. Select **BWT Perla Water Softener**
4. Enter the hostname/IP and Login Code

### Example Thing (text file)

See [examples/bwtperla.things](examples/bwtperla.things) for a complete example.

```
Thing bwtperla:device:mysoftener "Water Softener" [ hostname="192.168.1.100", password="your-login-code" ]
```

## Water Dashboard

Open the tile **Water Dashboard** in the panel _Other Apps_ of the main UI, or `/waterdashboard/index.html`. It is available in English and German, follows the light or dark mode of openHAB, and works on phones, tablets and computers.

- **Now:** water flow, softened and mixed-in part, hardness, salt, last and next regeneration, next maintenance. The beads of the resin change their colour as it is used up. These values come directly from the device, no items are needed. While the page is open the device is asked every ten seconds.
- **History:** water per day, month and year, softened and mixed in; salt, salt per m³, regenerations and the salt level.
- **Hints:** running water, low salt, problems reported by the device, holiday mode (the device shuts off the water until it is switched off there).
- **Notifications**, if you switch them on.

### History

The history needs five items and a persistence service that can be queried for a period, such as rrd4j, InfluxDB or JDBC. MapDB only keeps the latest value and is not sufficient. Values stored before the installation are used, too.

| Channel | Needed for |
|---|---|
| `current-data#blended-water-since-setup` | all water; without it there is no history |
| `current-data#water-since-setup` | softened and mixed-in part |
| `current-data#regenerativ-since-setup` | salt |
| `current-data#regeneration-count-since-setup` | regenerations |
| `current-data#regenerativ-level` | salt level |

```java
Number:Volume Water_Total   "Water"         { channel="bwtperla:device:mysoftener:current-data#blended-water-since-setup", unit="l" }
Number:Volume Water_Soft    "Softened"      { channel="bwtperla:device:mysoftener:current-data#water-since-setup", unit="l" }
Number:Mass   Salt_Total    "Salt"          { channel="bwtperla:device:mysoftener:current-data#regenerativ-since-setup", unit="g" }
Number        Regenerations "Regenerations" { channel="bwtperla:device:mysoftener:current-data#regeneration-count-since-setup" }
Number:Dimensionless Salt_Level "Salt level" { channel="bwtperla:device:mysoftener:current-data#regenerativ-level", unit="%" }
```

If your items already have a history, do not change their unit.

The add-on does not store the counters a second time. It only keeps the totals of closed days, a few numbers per day, so that a year does not have to be read again each time. Without items the page shows what the device remembers itself: the days of this month and the months of this year, marked with "≈".

### Settings

_Settings → Add-on Settings → Water Dashboard_, the link at the bottom of the page, or a file `services/waterdashboard.cfg` with lines like `saltLevel=30`.

| Setting | Name | Default |
|---|---|---|
| Hint if water has been running for hours | `continuousHours` | 2 |
| Hint if the salt level is this low (%), 0 for never | `saltLevel` | 20 |
| Months between two maintenances by you and by a technician, 0 to hide them | `customerServiceMonths`, `technicianServiceMonths` | 6, 24 |
| Send the hints as notifications | `notification` | off |
| Item that is OFF while nobody is at home, for a notification if water is used then | `presenceItem` | none |
| Days ahead for the notification about a maintenance by a technician | `technicianServiceLeadDays` | 20 |
| Recipients, empty for everybody | `notificationRecipients` | everybody |
| Colors for the light and the dark theme | `color.light.*`, `color.dark.*` with `soft`, `mixed`, `salt` | |

Notifications need the _openHAB Cloud Connector_ and the openHAB app.

With `notification` switched on you are told about running water, low salt and due maintenance, once each.

With a `presenceItem` in addition, a switch or a group of switches, you are told if water is used while the item is OFF: at least two litres, not counting the first five minutes after leaving, and at most one notification every three hours. A washing machine or dishwasher that is still running, or an irrigation behind the device, causes a notification as well.

### Good to know

- The device only tells when the last maintenance was. The dashboard calculates the next one from the interval in the settings; choose the one that fits the display of your device. The reminder of the device itself appears as a hint.
- Only water that runs through the device is counted. A garden tap in front of it is missing.
- The hints about running water, also while nobody is at home, are no protection against leaks. The first one appears if water was running for the chosen time without a break of more than about ten minutes. The device only counts whole litres, so this notices about 6 litres an hour or more. It starts again when openHAB is restarted.
- "≈" marks estimates: values from the device's own tables, and days for which values are missing around midnight. rrd4j keeps older values only as averages of 15 minutes, so water used around midnight may then count for the other day; the sum stays the same.
- The page needs a login if openHAB does. It never shows the address or the login code of the device.
- Parameters of the address: `view=live|history`, `period=week|month|year|total`, `date=YYYY-MM-DD`, `aspect=water|salt`, `theme=light|dark`, `lang=de|en`, `device=<UID of the thing>` if you have several, `demo=1` for sample data.

## Channels

The binding provides **123 channels** organized in 4 channel groups.

### Current Data (32 channels)

Live device status polled at `currentDataPollingInterval` (default: 60 seconds).

| Channel | Type | Description |
|---|---|---|
| `current-data#active-error-ids` | String | Comma-separated active error IDs |
| `current-data#show-error` | Number | Error state: 0=OK, 1=Warning, 2=Error |
| `current-data#out-of-service` | Switch | Device out of service |
| `current-data#firmware-version` | String | Firmware version |
| `current-data#current-flowrate` | Number:VolumetricFlowRate | Current water flow rate (l/h) |
| `current-data#blended-water-since-setup` | Number:Volume | All water that has left the device since setup, softened and mixed-in (l) |
| `current-data#water-since-setup` | Number:Volume | Fully softened water since setup, without the hard water mixed in (l) |
| `current-data#water-treated-current-day` | Number:Volume | Fully softened water today (l) |
| `current-data#water-treated-current-month` | Number:Volume | Fully softened water this month (l) |
| `current-data#water-treated-current-year` | Number:Volume | Fully softened water this year (l) |
| `current-data#hardness-in-dh` | Number | Input hardness (°dH) |
| `current-data#hardness-in-fh` | Number | Input hardness (°fH) |
| `current-data#hardness-in-mmol` | Number | Input hardness (mmol/l) |
| `current-data#hardness-in-caco3` | Number | Input hardness (ppm CaCO3) |
| `current-data#hardness-out-dh` | Number | Output hardness (°dH) |
| `current-data#hardness-out-fh` | Number | Output hardness (°fH) |
| `current-data#hardness-out-mmol` | Number | Output hardness (mmol/l) |
| `current-data#hardness-out-caco3` | Number | Output hardness (ppm CaCO3) |
| `current-data#capacity-column1` | Number | Remaining capacity column 1 (ml*°dH) |
| `current-data#capacity-column2` | Number | Remaining capacity column 2 (ml*°dH) |
| `current-data#regenerativ-level` | Number:Dimensionless | Salt fill level (%) |
| `current-data#regenerativ-remaining-days` | Number:Time | Days until salt is empty |
| `current-data#regenerativ-since-setup` | Number:Mass | Salt consumed since setup (g) |
| `current-data#regeneration-count-column1` | Number | Regeneration count column 1 |
| `current-data#regeneration-count-column2` | Number | Regeneration count column 2 |
| `current-data#regeneration-count-since-setup` | Number | Total regeneration count |
| `current-data#last-regeneration-column1` | DateTime | Last regeneration column 1 |
| `current-data#last-regeneration-column2` | DateTime | Last regeneration column 2 |
| `current-data#last-service-customer` | DateTime | Last customer maintenance |
| `current-data#last-service-technician` | DateTime | Last technician service |
| `current-data#holiday-mode` | Number | Holiday mode (-1/0=off, 1=active, >1=scheduled UNIX timestamp) |
| `current-data#dosing-since-setup` | Number:Volume | Dosing agent consumed since setup (ml, Hybrid only) |

> **Which channel is the water consumption?** `blended-water-since-setup` counts everything that flows into the house. All other volumes, including the daily, monthly and yearly consumption below, only count the fully softened part. The hard water that is mixed in to reach the output hardness is missing there.

### Daily Consumption (48 channels)

Water consumption per 30-minute slot for the current day, polled at `consumptionDataPollingInterval`.

Channels follow the pattern `daily-data#slot-HHMM-HHMM` (e.g., `daily-data#slot-0600-0629`).
All channels are `Number:Volume` in liters.

### Monthly Consumption (31 channels)

Water consumption per day for the current month.

Channels follow the pattern `monthly-data#day-DD` (e.g., `monthly-data#day-15`).
All channels are `Number:Volume` in liters.

### Yearly Consumption (12 channels)

Water consumption per month for the current year.

Channels follow the pattern `yearly-data#month-MM` (e.g., `yearly-data#month-06`).
All channels are `Number:Volume` in liters.

## Full Example

See the [examples/](examples/) directory for complete `.things` and `.items` files covering all channels.

## How It Works

The binding communicates with the BWT device over HTTP on the local network. It uses HTTP Basic Authentication with the username `user` and the Login Code as the password.

Two independent polling loops run at configurable intervals:

- **Current data** (default: every 60 seconds) — polls `/api/GetCurrentData` for live device status. This drives the Thing's ONLINE/OFFLINE status.
- **Consumption data** (default: every 3600 seconds) — polls `/api/GetDailyData`, `/api/GetMonthlyData`, and `/api/GetYearlyData` for historical water consumption. Failures here only log warnings and do not affect the Thing status.

All channels are **read-only**. The only supported command is `REFRESH`, which triggers an immediate poll of the relevant data.

## Error Codes

The `active-error-ids` channel contains a comma-separated list of active error IDs. The `show-error` channel indicates the overall severity (0=OK, 1=Warning, 2=Error). See [docs/error-codes.md](docs/error-codes.md) for a full reference of all 37 device error codes.

## References

- [Description of the local API](docs/api-specification.md) in this repository
- [Manual of the API by BWT (PDF, German, 2023)](https://community.symcon.de/uploads/short-url/tIGVBAo8qSnWRMHljHcojnu3lQk.pdf), a copy in the Symcon community; it is no longer at its old address at BWT
- [bwt_api](https://github.com/dkarv/bwt_api), a Python library for the same API
- [Loxberry Wiki — BWT API](https://wiki.loxberry.de/plugins/bwt_aqua/start)

## Development

```bash
cd org.openhab.binding.bwtperla
mvn verify                       # needs Java 21, the JAR ends up in target/
node --test ../web-test/*.mjs    # tests of the page
```

`test-instance/ci.sh` runs the add-on in a real openHAB with a pretended device, as GitHub Actions does for every push. A tag like `v2.0.0` creates a draft release with the section of that version in [CHANGELOG.md](CHANGELOG.md).

## License

This project is licensed under the [Eclipse Public License 2.0](https://www.eclipse.org/legal/epl-2.0/).
