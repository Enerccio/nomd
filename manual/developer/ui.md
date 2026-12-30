---
label: User interface
icon: browser
order: 710
covers:
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui
  - nomd-server/src/main/java/com/github/enerccio/nomd/loc
  - nomd-server/src/main/frontend/styles
  - nomd-server/src/test/java/com/github/enerccio/nomd/ui
  - nomd-server/src/test/java/com/github/enerccio/nomd/loc
verified: d234179
---

# User interface

The UI is Vaadin Flow (25.2) on the server: Java components, no separate frontend. `Main` is the route `/` (`@Route("/")`, extends the
platform's `LoginCheckRoute`, `@Extendable`); `AppShellConfig` sets the shell: `@Push`, `@PWA`, the Lumo stylesheet, the dark colour
scheme as the default (the platform's `ThemeSwitch` changes it per user), the body size and `shared-styles.css`. `NomdJobsView` is
the route `/jobs`. The desktop on the web is the only desktop client; the phone apps are native.

A Vaadin class is created with `new` and annotated `@Configurable` so that its `@Autowired` fields are injected by the weaving
(see [Architecture](architecture.md)). Most of them are also `@Extendable` with `@PublicAPI` annotations.

## Desktop and phone

After login `Main` reads the width of the browser (`ExtendedClientDetails`): under `UIUtils.PHONE_MAX_WIDTH_PX` (768 px) it builds
`PhoneWorkspace`, else `DesktopWorkspace`.

- `DesktopWorkspace`: a vertical tab sheet (the platform's `HTabSheet`) on the left with Dashboard, Diary, the food sections,
  Supplements, Kitchenware, Inventory (`InventoryPart`, its dialogs in `ui.workspace.inventory`), Bloodwork, Statistics, Sharing (`SharingPart`, with the number of offers waiting as a badge), then Settings, Models, Resources, Trash; Admin (for administrators), the language selector,
  the theme switch, Change password and Logout under it.
- `PhoneWorkspace`: the parts are reached from a drawer, the active part fills the screen. It has the diary, `PhoneSettingsPart`,
  `PhoneAIPart`, `ResourcesPart` and `PhoneTrashPart`: nomd's web on a phone is a small version; the native apps are the phone
  clients.

Each tab is a part, a `WorkspaceComponent` (`create`, `refresh`, `onTabSwitched`, `onTabClosed`). The list of parts is in
[Architecture](architecture.md). A new section is a part class, a tab in `DesktopWorkspace.create`, an `NM_L` label, and a
`@PublicAPI` annotation for the changed method (run `PublicAPISignatureTest`).

### Back and Forward

`Workspace` is a `PageHistory.View` of the platform (its manual, *User interface → Back and Forward*); `Main` starts the history. An
address is `view` (the id a tab is registered with in `tabIds`) and the parameters of the part, `WorkspaceComponent.location()`, which
`show(Map)` reads again:

| Part | Parameters |
|---|---|
| `DiaryPart` | `day` (ISO), none for today |
| `FoodsPart` | `food` (the food's uuid, `source:id` of a database's food that is not stored, `new` for one not saved), and for each section beside it the section's id with its food or `list` |
| `UserPart`, `StatisticsPart`, `AdminPart` | `tab`, by `PartTabs`: a new tab needs its id in the list, at its place |

The start of the workspace has no parameters. A part that moves inside itself calls `PageHistory.changed(OPEN)`. `leave` keeps the page
on unsaved settings (the navigation lock) and asks for a changed food (`FoodItemView.leave`). Foods are read with `findVisible`, the
administration only opens for who has its button. Dialogs are steps by themselves.

### Foods: three sections in one dock

`FoodsPart` holds Recipes, Custom foods and the Food database as one `TabDock` (the platform's), a `FoodSection` each, each shown by
a `FoodListView`. Picking a section in the navigation shows it alone; the others are minimized and keep what they show (a half-edited
recipe). While one is on screen the others have a **+** in the navigation that opens them beside it. The dock's own bar of minimized
tabs is hidden (`setMinimizedBarVisible(false)`).

A food opens in place of its list (`FoodItemView`): name, category, barcodes (`BarcodeView`, `Ean`), portions (`PortionTable`; for a supplement a
Units column and the field *Weight of one unit*, from which a portion of units gets its grams), two
rings (`MacroRings`, built on `RingChart`), the nutrition label (`NutritionLabel`; the template is the user's, `LabelTemplates`), the
fields (`LabelEntry`; on a European label the carbohydrates are shown and typed without fiber, `Carbs`), hints from `NutritionCheck`, a note and the other nutrients (`NutrientDetails`). A recipe adds
`RecipeIngredients`, a tree table whose rows can be opened into the ingredients' own ingredients, and, for a saved recipe
of the user's, `RecipeStorage` (store it, its container, place, made-on day and keep-for days saved at once, what is left,
weighing it, Thrown away; `StorageGaugeDialog` gauges the days with the language model). The header's checkbox Eaten up goes
through `BatchService.setEatenUp`, and the storage follows it. The values of a recipe are read
only and computed as it is edited (`FoodService.computeValues`). Saving goes through `FoodEditService`; before it the user is told
how many diary entries change. Leaving with unsaved changes asks.

### The diary

`DiaryPart` (in `ui.workspace.diary` and `parts`): `DiaryTable` (a `TreeGrid`: biometrics, exercise, the user's groups, Other,
supplements; a group of foods is a `Kind.BUNDLE` row in its meal with its entries under it, moved as one; drag and drop,
multiselect, a context menu), `DiaryCalendar`, `DiaryInfoPanel` (eaten, burned, budget, bars, summary,
the AI evaluation, rings), `DiaryChat`, and the dialogs `DiaryEntryDialog` (it hides recipes past their use-by day unless **Show expired recipes** is ticked, shows a stored
recipe's storage, and logs it by **Weigh what is left** through `BatchService.logRemaining`), `ExerciseDialog`, `BiometricDialog`, `PhotoLogDialog`, `NutrientSourcesDialog` (where a nutrient of the selection comes from,
food by food and down the recipes, opened by a double click on one of the other nutrients). A
finished day refuses user changes (`DiaryEntryService.DayCompletedException`); changes by the system (a food's new values, an import)
still reach it. The Dashboard shows `DiaryInfoPanel` in its compact form. Statistics uses `LineChart` over the platform's `ChartJs`
and `StatisticsService`, computed when the tab is opened. Its first box is `WeightTrendCard`: the tiles of
`StatisticsService.trend` (`domain.energy.WeightTrend`: the trend, the change per week, the daily energy from the trend beside
`EnergyProfileService`'s), the weigh-ins as dots (`LineChart.addPoints`) with the trend line (`addFine`) in the user's weight
unit, and a grid of the weeks; its range only filters what the analysis of the whole history computed. The tab **Nutrients** is
`NutrientGapsPanel`: `StatisticsService.gaps` (the averages of the finished days against the targets' minimums, the macronutrients
without one against `MacroTargets`' warning below, and for each
gap the foods of the last 90 days by what their usual amount gives times the square root of the days eaten) and
`StatisticsService.sources` (a nutrient's amounts by food).

The diary and the dashboard show what the user changes elsewhere (the phone app, the HTTP API, the MCP server, another tab) while
they are on the page. The entities they show (`DiaryEntry`, `DiaryDay`, `Biometric`, `Exercise`, `NutrientTarget`,
`SupplementStack`, `Food`, `UserSetting`) have the entity listener `domain.live.UserDataChanges`: after the commit it tells the
owner's listeners once per transaction, never on a rollback, and not the page whose request made the change (its `UI`).
`ui.DataChangesOnPage` (added on attach, removed on detach) reloads the part through `ui.access` and a push, at most once in 400 ms
after a burst of changes. A new part that shows the user's data listens the same way; a new entity it shows gets the listener.

## Styling

CSS classes, not inline styles. `nomd-server/src/main/frontend/styles/shared-styles.css` imports the platform's styles
(`../generated/jar-resources/styles/platform-styles.css`, which Vaadin copies from the platform's JAR) and then has nomd's rules, built
on Lumo variables (`--lumo-space-m`, ...). **Every rule gets a constant of the same name in `ui/NomdCssStyles`**
(`FOOD_DATABASE = "food-database"`), and the Java code uses the constant. The platform's `CssStyles` has its own.

## Client-side JavaScript

Goes through the platform's `JavascriptLibrary` (`copyToClipboard`, `scrollToBottomAfterLayout`, `keepClickInside`, ...), never
`executeJs` from a UI class. A new function belongs in `JavascriptLibrary`, in the platform.

## Localization

Two layers: the platform's keys are `L` (texts in `LocalizationBundle*`), nomd's are `NM_L` (`loc/NM_L.java`, texts in
`NomdLocalizationBundle*`). A UI class has `@Autowired private Localization loc` and shows a text with
`loc.getValue(NM_L.LABEL_NEW_PIECE)` (`.formatted(...)` for placeholders). `NomdLocalizationImpl` names nomd's entities
(`putDomainObject`). The languages are English (the source), German, French, Spanish, Italian, Czech, Slovak, Japanese and Korean
(`NomdLocalizationBundleEN`, `DE`, `FR`, `ES`, `IT`, `CZ`, `SK`, `JP`, `KO`), registered on the `localization` bean in
`container-config.xml`. The others were translated by a language model with the platform's own translations as the glossary.

To add a text:

1. **Reuse an `L` key with the same English text first.**
2. Else add the key to `NM_L`, **at the end of its group**: the groups are the prefixes `LABEL_`, `ENUM_`, `ERROR_`, `MSG_` and
   `DESC_` (the description of a prompt variable), each group in the enum and in every bundle in the same order.
3. Add its English text to `NomdLocalizationBundleEN` and its translation to every other `NomdLocalizationBundle*`, with the same
   placeholders (`%s`, `%d`, ...).
4. A key no code uses is removed.

`LocalizationTest` fails when a language lacks a key or has other placeholders than the English text. The names of foods and
activities that an administrator translates are a different mechanism (see [Food databases](food-databases.md)); `UserLanguage`
gives the user's language for them, also in the API.

The iOS app has its own texts (String Catalogs), see [iOS app](ios-app.md).

## Tests of the UI

`ui/...` tests use the platform's `PlatformUITestBase` (MockVaadin with Karibu testing, no browser): `loginAdmin()`, then build a
part or a dialog and find components. `AdminPanelsTest` checks that the platform's panels find their services in nomd's context.
Plain logic is tested without the UI (`EanTest`, `PhotoScalingTest`, `DiaryEntryRingsTest`). A visual change is checked by running
the application (see [Building](building.md)). See [Testing](testing.md).
