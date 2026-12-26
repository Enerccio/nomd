---
label: Project structure
icon: file-directory
order: 770
covers:
  - pom.xml
  - nomd-server/src/main/java
  - nomd-server/src/main/resources
  - nomd-server/src/main/webapp
  - nomd-server/src/main/frontend/styles
  - nomd-server/src/test
  - nomd-protocol/src
  - nomd-ios/project.yml
verified: d234179
---

# Project structure

```
nomd/
├── pom.xml                       nomd-parent: the version and the modules
├── CLAUDE.md, DESIGN.md          rules of work, the design
├── verification.md               who wrote and who verified each commit
├── Dockerfile, docker-compose*.yml, docker-entrypoint.sh, rebuild.sh, rebuild.bat
├── install-extensions.sh         builds extensions into ~/.nomd/extensions
├── llm-vaadin-commons/           submodule: the platform (and its protocol/ module)
├── llm-vaadin-commons-extensions/  submodule: the platform's extensions
├── nomd-protocol/                JSON Schemas, openapi.yaml, SwiftGenerator, KotlinGenerator
├── nomd-server/                  the application (WAR)
├── nomd-ios/                     the iOS app
├── nomd-android/                 the Android app
├── manual/                       this manual (Retype)
├── screenshots/                  the scripted environment of the user guide's pictures
├── tools/                        check_dev_docs.py, retype_build.sh, update-watcher/
└── private/                      the user's own data: gitignored, never committed, never copied into code
```

`private/` is the one thing to remember: the repository is public, so personal data (Cronometer exports, the user's foods,
diary, weight, lab results) never goes into code, tests, fixtures or documentation. Examples are made up.

## nomd-protocol

```
nomd-protocol/src/main/resources/nomd-protocol/
    openapi.yaml                  the routes of the api package (the source of truth)
    schemas/*.schema.json         73 JSON Schemas (JSON Schema 2020-12), one per message, plus NomdFile
nomd-protocol/src/main/java/.../protocol/NomdProtocol.java      the constants (VERSION, API, PAIR_SCHEME, RESOURCE_ROOT)
nomd-protocol/src/test/java/.../protocol/SchemaFilesTest.java   every schema is valid and named after its file
nomd-protocol/src/test/java/.../protocol/swift/                 SwiftGenerator and SwiftGeneratorTest
nomd-protocol/src/test/java/.../protocol/kotlin/                KotlinGenerator and KotlinGeneratorTest
```

See [HTTP API](api.md).

## nomd-server

Packages under `com.github.enerccio.nomd` (`nomd-server/src/main/java/...`):

