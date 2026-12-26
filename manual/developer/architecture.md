---
label: Architecture
icon: versions
order: 790
covers:
  - nomd-server/src/main/resources/META-INF/spring
  - nomd-server/src/main/webapp/config
  - nomd-server/src/main/java/com/github/enerccio/nomd/NomdConfiguration.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/NomdDatabase.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/main
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service
  - nomd-server/pom.xml
verified: d234179
---

# Architecture

nomd is one WAR. There is no separate frontend: the Vaadin Flow components live on the server and call Spring services
directly, the services use JPA repositories on SQLite, and phone apps and programs use the HTTP API on the same services.

```
 browser (Vaadin Flow) ──┐                     ┌── nomd.sqlite  (users' data, cache of used foods)
                         ├──> nomd-server ─────┼── reference/<source>.sqlite  (read-only food databases)
 phone apps, scripts ────┘    (WAR on Jetty)   ├── extensions/*.jar  (OSGi bundles)
   /api/v1 + OAuth                             └── language models over OpenAI-compatible APIs (and extensions)
```

The data folder is `~/.nomd` (`application-id=nomd`), or `-Dnomd.data`.

## The platform

nomd is an application of **llm-vaadin-commons** (`com.github.enerccio.llm.commons`, the submodule `llm-vaadin-commons`). The
platform ships the parts every such application needs, and nomd uses them instead of copying them:

| Platform part | What nomd gets |
|---|---|
| users, permissions, `AdminGuard`, login, persistent login cookies | the login page (`Main` extends `LoginCheckRoute`), administrators, `User` as a session bean |
| settings (`SettingService`, `Setting`) | `UserSetting` and `NomdAppSettings` are nomd's subclasses |
| AIs (model connections), limits, usage, GPUs, `InferenceServices`, `TemplateService` | every language-model call; the prompts are Handlebars templates |
| resources (files linked to an entity), trash, `CleanupService` | food photos, label photos, body photos; soft deletes and their purge |
| database backups, jobs, update | the Admin tabs |
| OSGi extensions (`OsgiServiceImpl`, `@Extendable`, `@PublicAPI`) | extensions and the hooks into nomd's UI classes |
| the HTTP API (`ApiDispatcher`, `ApiRoute`, API keys, OAuth, `ApiServlet`, `OAuthServlet`) | nomd's routes, logins of phones |
| localization (`Localization`, `L`) | the platform's texts; nomd adds `NM_L` |
| the generic UI (workspace, tab docks, dialogs, `ChartJs`, `JavascriptLibrary`, theme switch) | the shell and many components |

The rule from `CLAUDE.md`: do not copy platform classes into nomd; use them. A bug in a platform class is fixed in the platform.
The platform's own documentation covers these parts in depth (<https://enerccio.github.io/llm-vaadin-commons/>).

`nomd-server/pom.xml` depends on the platform (`llm-vaadin-commons.version`), on its test-jar (the test base classes), and on
`nomd-protocol`.

## Spring, with XML

Spring is wired by explicit XML, without Spring Boot. `WebappApplicationInitializer` starts an `XmlWebApplicationContext` from
`META-INF/spring/application-config.xml`, which imports:

| File | What is in it |
|---|---|
| `datasources-config.xml` | two SQLite data sources (reads, and writes with the write lock first; `ReadWriteRoutingDataSource`), Flyway (`init-method="migrate"`), the JPA `emf` over `config/persistence.xml`, the transaction manager with the qualifier `common` |
| `services-config.xml` | every repository and service: first the platform's (it ships no Spring XML), then nomd's |
| `container-config.xml` | `localization`, `configuration` (`NomdConfiguration`), `apiConfiguration`, the session beans (`sessionPoint`, `user`), `applicationInitializer` |
| `extensions-config.xml` | the OSGi framework (`OsgiServiceImpl`), only outside the Spring profile `test` |

Component scan (`com.github.enerccio`) does not pick up the service implementations, so **a new service or repository needs a
bean in `services-config.xml`**. A new entity must be added to `config/persistence.xml` and to the migration. Hibernate only
validates the schema (`hbm2ddl.auto=validate`), so an entity change without the SQL breaks the startup.

`WebappApplicationInitializer` also registers the platform's `HealthServlet`, `ApiServlet` (`/api/v1`) and `OAuthServlet`.
`NomdServlet` is the Vaadin servlet.

## UI classes are created with `new`

A Vaadin class is not a Spring bean. It is created with `new`, annotated `@Configurable`, and gets its `@Autowired` fields
through **compile-time AspectJ weaving** (`aspectj-maven-plugin` with `spring-aspects`). Plain `javac` compiles such a class but
leaves the injected fields `null`. The POM keeps `-parameters` and `preserveAllLocals` for this; run tests with `clean` after
anything that touches weaving.

## @Extendable and @PublicAPI

