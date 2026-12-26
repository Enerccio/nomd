---
label: Testing
icon: beaker
order: 680
covers:
  - nomd-server/src/test
  - nomd-server/pom.xml
  - nomd-protocol/src/test
  - nomd-ios/Packages/NomdClient/Tests
  - nomd-ios/Packages/NomdProtocol/Tests
  - nomd-android/client/src/test
  - nomd-android/app/src/test
verified: d234179
---

# Testing

```bash
cd nomd-server
mvn test -Dvaadin.skip=true                                   # every Java test of the server, without preparing the frontend
mvn clean test -Dvaadin.skip=true -Dtest=PublicAPISignatureTest
mvn test -Dtest=LocalizationTest                              # one class
mvn test -pl nomd-protocol                                    # from the root: SchemaFilesTest, SwiftGeneratorTest, KotlinGeneratorTest
swift test --package-path nomd-ios/Packages/NomdClient        # the iOS client's tests, on the Mac
mvn -Pswift test -pl nomd-protocol                            # generate the Swift package, run Java tests, then `swift test` of NomdProtocol
(cd nomd-android && ./gradlew test)                           # the Android app's protocol, client and logic, on the JVM
```

Use `clean` after anything that touches weaving (a new `@Configurable` or `@Extendable` class): see [Architecture](architecture.md).
The platform and its test-jar must be installed first (see [Building](building.md)); the platform's own tests are not run from here.

## How the server's tests run

`NomdTestBase` extends the platform's `PlatformTestBase` (in the platform's test-jar): the real Spring wiring (services, JPA, Flyway on
SQLite), users, permissions and logins (`loginAdmin()`, ...), AIs on a **mock model server** (`MockLLMServer`, scripts with
`MockLLMResponse`), and a mock request and session per test method. The context is `test-application-config.xml`, which imports the
production `application-config.xml` and adds the platform's `TestContextPostProcessor` (a fresh data folder per context, cheap password
hashes). Surefire (`nomd-server/pom.xml`):

- `forkCount` is `test.forks` (2): **each JVM has its own Spring context and its own SQLite database**, and the `@Configurable`
  aspect is one per JVM. Inside a JVM the context is shared by the test classes, so create data with unique names (`uniqueName`).
- the profile `test` (`spring.profiles.active=test`) leaves out the OSGi framework (`extensions-config.xml`);
  `nomd.test.woven=true` says the classes are woven; `nomd.test.home` is under `target/test-home`;
- `-Xmx1g` (`test.heap`), dynamic agent loading and headless AWT;
- `test.staleSaves` is `fail`: a save of an entity from a copy older than its row fails the test (`StaleSaves`); `-Dtest.staleSaves=log`
  only logs.

## The suites