| Package | What is in it |
|---|---|
| (root) | `NomdConfiguration` (the platform's `Configuration` plus two development aids), `NomdDatabase` (the Flyway location and the core tables that the startup checks) |
| `api` | the HTTP API: `NomdApi` registers the areas `DiaryApi`, `FoodsApi`, `SupplementsApi`, `ProfileApi`, `AssistantApi`, `InventoryApi`, `ShoppingApi`, `ReceiptsApi`, `HealthApi`; `Routes` is the small DSL they are written in; `ApiViews`, `ApiJson`, `Photos` are helpers |
| `domain.model` | value classes that are not entities: `Portion`, `MealGroup`, `NutrientWarning`, `DayKeys`, `Amounts`, `DiaryOrder`, `JsonLists`, `ImageAttachment` |
| `domain.model.impl` | the entities: `Food`, `FoodNutrient`, `RecipeIngredient`, `Cookware`, `Batch`, `SupplementStack`, `DiaryEntry`, `DiaryDay`, `NutrientTarget`, `Biometric`, `Exercise`, `StockPlace`, `StockItem`, `StockMove`, `ShoppingTrip`, `Receipt`, `StockLink`, `Cooking`, `PlannedRecipe`, `ShoppingItem` |
| `domain.model.impl.settings` | `UserSetting` (per user) and `NomdAppSettings` (per installation), both extended attributes only |
| `domain.collections` | enums and catalogs: `Nutrient` (the catalog), `NutrientUnit`, `FoodKind`, `FoodState`, `Provenance`, `MatchMethod`, `BatchStatus`, `FoodDatabase`, `FoodSources`, `Sex`, `ActivityLevel`, `BmrFormula`, `WeightUnit`, `HeightUnit` |
| `domain.repository`, `.impl` | one repository interface and one `Jpa...Repository` per entity; `FoodTextQuery` builds the full-text search |
| `domain.service`, `.impl` | the services (below) |
| `domain.reference` | `ReferenceStore`: the read-only SQLite file of each reference food database |
| `domain.importer` (+ one package per database) | `FoodDatabaseReader`, `ImportedFood`, the readers `UsdaReader`, `BlsReader`, `NutriDatabazeReader`, `CnfReader`, `SwissReader`, `SwedishReader`, `JapanReader`, `CiqualReader`, `CofidReader`, `FineliReader`, `OpenFoodFactsReader` |
| `domain.exercise` | `ActivityCatalog`, `CompendiumReader`, `Activity`: the Compendium of Physical Activities |
| `domain.energy` | `EnergyCalculator`: BMR equations and the daily energy |
| `domain.label` | nutrition label templates (`LabelTemplates`, `LabelTemplate`, `LabelRow`, `LabelStyle`), `NutritionCheck`, the hints under a label, and `Carbs`: a European label's carbohydrates (without fiber) against nomd's total |
| `domain.assistant` | the language-model side: the prompts (`DiaryPrompts`, `TranslationPrompts`), the template variables (`DiaryTemplateData`), the tool interfaces (`DiaryTools`, `LabelTools`, `PhotoTools`, `RecipeTools`, `CookwareTools`, `ReceiptTools`, `InventoryTools`, `InventoryChangeTools`, `MealTools`, `CookTools`) |
| `domain.transfer` | `NomdFile`: the records of nomd's data file |
| `loc` | `NM_L` (the keys), `NomdLocalizationBundle*` (EN, DE, FR, ES, IT, CZ, SK, JP, KO), `NomdLocalizationImpl`, `UserLanguage` |
| `ui` | `NomdCssStyles` |
| `ui.main` | `Main` (the route `/`), `NomdJobsView` (`/jobs`), `AppShellConfig`, `NomdServlet`, `WebappApplicationInitializer` |
| `ui.workspace` | `Workspace`, `DesktopWorkspace`, `WorkspaceComponent`; `parts/` (the sections), `parts/settings`, `parts/admin`, `diary/`, `foods/`, `inventory/`, `phone/` |
| `ui.components` | `food/` (label, rings, portions, barcode, ingredients), `stats/` (line chart, ranges), and small fields |

The services in `domain.service` (interface) and `domain.service.impl` (`...Impl`): `FoodService`, `FoodEditService`,
`FoodDatabaseImportService`, `NameTranslationService`, `DiaryEntryService`, `DiaryDayService`, `DiaryAssistantService`,
`BiometricService`, `ExerciseService`, `NutrientTargetService`, `SupplementStackService`, `CookwareService`, `BatchService`,
`StockService`, `StockPlaceService`, `StockScanService`, `ShoppingTripService`, `OffProductService`, `StockTransferService`,
`ReceiptService`, `ReceiptReadingService`, `StockLinkService`, `StockAdvisorService`, `CookingService`, `RecipePlanService`, `ShoppingListService`,
`EnergyProfileService`, `StatisticsService`, `DataTransferService`, `HealthSyncService`.

Resources (`nomd-server/src/main/resources`):

| Path | What |
|---|---|
| `migration/V<n>__*.sql` | the Flyway migrations: V1 has the platform's tables first, then nomd's; every later change is one of its own |
| `META-INF/spring/*.xml` | the Spring wiring: `application-config.xml` (imports the others), `datasources-config.xml`, `services-config.xml`, `container-config.xml`, `extensions-config.xml` |
| `META-INF/build-info/build-info.properties` | the application's name and id (`application-id=nomd`), the manual's address, the version |
| `logback.xml` | development logging (DEBUG); `src/main/resources-release/logback.xml` (INFO) replaces it in the WAR, so no diary content is logged in production |

Other folders: `src/main/webapp/config/` (`persistence.xml`, `configuration.properties`), `src/main/frontend/styles/shared-styles.css`
(the CSS), `src/desktop/` (the desktop launcher and scripts, never in the WAR), `src/test/`.

`src/main/frontend/generated`, `src/main/bundles`, `package.json`, `package-lock.json`, `node_modules` and the Vite files in
`nomd-server` are produced by Vaadin and are gitignored.

### Tests

`src/test/java/.../` has `api` (`NomdApiTest`), `crud` (one contract test per entity), `db`, `domain` (the services),
`importer` (one test per database reader), `instruct` (`PublicAPISignatureTest`), `loc` (`LocalizationTest`), `test`
(`NomdTestBase`) and `ui` (tests of the UI without a browser). See [Testing](testing.md).

## nomd-ios

```
nomd-ios/
    project.yml                   the XcodeGen spec (nomd.xcodeproj is generated, not in git)
    App/                          the app shell: NomdAppMain.swift, Info.plist (generated), the String Catalogs, the entitlements
    Packages/NomdProtocol/        generated from the schemas: never edited
    Packages/NomdClient/          the HTTP client and the login, with tests
    Packages/NomdApp/             the screens (iOS only)
    pom.xml                       the Maven module that calls xcodegen, swift and xcodebuild
    testflight.sh, ExportOptions.plist
```

See [iOS app](ios-app.md).

## nomd-android

```
nomd-android/
    settings.gradle.kts, gradle/libs.versions.toml, gradlew
    protocol/                     generated from the schemas: never edited
    client/                       the HTTP client, offline work, the health sync's logic (plain JVM), with tests
    app/                          the Compose app: core (session, drafts), ui (screens), android (Keystore, Health Connect)
    pom.xml                       the Maven module that calls Gradle
```

See [Android app](android-app.md).