Extensions (OSGi bundles) can run code before and after the methods of classes marked `@Extendable`. nomd marks its UI classes
(`Main`, `DesktopWorkspace`, `PhoneWorkspace`, the parts, the dialogs and the food views). The hooks are woven into the
bytecode at build time by the platform's `BuildTimeWeaver`, called from `exec-maven-plugin` in `process-classes`, so the
packaged application needs no instrumentation agent.

Every instrumented method carries `@PublicAPI(from = "0.1.0", ...)` with its return type, arguments and named locals; `from` is
nomd's version that made it visible. `PublicAPISignatureTest` fails when an annotation is missing or differs from the compiled
class and prints the annotation to paste. When you add, rename, retype or remove an instrumented method, an argument, a named
local or a declared field, run `mvn clean test -Dtest=PublicAPISignatureTest` and update the annotation. Never edit an annotation
only to silence the test. See [Testing](testing.md) and the platform's page on extendable hooks.

## Transactions

Transactions come from Spring proxies, declared on the service **interface** methods: `@CommonTx` (read-write),
`@CommonTxReadOnly` and `@NoTx`. A call from one method of a service to another on `this` is not transactional (no proxy in
between). A service that has to do several steps atomically has an own method for the whole (`FoodEditService.save` and
`saveRecipe`, which write the food, its values, the diary entries that depend on a changed portion, and the recipes that use
it, in one transaction).

A test that saves an entity from a copy older than its row fails (`StaleSaves`): the property `test.staleSaves` in the POM is
`fail`, and `-Dtest.staleSaves=log` only logs.

## Ownership and soft deletes

Every user entity is an `ExtendableEntity` (through `OwnedEntity`): an owner (`userId`), a `uuid`, `creation` and
`modification`, `is_deleted`. Use `findAllForUser()` and `findForUser(uuid)` of the services, never raw ids from outside. A
delete is soft (the row stays, in the trash); `CleanupService` purges following `@CleanupReference` (for example
`DiaryEntry.batch` is a weak reference). A row with no owner is shared: foods of the imported databases are, and only
administrators change them (`FoodService.saveShared`).

## The workspace

After the login, `Main` (route `/`) creates a workspace for the width of the screen: `PhoneWorkspace` under
`UIUtils.PHONE_MAX_WIDTH_PX`, else `DesktopWorkspace`. Both implement `Workspace` (the platform's `BaseWorkspace`). nomd keeps
no workspace state between visits, so its autosave does nothing; where the user is stands in the address (see
[User interface](ui.md#back-and-forward)).

The desktop workspace is a vertical tab sheet. Each tab is a **part**, a class that implements `WorkspaceComponent` (`create`,
`refresh`, `onTabSwitched`, `onTabClosed`) in `ui.workspace.parts`:

| Part | What it is |
|---|---|
| `DashboardPart` | today's numbers, buttons that add to today, the weight graph, streaks |
| `DiaryPart` | the diary (see [User interface](ui.md)) |
| `FoodsPart` | recipes, custom foods and the food database in one dock (the platform's `TabDock`) |
| `SupplementsPart`, `KitchenwarePart`, `StatisticsPart` | supplement stacks, kitchenware, the graphs |
| `InventoryPart` | the food at home, what waits to be put away, the shopping trip (its dialogs in `ui.workspace.inventory`) |
| `UserPart` | the user's settings: General, Diary, Nutrient targets, Nutrition labels (`ui.workspace.parts.settings`), and the platform's API keys |
| `AIPart`, `ResourcesPart`, `TrashPart` | the platform's models, resources and trash |
| `AdminPart` | administrators: the platform's tabs plus nomd's Food databases (`parts.admin.FoodDatabasePanel`) |

`PhoneWorkspace` reaches fewer parts from a drawer: the diary, `PhoneSettingsPart`, `PhoneAIPart`, `ResourcesPart`,
`PhoneTrashPart`. `NomdJobsView` is a route of its own, `/jobs`, the live page of running jobs.

## Services, in short

- `FoodService`: foods, their values, recipes (`computeRecipe`, `computeValues`), the cache of reference foods (`cache`), search.
- `FoodEditService`: the saves that cascade (see above).
- `DiaryEntryService`, `DiaryDayService`: entries (a finished day refuses user changes with `DayCompletedException`) and days.
- `TrackingStartService`: the user's start of the tracking. The services clamp their dated reads with it and refuse
  user changes before it (`BeforeStartException`, a `DayCompletedException`); `everything(work)` reads and writes
  without it (the data file, the health sync).
- `FoodDatabaseImportService`, `NameTranslationService`: see [Food databases](food-databases.md).
- `DiaryAssistantService`: see [Language model](language-model.md).
- `EnergyProfileService` (with `EnergyCalculator`): BMR, TDEE, the daily limit and the budget.
- `StatisticsService`: sums per day in SQL over entries and food values.
- `DataTransferService`: nomd's data file; `HealthSyncService`: the phone's health store.