| Where | What |
|---|---|
| `crud/` | one contract test per entity (`FoodCrudTest`, `DiaryEntryCrudTest`, `BiometricCrudTest`, `ExerciseCrudTest`, `BatchCrudTest`, `CookwareCrudTest`, `DiaryDayCrudTest`, `NutrientTargetCrudTest`, `SupplementStackCrudTest`, `StockPlaceCrudTest`, `StockItemCrudTest`, `ShoppingTripCrudTest`, `ReceiptCrudTest`, `StockLinkCrudTest`, `CookingCrudTest`, `PlannedRecipeCrudTest`, `ShoppingItemCrudTest`) on the platform's `ExtendableCrudContract` |
| `domain/` | the services: `FoodServiceTest`, `FoodEditTest`, `RecipeEditTest`, `FoodSearchTest`, `DiaryTest`, `DiaryEditTest`, `EnergyProfileTest`, `ExerciseLogTest`, `StatisticsTest`, `SupplementStackTest`, `DataTransferTest`, `StockTest`, `StockScanTest`, `ReceiptTest`, `StockAdvisorTest` (the model's inventory, suggestions, recipes against the stock, proposals), `CookingTest`, `ShoppingListTest` (reservations, the list and its ticks), `HealthSyncTest`, `NameTranslationTest`, `ReferenceTranslationTest`, `NutrientCatalogTest`, `AmountsTest`, the assistant (`DiaryAssistantTest`, `PhotoLogTest`) and the label and energy classes |
| `importer/` | one test per database reader, on made-up foods of the file's shape (`UsdaImportTest`, `BlsImportTest`, ...), `CompendiumReaderTest`; the opt-in real-data tests below |
| `api/` | `NomdApiTest`: the routes through the platform's dispatcher (no HTTP), each answer validated against its JSON Schema |
| `loc/` | `LocalizationTest` |
| `instruct/` | `PublicAPISignatureTest` |
| `db/` | `ReinitializeWithSqlTest` |
| `ui/` | tests of the UI without a browser (the platform's `PlatformUITestBase`, MockVaadin with Karibu testing): `DiaryChatTest`, `PhotoLogDialogTest`, `KitchenwareUITest`, `SupplementsUITest`, `StatisticsPartsTest`, `AdminPanelsTest`, and plain-logic ones (`EanTest`, `PhotoScalingTest`, `DiaryEntryRingsTest`) |

### ExtendableCrudContract

A new entity gets a `...CrudTest extends ExtendableCrudContract<Entity>`: it supplies `service()`, `newEntity()` (with at least one
extended attribute set), `assertCreated`, `modify` and `assertModified`, and inherits the tests: identity and owner on create, update,
soft and hard delete, a user cannot see another's entity, extended attributes survive a reload and an unrelated update.

### PublicAPISignatureTest

The `@PublicAPI` annotations of nomd's `@Extendable` classes match the compiled classes (the platform's `PublicAPISignatureContract`
on nomd's class folder). It fails when an annotation is missing or differs and **prints the annotation to paste**. Run it with `clean`
after you add, rename, retype or remove an instrumented method, argument, named local or field. Never edit an annotation only to
silence it. `minimumExtendableClasses()` guards against finding no classes at all.

### LocalizationTest

Every key of `NM_L` has an English text, and every other language has every key with the same placeholders as the English text. See
[User interface](ui.md).

### SchemaFilesTest, SwiftGeneratorTest and KotlinGeneratorTest (nomd-protocol)

`SchemaFilesTest`: every schema is valid JSON Schema 2020-12 with an `$id` named after its file, and `openapi.yaml` has the version of
`NomdProtocol.VERSION`. `SwiftGeneratorTest`: the generated Swift package is current (and the generator's samples validate against the
schemas); when it fails it says to run `mvn -Pswift process-test-classes -pl nomd-protocol`. It is skipped when there is no `nomd-ios`
folder. `KotlinGeneratorTest` does the same for `nomd-android/protocol` (`-Pkotlin`).

### Opt-in tests with real downloads

Not part of the normal run and never part of the repository's data:

- `FoodDatabaseRealDataTest`: `-Dnomd.fooddb.files=USDA_SR_LEGACY=<zip>,BLS=<xlsx>` (names of `FoodDatabase`), optionally
  `-Dnomd.reference.out=<folder>` to write the reference files into an application folder's `reference/`.
- `MatchCandidatesRealDataTest`: full-text candidates of real databases for a list of names, for matching outside nomd
  (`-Dnomd.match.names`, `-Dnomd.match.out`, `-Dnomd.match.databases` or `-Dnomd.match.reference`, ...; see the class comment).

## iOS

`swift test` on `NomdClient` (Swift Testing): `NomdClientTests` on `FakeServer` (no network), `RedirectTests`, `HealthSyncLogicTests`.
`NomdProtocol`'s tests: generated fixtures (`Generated/FixtureTests.swift`) and the hand-written `HandWrittenTests` and `RoundTrip`.
`NomdApp` is iOS only and has no tests; `mvn -Pswift,ios verify -pl nomd-ios -am` builds it for the Simulator. See [iOS app](ios-app.md).

## Android

`./gradlew test` in `nomd-android`: the generated fixtures, the client on a `FakeServer`, the app's own logic and its texts. See
[Android app](android-app.md#tests).

## Rules

- Test data is made up. Never copy anything from `private/` (the user's diary, weight, products, lab results) into a test or a fixture.
- A test that needs a real model is not written: use the mock model server.
- A change of behaviour comes with its test; a bug fix with a test that fails without it.
