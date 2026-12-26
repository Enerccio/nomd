---
label: iOS app
icon: device-mobile
order: 690
covers:
  - nomd-ios/project.yml
  - nomd-ios/pom.xml
  - nomd-ios/testflight.sh
  - nomd-ios/ExportOptions.plist
  - nomd-ios/App
  - nomd-ios/Packages/NomdClient
  - nomd-ios/Packages/NomdApp
  - nomd-ios/Packages/NomdProtocol/Package.swift
  - nomd-protocol/src/test/java/com/github/enerccio/nomd/protocol/swift
verified: d234179
---

# iOS app

`nomd-ios` is a SwiftUI app for iOS 17 and later, a native client of the [HTTP API](api.md). A user without the web does everything but
the advanced settings and administration (prompt templates, labels, diary categories, models, users), which stay in the web. It was
tried on a current iPhone and on an iPhone SE (2nd generation). It is built on a Mac with Xcode; it is in the Maven reactor only with the
profile `ios`.

## Layout

`project.yml` is the **XcodeGen** spec, and the source of the Xcode project: `nomd.xcodeproj` and `App/Info.plist` are generated and
not in git. The app target is only a shell (`App/NomdAppMain.swift`) around three Swift packages in `Packages/`:

| Package | What it is | Platforms |
|---|---|---|
| `NomdProtocol` | the records of the schemas: `Codable` structs and enums, **generated, never edited** | iOS 17, macOS 14 |
| `NomdClient` | the HTTP client and the login (`NomdClient`, an actor), the credential store, the Apple Health sync logic; tests with `swift test` | iOS 17, macOS 14 |
| `NomdApp` | the screens (`RootView`, `DiaryView`, `FoodsView`, `FoodSearchView`, `RecipeEditorView`, `AssistantViews`, `KitchenViews`, `StorageViews`, `BloodworkViews`, `ProfileViews`, `HealthView`, `LoginView`, `AppleHealth`, `Capture`, `AppModel`, `Support`); iOS only | iOS 17 |

Dependencies: `NomdApp` depends on `NomdProtocol` and `NomdClient`; `NomdClient` depends on `NomdProtocol`. The logic that can be
tested without a phone lives in `NomdClient` (it builds on the Mac), so `NomdApp` stays a thin layer of views. The root is a
`TabView`: Diary, Foods, Statistics and More (supplements, kitchenware, the weighing calculator, stored food, bloodwork, body and daily
energy, targets, Apple Health). Bloodwork (`BloodworkViews`) lists the reports from `/lab/reports`, graphs a marker's history with Swift
Charts and edits a report; reading one from files sends them to `POST /assistant/bloodwork` and opens the unsaved report in the
editor, saved with the files. Statistics (`ProfileViews`) draws the server's analysis of the weight trend (`WeightTrendSection`, `TrendWeeksView`
from `GET /statistics/trend`) and the nutrient gaps (`NutrientGapsView`, `NutrientSourcesView`, from `GET /statistics/gaps` and
`/statistics/sources`); the app computes no trend or gap of its own.

Dragging in the diary: on iOS 27 a SwiftUI `List` takes no drop inside it (`dropDestination` and `onInsert` on its rows are
never called), while a view outside it does. So `DiaryView` keeps the rows' places on the screen (`RowFrames`, without
redrawing) and, while a drag lasts (`onDragSessionUpdated`, iOS 27), lays `DropSlots` over the list: each row's upper half
drops before it, its lower half after it, a meal's name at its end. The `ForEach`'s own `dropDestination` stays for the
earlier iOS versions.

## NomdProtocol: generated

`NomdProtocol/Sources/NomdProtocol/Generated/*.swift` is written by `SwiftGenerator`
(`nomd-protocol/src/test/java/.../protocol/swift`) from the JSON Schemas, with the platform's schemas of the login of clients
(`AuthInfo`, `TokenResponse`, `DeviceAuthorization`, ...) and the constants of `NomdProtocol` and `AuthProtocol`. It also writes the
tests: a decode and an encode of a sample of each object schema (`Tests/.../Generated/FixtureTests.swift`). Enums get an `unknown`
case, so a value of a newer server does not fail a decode. Dates are strings, as the API sends them. A schema feature the generator
does not know is an error, not a guess. `NomdFile` is not part of the HTTP API and is left out.

