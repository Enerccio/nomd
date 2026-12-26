---
label: The Android app
icon: device-mobile
order: 295
---

# The Android app

The Android app does what the [iPhone app](ios.md) does, on phones and on tablets: the diary, foods, recipes, supplements, kitchenware,
statistics, bloodwork, sharing and your body settings, with the barcode scanner, the camera, the weighing calculator and your
measurements, sleep and workouts from [Health Connect](#health-connect). It needs **Android 11** or newer.

The screens have the same names and the same buttons as on the iPhone, so **[the iPhone app's page](ios.md) describes them** and is not
repeated here. This page has what is different on Android. What the app leaves to the web is the same too: the prompts of the
language models, label templates, the meal groups, the nutrient targets (it shows them) and the administration.

The app shows the language of the device, or the one you pick for it in Android's **Settings → Apps → nomd → Language** (Android 13 and newer).
It follows the light and dark theme of the device.

## Installing it

The app is a file, `nomd-<version>-debug.apk`, that you or whoever runs your server [builds](../../developer/android-app.md#building-and-running).
Open it on the device and allow the app you opened it with to install apps when Android asks.

## Connecting it to your server

As on the [iPhone](ios.md#connecting-it-to-your-server): **Scan the server's QR code** (made in the web under **Settings → API keys → Pair a
device**; the device's own camera app opens it in nomd too), the server with your login and password, or an API key. The session is
kept encrypted with a key of the device's Keystore and renewed by itself.

## On a phone

![The diary on a phone](../../images/android-diary.png)

The five tabs **Diary**, **Foods**, **Inventory**, **Statistics** and **More** are at the bottom; the back gesture goes back a screen or closes what is open.
Turned on its side, the phone shows the tabs at the left.

## On a tablet

![The diary on a tablet, held sideways](../../images/android-tablet-diary.png)

The tabs are at the left, and a wide screen (a tablet held sideways) is used in two halves:

- **Diary**: the meals at the left; the budget, water, supplements, exercise, measurements, notes and the evaluation at the right, each scrolling on its own.
- **Foods**, **Inventory** and **More**: the list at the left stays, and what you pick opens at the right.
- **Statistics**: the graphs in two columns.
- **A recipe's editor**: the [recipe assistant](../foods/recipes.md#the-recipe-assistant) is open beside the recipe, so you see it change as you talk.

![A recipe with its assistant on a tablet](../../images/android-tablet-recipe.png)

Everything else opens as a window in the middle. Held upright the tablet shows one list, like a phone.

![The inventory on a tablet](../../images/android-tablet-inventory.png)

## Shopping

![Shopping on a phone](../../images/android-shopping.png)

The [shopping mode](ios.md#shopping), the [receipts](ios.md#receipts) and the [reminders](ios.md#reminders) work as on the iPhone. Android sends what waits as soon as there is a connection, also when nomd is closed.
A reminder may come up to an hour after its time, because Android saves the battery that way.

## In place of the iPhone's swipes

A row has a **⋮** button with everything the iPhone has behind a swipe: on a diary entry **Eaten** (planned food), **Copy**, **Move**, **Group** or
**Remove from group**, and **Delete**; on a group **Copy**, **Move** and **Disband**. Where a row has no such button, **Delete** is on the page the row opens.

- **Hold an entry** (or a group) and drag it to put it elsewhere in its meal or into another meal; a line shows where it goes.
- **Swipe over the diary** to the left or right for the next day or the one before. A tap on the day's name at the top opens the calendar.

A number field takes a calculation (*144/30*); its **+**, **−**, **×**, **÷** and parentheses appear under the field while you type in it.

Photos come from the camera, the device's photo picker (nomd sees only the photos you pick) or **Paste**; PDFs from the device's files.

## Health Connect

**More → Health Connect** is what [Apple Health](apple-health.md) is on the iPhone. nomd reads your **measurements, sleep and workouts** from Android's
Health Connect and sends them to your server, and can write each day's **nutrition** to it. What a watch's or a scale's app writes to
Health Connect comes along, so turn that on in the watch's or the scale's app first.

Health Connect is part of Android 14 and newer. On older versions it is an app from Google Play; nomd offers **Get Health Connect** when it is missing.

| Setting | Meaning |
|---|---|
| **Sync with Health Connect** | the main switch; Android asks which kinds of data nomd may read. You may allow only some: the others are left out |
| **Read from** | the first day read, 30 days back at first. Keep it **after the last day of an import** (from Cronometer, say), or the measurements of those days are there twice |
| **Write nutrition to Health Connect** | writes the totals of each day of the last two weeks, one record per day, which a later sync replaces |
| **Sync now** | runs a sync at once; under it are the time of the last one, what it did, and in red why one failed |

nomd syncs when you open the app and about once an hour in the background, if you allowed reading in the background. Each sync sends
everything of a window (from a week before the last sync to the end of today) and the server makes its rows from Health Connect the
same, as it does [for Apple Health](apple-health.md#when-it-syncs): late data arrives, data removed there goes away, and what you typed or imported is
never touched.

The energy of a workout is the active energy recorded during it. An app that records only the total energy of the workout gives
that one. Waist is not read: Health Connect has no place for it.

## Without a connection, and unsaved changes

Both work as on the iPhone: see [Without a connection](ios.md#without-a-connection) and [Unsaved changes](ios.md#unsaved-changes).
