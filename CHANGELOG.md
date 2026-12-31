# Changelog

The section of a version becomes the text of its release.

## 2.1.0

- The dashboard shows when the next regeneration is expected and how much resin is left. This is an estimate for devices with one column, as the device does not tell it. The resin appears after the first regeneration
- A running regeneration is shown, with the brine flowing from the salt to the resin
- Fixed: the hint about running water also came if water was used several times in a row, for example by a washing machine. Now it only comes if there was no break of more than about ten minutes

## 2.0.0

### New: Water Dashboard

The add-on now comes with a page of its own. Find it in the openHAB Main UI under _Other Apps → Water Dashboard_.

- **Now:** water flowing through the house, water used today, hardness, salt, last regeneration and next maintenance. No items needed.
- **History:** water, salt, regenerations and salt level by week, month, year and in total. It uses the values your persistence service has stored, also from before the update.
- **Optional alerts:** water that does not stop running, low salt, problems reported by the device and holiday mode.
- **Notifications (optional):** these include running water, low salt, due maintenance, and water used while nobody is at home.
- English and German, light and dark, for phones, tablets and computers.

### Before you update

- **Needs openHAB 5.3** or a later 5.x version. For 5.1 and 5.2 use version 1.0.2, which has the same channels but no dashboard.
- **Remove version 1.0.x first.** Two versions at the same time do not work.
- Your things, items and history stay as they are, and all channels are the same.

## 1.0.2

- Values with decimals no longer take the device offline. Thanks to @quinche
- The channel descriptions say which water they count: "water treated" and "water since setup" are only the fully softened part

## 1.0.1

- The texts for the error codes (`bwt_error.map`) are part of the add-on, no need to copy the file

## 1.0.0

- First release