```bash
mvn -Pswift process-test-classes -pl nomd-protocol     # regenerate after a schema change
mvn -Pswift test -pl nomd-protocol                     # generate, run the Java tests, then `swift test` of the package
```

The generated files are in git (an Xcode build does not run Maven). `SwiftGeneratorTest` fails when they are stale, and prints the
command. `NomdJSON.swift` and the tests `HandWrittenTests.swift` and `RoundTrip.swift` are hand-written.

## NomdClient

`NomdClient` is an `actor` with one method per route of the API (`day`, `addEntry`, `search`, `createRecipe`, `profile`, ...) and the
login:

- **Credentials** are an API key the user made, or the OAuth pair of a device login; `CredentialStore` keeps them in the **Keychain**
  on the phone (in memory in tests).
- `logIn(username:password:)` is the platform's `password` grant; `pair(offer:)` is the pairing (the QR code of the web's Settings → API
  keys → Pair a device opens `nomd://pair?server=...&offer=...` in the app, `CFBundleURLTypes` in `project.yml`).
- An access token that ends is renewed from the refresh token before a call and after a 401, with **one refresh at a time** (a second
  one would use up the refresh token the first one already replaced, which ends the login).
- `HTTPTransport` is the one place that sends a request, so tests use `FakeServer` instead of the network.
- **Redirects** (`RedirectKeeper` in `HTTP.swift`): URLSession turns a POST into a GET without its body on a 301 or 302, so a server
  address that redirects (`http://` to `https://` at a reverse proxy, a missing slash) broke the login ("Use POST"). The keeper
  follows a redirect with the same request: method, body, form and headers; the credentials go along only to the same host.
  `RedirectTests` covers it.
