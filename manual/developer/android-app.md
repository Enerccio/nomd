---
label: Android app
icon: device-mobile
order: 685
covers:
  - nomd-android/pom.xml
  - nomd-android/build.gradle.kts
  - nomd-android/settings.gradle.kts
  - nomd-android/gradle/libs.versions.toml
  - nomd-android/client
  - nomd-android/app
  - nomd-android/protocol/build.gradle.kts
  - nomd-protocol/src/test/java/com/github/enerccio/nomd/protocol/kotlin
verified: e29d856
---

# Android app

`nomd-android` is a Kotlin and Jetpack Compose app for Android 11 (API 30) and later, on phones and tablets: a native client of the
[HTTP API](api.md) with the features of the [iOS app](ios-app.md). It is built by Gradle; it is in the Maven reactor only with the
profile `android`.

When a feature changes in one app, change the other: the screens, texts and rules are meant to be the same, and the client's
logic is a port of the Swift code, file by file.

## Layout

| Module | What it is | iOS counterpart |
|---|---|---|
| `protocol` | the records of the schemas (kotlinx.serialization), **generated, never edited**; plain JVM | `NomdProtocol` |
| `client` | the HTTP client and the login (`NomdClient` on OkHttp), offline work (`Offline.kt`), the health sync's logic (`HealthSyncLogic`), calculations (`Formula`), sorting; plain JVM, tested without a device | `NomdClient` |
| `app` | the application | `NomdApp` |

In `app` (`io.github.enerccio.nomd.app`):