- The assistant calls have a longer timeout (`assistantTimeout`, 300 s).
- **Offline** (`Offline.swift`), when the app gives the client an `offlineFolder` (Application Support/offline/<server>):
  - `OfflineStore` keeps the answer of every read (`get`, by path, at most 400, the oldest dropped) and the day read last. A read the
    server does not answer (`Offline.unreachable`: no connection, a timeout) returns the kept answer; `day` puts the changes waiting
    onto it (a day never read: empty in the frame of the last one).
  - The diary's changes (`addEntry`, `changeEntry`, `eatEntry`, `removeEntry`, `changeDay`, `takeStack`, `addExercise`,
    `addBiometric`) go through `mutate`: sent at once, or, when the request surely did not reach the server
    (`Offline.undelivered`: no network, the host can't be found or connected; not a timeout, which may have arrived) or changes
    made before still wait, kept as a `PendingChange` (method, path, body, day, the food of an entry) in `outbox.json`, and
    `OfflineQueued` is thrown instead of the answer. An entry still waiting has the change's id (`pending-…`); changing, eating or
    removing it changes or drops that change.
  - `OfflineOverlay.apply` puts the changes onto a day: entries with their grams, calories and macronutrients from the food's values
    (a changed amount scales the entry's own), the totals and the budget by the same amounts, the water, note, finishing, stacks,
    exercise with its energy.
  - `sendWaiting` sends them in order before any read or change and when the app asks; a 4xx (not 401) drops the change into
    `takeRefused`, no connection or a 5xx stops until the next try. `onStatus` tells the app whether the server was reached and
    what waits; `signOut` clears the folder.
  - The app (`AppModel`) shows the status (`OfflineBanner` over the diary, `EntryRow`'s cloud for an entry waiting), treats
    `OfflineQueued` as done in `attempt`, and sends when `NWPathMonitor` sees a network, when the app becomes active, every minute
    while changes wait and with **Try again**. `OfflineTests` covers the client.

### Shopping

`ShoppingBasket.swift` is the shopping mode's queue, apart from the diary's: what was scanned, counted and photographed (`basket.json` and the photos in Application Support/basket/<server>), each call
with a key of its own, so it may be sent again until it is answered. A call that never got an answer is retried (every 30 s, when a network comes, at the start), one the server refuses is dropped and told.
`BasketLine` is a row as the phone knows it; the server's trip is merged into it. `StockReminders.swift` decides which notifications are planned from the inventory last read; `StockNotifications` in the app plans them.

`ShoppingView` shows `LiveScanner` (`Capture.swift`: `DataScannerViewController`, which also takes the photos with `capturePhoto`). A code counts once while it stays in sight. The Simulator has no scanner:
there the view has a field for the code and takes photos from the library.

The ticks of the shopping list are calls of the same queue (`tick`, `untick`), so they keep their order among the scans. The list read last is kept in `basket.json`, and `BasketStatus.list` is it with the waiting calls done to it: a
tick, a scan of a barcode in a row's `barcodes`, *Done* and *Drop*. After sending, the list and the trip are read again. `ShoppingListViews.swift` has the list, a row, the plans (`PlanRow`, `PlanView`) and `WhichInBasketView`; changes other than
ticks go straight to the server and hand their answer to `listed`.

### Receipts

`ReceiptQueue.swift` keeps a new receipt (its files and a key, in Application Support, a folder per server) until the server has it: `add`, `send` (one after another; no connection, 401, 408, 429 or a 5xx leaves it for the next
try, another 4xx keeps it as refused with the server's message), `retry`, `remove`. It takes at most 12 files and 11 MB, under the server's limit of a request. `AppModel` sends when the app becomes active and when a network comes. The
screens are in `ReceiptViews.swift`.

### Suggestions

`SuggestionViews.swift` has `EatView`, `CookView` and `ProposedChanges`, the card of the chat and the recipe assistant. `StockProposals.swift` in `NomdClient` keeps the waiting proposals (`adding`: a new one takes the place of
the one it `replaces`, as `StockProposal.replaces` on the server) and turns them into what is sent back (`input`).

`PlannerViews.swift` has the [cooking planner](language-model.md#the-cooking-planner): `PlannerView` asks for the conversation every 1.5 seconds while it is `working`, `Planner.swift` in `NomdClient` puts the tapped answers into the text that is sent.

### Cooking

`CookingViews.swift` has `RecipeAtHomeSection` (on a recipe's page), `CookedView`, `AtHomePicker` and `StandInsSection` (under the remembered texts). `CookingDraft.swift` in `NomdClient` is what the user corrects: a row per lot, the foods picked for
what is missing, which stay when the amount changes, and `input`, what is sent. A `CookedView` keeps one key, so sending again cooks once.

## Texts: String Catalogs

The app's texts are English literals in SwiftUI (`Text("...")`, `LocalizedStringKey` titles of the helpers (for example the number field's `title:`), else `String(localized: "...")`), and the translations are in **`App/Localizable.xcstrings`** and **`App/InfoPlist.xcstrings`**
(the usage descriptions of the camera and Health), in the languages of the web: German, French, Spanish, Italian, Czech, Slovak,
Japanese, Korean. The phone's language decides. What the server sends (names of nutrients, metrics, choices, foods' translated
names) is already in the user's language of the web (`UserLanguage`).

To add a text:

1. Write it as an English literal in the view.
2. Build with `SWIFT_EMIT_LOC_STRINGS=YES`, then add its key to the catalog:
   `xcrun xcstringstool sync App/Localizable.xcstrings --stringsdata <NomdApp's .stringsdata>`.
3. Add its translations to the catalog, in every language, with the same placeholders.

A text that is not in the catalog shows in English.

## Apple Health

`AppleHealth` (in `NomdApp`) reads Health and sends it to `POST /health/sync`; `HealthSyncLogic` (in `NomdClient`) is the part that
needs no HealthKit: the window, the days of it, the time stamps, the nights of sleep (the stretches of each source merged; of several
sources the one that saw the most sleep, so a watch and the phone are not added up) and which nutrients go to Health in which unit.

- **What is read**: weight, body fat, height, waist and blood pressure as measured; resting, lowest, average and highest heart rate,
  HRV, SpO2 and respiration as daily values (`HKStatisticsCollectionQueryDescriptor`); hours asleep per night; workouts with active energy.
  Whatever Garmin Connect, a watch or a scale writes to Health comes along.
- **A window, not anchors**: each sync sends everything of its window (from a week before the last sync, or from the user's "Read
  from" day the first time, to the end of today) and the server makes its rows of that origin in it the same (see [HTTP API](api.md)).
  So late data and deletions in Health follow for a week. A failed query aborts the sync, so nothing is removed because Health did not
  answer.
- **When**: when the app opens (at most every ten minutes, `syncIfDue`), when Health has new data (background delivery, hourly,
  `startObserving`), and on **Sync now** (More → Apple Health).
- **The other way**: if the user turns it on, each day's nutrition of the last two weeks is written to Health (one sample per day
  and nutrient, with a sync identifier `HealthSyncLogic.syncIdentifier`, so a newer one replaces it).
- **Access**: the first sync asks Health for reading (and writing). iOS also asks how far back the app may read, which limits the first
  sync whatever "Read from" says. A real device needs the HealthKit capability of the App ID; automatic signing adds it from
  `App/nomd.entitlements` (`com.apple.developer.healthkit`, `...background-delivery`).

## Building and running

```bash
mvn -Pswift,ios verify -pl nomd-ios -am       # from the root: Swift protocol, swift tests, the app for the Simulator
```

Needs Xcode and `brew install xcodegen`. What `nomd-ios/pom.xml` does by phase: `process-resources` runs `xcodegen generate --spec
project.yml`; `test` runs `swift test --package-path Packages/NomdClient`; `compile` runs `xcodebuild` for the Simulator, signed ad
hoc (`CODE_SIGN_IDENTITY=-`); `package` archives for a device only with `-Dios.skipArchive=false -Dios.team=<team id>`. The version is
`ios.marketingVersion` and `ios.buildNumber`.

By hand:

```bash
cd nomd-ios && xcodegen
xcodebuild -project nomd.xcodeproj -scheme nomd -destination 'platform=iOS Simulator,id=<udid>' \
    -derivedDataPath target/DerivedData CODE_SIGN_IDENTITY=- build
```

The app is `target/DerivedData/Build/Products/Debug-iphonesimulator/nomd.app`. The Simulator reaches a dev server on the Mac at
`localhost`. The app allows plain `http` to a server on the local network (`NSAppTransportSecurity` in `project.yml`), because a home
server is often one.

## TestFlight

`nomd-ios/testflight.sh` archives, signs for the App Store and uploads, with no Xcode window:

```bash
nomd-ios/testflight.sh                 # archive, export and upload
nomd-ios/testflight.sh --no-upload     # only make target/export/nomd.ipa
```

It runs `xcodegen`, then `xcodebuild archive` (Release, `generic/platform=iOS`, `-allowProvisioningUpdates`) and `-exportArchive` with
`ExportOptions.plist` (the destination `upload`; `--no-upload` writes a local copy that exports instead). Automatic signing uses the Apple
ID signed in to Xcode (Settings → Accounts); the Apple Distribution certificate is in the login keychain. Environment: `NOMD_TEAM`
(default the team `UN7458WJ4G`), `ASC_KEY_PATH`, `ASC_KEY_ID` and `ASC_ISSUER` (an App Store Connect API key instead of the Xcode
account, for CI; the team's notarization key cannot sign, it may only upload), `BUILD_NUMBER`, `MARKETING_VERSION`. The **build number
is the commit count** (`git rev-list --count HEAD`), so commit before each upload. The marketing version and the build number come from
the build settings (`MARKETING_VERSION`, `CURRENT_PROJECT_VERSION`), not from XcodeGen's default. The app record (bundle id
`io.github.enerccio.nomd`) must exist in App Store Connect before the first upload. Internal testers are App Store Connect users;
external testers need Apple's beta review, a privacy policy (HealthKit) and a demo server with a login for the reviewers.

## Tests

`swift test --package-path nomd-ios/Packages/NomdClient` (Swift Testing, `@Suite`): `NomdClientTests` (the calls and the login, on
`FakeServer`), `RedirectTests`, `HealthSyncLogicTests`, `ShoppingTests` (the basket and the reminders). `NomdProtocol`'s tests are the generated fixtures plus `HandWrittenTests` and
`RoundTrip`. `NomdApp` has no tests: it is built by the Simulator build. See [Testing](testing.md).

Not built yet: voice logging.