- `core`: `AppModel` (the session, errors, offline status, the server's today), `Drafts`, `Format`, `Settings`; no Compose screens.
- `ui`: the screens, one file per area (`DiaryScreen`, `FoodsScreen`, `RecipeEditor`, `Chat`, ...), and what they share: `Components` (sections,
  rows, number fields, menus), `Navigation`, `Media` (photos), `Scanner`, `Charts` (drawn on a `Canvas`), `Markdown`, `Theme`.
- `android`: what is Android's: `MainActivity`, `NomdApplication`, `KeystoreCredentialStore`, `HealthConnect`.

There is no dependency on Google Play services: barcodes and QR codes are read with ZXing from CameraX's frames.

## Navigation and wide screens

`Navigation.kt` has nomd's own small navigation: a `Nav` is the stack of screens opened from a tab or a sheet, and they stay composed
while covered, so each keeps what was typed and scrolled. `Screen` is a page with its bar, `Sheet` a dialog (the whole screen on a phone, a
window on a tablet, with a width of its own), `ListAndDetail` a list whose picked item opens beside it when there is room.

The width of the window decides, never the kind of device: from **600 dp** the tabs are a rail at the left, from **840 dp** there are two panes.
The activity handles rotation and resizing itself (`configChanges`), so nothing is lost when the layout changes. A `LazyColumn` whose rows
differ between the layouts needs a scroll state for each (`key(wide)`), or it opens scrolled to a wrong place.

Dragging in the diary (`EntryDrag` in `DiaryRows`, `MealList` in `DiaryScreen`) is nomd's own: a long press picks the row up, and from
then on the events are taken in the initial pass, before the list scrolls or a row opens.

## protocol: generated

`KotlinGenerator` (`nomd-protocol/src/test/java/.../protocol/kotlin`) writes `protocol/src/main/kotlin/.../generated` and the fixture tests
from the same model of the schemas as `SwiftGenerator`. An enum has an `UNKNOWN` value for what a newer server sends.

```bash
mvn -Pkotlin process-test-classes -pl nomd-protocol            # regenerate after a schema change
mvn -Pswift,kotlin process-test-classes -pl nomd-protocol      # both apps
```

The generated files are in git; `KotlinGeneratorTest` fails when they are stale and prints the command. A record may have the name of
one of Kotlin's own types (`Target`): import it by name, a star import loses to Kotlin's.

## client

It behaves as the Swift client: one method per route, tokens renewed one at a time, redirects that keep the method and body, the
kept answers and the queue of changes offline, assistant turns sent again with the same key. See
[NomdClient of the iOS app](ios-app.md#nomdclient); what is said there holds here.

`KeystoreCredentialStore` keeps the session in a file encrypted with an AES key of the Android Keystore. Backups are off
(`allowBackup="false"`). Plain `http` is allowed, because a home server is often one.

### Shopping

`ShoppingBasket.kt` and `StockReminders.kt` are ports of the [iPhone's](ios-app.md#shopping). In the app, `ShoppingScreen` uses `CameraPreview` (CameraX: frames for ZXing, an `ImageCapture` through `Shutter` for the photos in the same view);
`SeenCodes` counts a code read twice, once until it was out of sight. `StockNotifications.kt` has the reminders (inexact alarms, planned again after a restart of the device) and `BasketJob`, a `JobService` that sends what waits
when there is a network, also when the app is closed.

`ReceiptQueue.kt` is the port of the [iPhone's](ios-app.md#receipts); `BasketJob` sends its receipts too. The screens are in `ReceiptScreens.kt`.

`SuggestionScreens.kt` and the client's `StockProposals.kt` are the port of the iPhone's [suggestions](ios-app.md#suggestions), `CookingScreens.kt` and `CookingDraft.kt` of its [cooking](ios-app.md#cooking), `ShoppingListScreens.kt` of its [shopping list](ios-app.md#shopping), `PlannerScreens.kt` and the client's `Planner.kt` of its cooking planner.

To try the scanner, start an emulator with a picture as its camera: `emulator -avd <name> -camera-back imagefile:<picture.png>`; it reads the picture again whenever the camera opens.

## Texts

`app/src/main/res/values/strings.xml` and one folder per language of the web. The translations are those of the iOS app's String
Catalogs. A new text goes into every folder; `StringsTest` fails when a language lacks one or its placeholders differ. A text
outside a composable comes from `Texts.get(R.string.…)`, in the language of the app.

## Health Connect

`HealthConnect` reads the records and sends them to `POST /health/sync` with the source `health_connect`, with the same window, nights and nutrients as
[Apple Health on iOS](ios-app.md#apple-health). What differs:

- the daily values are Health Connect's aggregates by day, but a workout's energy is added up from the **raw records** of the app
  that recorded the workout (`HealthSyncLogic.energyWithin`): the aggregate adds an estimated resting energy where there are no records;
- without a permission its metrics are left out of the request, so nothing of them is removed on the server;
- `HealthSyncJob` (JobScheduler) runs about hourly, where the user allowed reading in the background;
- the permissions are in the manifest; `HealthRationaleActivity` is the explanation Health Connect asks for.

## Building and running

```bash
mvn -Pkotlin,android verify -pl nomd-android -am      # from the root: the Kotlin protocol, all JVM tests, the APK
cd nomd-android && ./gradlew test assembleDebug       # by hand
```

Needs the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`) and a JDK 21 that Gradle finds. The APK is
`app/build/outputs/apk/debug/nomd-<version>-debug.apk`; `-Pnomd.versionName` and `-Pnomd.versionCode` set the version.
`assembleRelease` signs only when `nomd.signing.storeFile`, `storePassword`, `keyAlias` and `keyPassword` are given as Gradle
properties; never put them in git.

```bash
adb install -r app/build/outputs/apk/debug/nomd-0.1.0-debug.apk
```

In the emulator the Mac's `localhost` is **`10.0.2.2`**: a dev server on port 8080 is `10.0.2.2:8080`.

## Tests

`./gradlew test` runs on the JVM: the generated fixtures, the client on a `FakeServer` (`NomdClientTest`, `OfflineTest`, `ShoppingTest`, `LogicTest`), and in the app
the editors' values (`EditorsTest`), the code reader (`CodeReaderTest`, `SeenCodesTest`) and the texts (`StringsTest`). There are no tests on a device: look at a changed
screen in an emulator, on a phone and on a tablet held sideways.

Not built yet: voice logging.
