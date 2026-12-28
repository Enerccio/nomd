---
label: Food databases
icon: database
order: 750
covers:
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/importer
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/reference
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/exercise
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/collections/FoodDatabase.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/collections/FoodSources.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/FoodDatabaseImportService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/FoodDatabaseImportServiceImpl.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/FoodDatabaseSyncService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/FoodDatabaseSyncServiceImpl.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/OffPhotoService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/OffPhotoServiceImpl.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/components/food/OffPhotos.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/NameTranslationService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/NameTranslationServiceImpl.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/FoodService.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/importer
verified: d234179
---

# Food databases

nomd ships no food data. An administrator uploads a download of each database (Admin → Food databases, the panel
`FoodDatabasePanel`), and nomd reads it into a **reference file**. Whether a database's licence allows the server's use of it is the
administrator's matter, not nomd's; the page says so. The licences and sizes of the sources are in `DESIGN.md`.

## The reference store

`ReferenceStore` keeps one **read-only SQLite file per source**, `<data folder>/reference/<source>.sqlite` (a source's code
names the file: `[a-z0-9][a-z0-9_-]{0,63}`). A file has:

- one wide table: source id, name, brand, aliases, category, link, portions (JSON), barcodes, and **a column per nutrient of the
  catalog**, per 100 g;
- an FTS5 index (`food_fts`) of the name and the rest, where diacritics do not matter and the name weighs more (`bm25(food_fts, 10.0, 1.0)`);
- an index of the barcodes;
- `photo` and `label_photo`: where the product's photos are (Open Food Facts only, see [below](#the-photos-of-open-food-facts));
- optionally a `translation` table (food, language, name) with its own FTS5 index.

A `Writer` (`ReferenceStore.create(source)`) builds a new file next to the old one (`.building`) and swaps it in on `commit()`, so
a source is replaced as a whole and removed by deleting its file (`delete`). Reads use one read-only connection per file, used by one
thread at a time. A search ranks in the index first and reads wide rows only for the best matches, so a common word in a
3.5-million-food file stays fast. Ranks of different files are not exactly comparable, so a search mixes the sources only roughly.

Why reference files and not tables of the main database: the reference data is most of the size (the branded databases are
gigabytes), and none of it belongs in the backups, exports or migrations of the users' data.

## The cache of foods in use

The main database (`nomd.sqlite`) holds the users' own foods, recipes, diary and settings, and a **cache of the reference foods in
use**. `FoodService.cache(food)` copies a reference food in as a **shared food** (no owner; its source, source id, brand,
barcodes) the first time it is logged, used in a recipe, duplicated, or referred to by an imported data file. So everything the
diary and the recipes point at is in the main database, and a day's totals stay one SQL sum.

- `FoodService.search`, `findByBarcode`, `findSharedCandidates` and `findOwnCandidates` ask the user's own foods (the main database's
  index) and the reference files, merged by rank. A reference food that is not cached yet comes back as a **transient food**: no
  id, read only, its values read from its file. In the API its id is `source:sourceId` (`ApiViews.foodId`).
- Re-importing a source **refreshes the cached copies** (`FoodService.updateCached`, `findCached`): name, category, portions and
  values, so the diary entries and recipes that use them follow the new release. A cached food that the new release no longer has
  stays as it is.

## Importing

`FoodDatabase` (enum in `domain.collections`) is the fixed list of supported databases; each has its source code (`FoodSources`), a
`Format`, the download page and its texts:

| `FoodDatabase` | Source code | File |
|---|---|---|
| `USDA_FOUNDATION`, `USDA_SR_LEGACY`, `USDA_FNDDS`, `USDA_BRANDED` | `usda-foundation`, `usda-sr-legacy`, `usda-fndds`, `usda-branded` | FoodData Central JSON (the ZIP or the JSON inside it) |
| `BLS` | `bls` | the Bundeslebensmittelschlüssel 4.0 XLSX |
| `NUTRIDATABAZE` | `nutridatabaze` | NutriDatabáze.cz CSV export |
| `CNF` | `cnf` | the Canadian Nutrient File 2015, a ZIP of CSV tables |
| `SWISS` | `swiss` | the Swiss database's XLSX |
| `SWEDISH` | `swedish` | the Swedish Food Agency's whole-database XLSX |
| `JAPAN` | `mext` | the Japanese standard tables' main table, XLSX |
| `CIQUAL` | `ciqual` | Ciqual's ZIP of XML tables |
| `COFID` | `cofid` | CoFID's XLSX |
| `FINELI` | `fineli` | Fineli's ZIP of CSV tables |
| `OPEN_FOOD_FACTS` | `off` | the CSV export (gzip or unpacked) |

`FoodDatabaseImportService.importFile(database, file, progress)` (administrators only; one import runs at a time, a second
throws `IllegalStateException`) does this:

1. **Checks the file against the chosen database.** There is no guessing which database a file is: the administrator picks the
   database. The format is told from the file's start (`FoodDatabaseImportServiceImpl`); a file of another database is refused
   with `WrongFileException` before anything is written ("it looks like ..."). USDA's three datasets share one format and are told by
   the first food's data type.
2. **Reads it** with the database's `FoodDatabaseReader` (`read(Path, Sink)`), which streams the file and passes each food to the
   `Sink` as an `ImportedFood` (source, source id, name, aliases, category, URL, portions, values per 100 g in the catalog's units,
   brand, barcodes). Readers report a nutrient the catalog lacks with `unmapped(code name)`, things to look at with `warn`, and
   left-out foods with `skipped()`. A file is large (SR Legacy's JSON is about 200 MB, Open Food Facts' CSV 1.5 GB), so nothing is
   held whole.
3. **Writes** the foods into a new reference file through a `ReferenceStore.Writer`, then swaps it in, and refreshes the cached foods
   of that source. The result (`Result`: foods, refreshed, skipped, warnings) is shown on the page, with the nutrients the catalog
   lacks by number and how many foods have them.

A value is per 100 g as the source gives it, mapped by the nutrient number to the catalog's number and converted to the catalog's
unit. A row without an amount is **unknown, not zero**. Where a food lacks a nutrient, another quantity of the same thing may
stand in, and only then (for example energy from the Atwater factors for Foundation Foods); nothing is computed from other
nutrients. The details of each reader are in its class comment and in `DESIGN.md`.

### The scheduled update of Open Food Facts

`FoodDatabaseSyncService` downloads and imports Open Food Facts on an administrator's schedule (Admin → Food databases, the
Open Food Facts card). Its settings are in `NomdAppSettings` (`offSyncEnabled`, off at first; `offSyncSchedule`, a cron
expression read by the platform's `CronSchedule`, `0 2 * * 1` when unset; the last run, its outcome and detail; the
`Last-Modified` of the export imported last). The implementation follows the platform's scheduled backups: a single-thread
`ThreadPoolTaskScheduler` started on `ContextRefreshedEvent` and restarted when the schedule is saved, and a time missed while
the server was down runs five minutes after the start.

An update asks for `FoodDatabaseSyncService.EXPORT_URL` with `If-Modified-Since` (only when the `off` reference file exists and has the photos' columns),
so a 304 ends it as `UNCHANGED`. Otherwise the export goes into a temporary file of the reference folder and is imported with
`FoodDatabaseImportService.importScheduled`: `importFile` without the administrator's check, for the scheduler's thread, which
has no user, and refused within a user's session. `startNow(progress)` runs one on the same thread for **Update now** and
reports the bytes downloaded and the foods read. `FoodDatabaseSyncTest` runs it against a local HTTP server.

### The photos of Open Food Facts

The import keeps only where a product's photos are: `OpenFoodFactsReader` takes the folder, name and revision out of the export's
`image_url` and `image_nutrition_url` (`301/762/042/2003/front_en.879`), and `ReferenceStore.photos` gives them. A path names its
revision, so its content never changes. A file written without the columns has no photos until the next import.

- `OffPhotoService.find(food)`: the photos of a food of the source `off`, or of a food whose link (`sourceUrl`) is a product's page:
  a duplicate and a user's own version have them too. `null` when an administrator turned the photos off
  (`NomdAppSettings.offPhotosOff`).
- `OffPhotoService.load(path, size)`: the picture, from the cache or fetched from `images.openfoodfacts.org` (six at once at most, one
  request for a photo several ask for at the same time, only a JPEG is kept). One that is not there is asked for again after a day, one
  that failed after a minute.
- `OffPhotoCache`: the SQLite file `<data folder>/cache/off-photos.sqlite`, apart from the main database and its backups; it can be
  deleted at any time. Two sizes, each with its limit: `THUMBNAIL` (200 px, 500 MB) for lists, `FULL` (400 px, 2 GB) for an opened or
  picked food. Reading a photo refreshes its last use; one over the limit drops those used the longest ago.
- The pages show them with `OffPhotos` (a `DownloadHandler`: the browser asks for each picture on its own, so a fetch does not hold the
  session). The API gives them where a food has no photo of the user's: `hasPhoto` with `photoSource: "off"`, `GET /foods/{food}/photo`
  (`?size=small`: the thumbnail) and `GET /foods/{food}/label-photo` (`hasLabelPhoto`).
- They are CC BY-SA: whatever shows one large names Open Food Facts beside it.

`OffPhotoTest` runs it against a local HTTP server.

### Unknown barcodes

`OffProductService.find(barcode)` asks `world.openfoodfacts.org` for one product when no database here has a scanned code: only a product's code (never one starting with 2, a shop's own), one request
at a time for a code, a `User-Agent` that names only the program, and a code they do not have is remembered for a day (in memory). `OpenFoodFactsProduct` turns the answer into the same `ImportedFood` the import makes, so it is cached as a
shared food of the source `off`. `IOException` means they could not be asked: the scan says `unreachable` and can be looked up again. An administrator turns it off apart from the photos
(`NomdAppSettings.offLookupOff`).

### Sending a product

`OffSendService` sends a product to Open Food Facts' test server (`https://world.openfoodfacts.net`, the constant `OffSendServiceImpl.SERVER`; its gate
is the same `off`/`off` for everybody) with one account of the installation (`NomdAppSettings.offSendUser`, `offSendPassword`, encrypted):

- `barcode(food)`: the code it can be sent with, `null` when the button is not shown.
- `values(food, withoutFiber)`: the values that may go. Those are the user's own (`FoodNutrient.valueSource` empty or `label`) of a food of the source
  `custom` that is no estimate, import or web page's (`Provenance`). A European label's carbohydrates are without fiber (`Carbs.available`).
- `ask(food)`: what they have (`/api/v2/product/<code>`).
- `send(food, shipment)`: `POST /cgi/product_jqm2.pl` with the texts and values, then `/cgi/product_image_upload.pl` for each photo. The names and units
  come from `OpenFoodFactsValues`, the reverse of the import's columns. The values are taken from the food again, so a page cannot send others.
  A photo with EXIF data is not taken. `app_uuid` is a random id of the user (`UserSetting.offContributor`).

`RefusedException` means they answered and did not take it (`isLogin()`: because of the account). `OffSendDialog` is the page's part; `OffSendTest` runs both
against a local HTTP server.

### Adding a database

1. Add the source code to `FoodSources` and a constant to `FoodDatabase` (with a `Format`, the download URL and `NM_L` texts
   for its label, description and format).
2. Write the reader in `domain.importer.<name>` implementing `FoodDatabaseReader`; reuse `NutrientUnits` and `XlsxSheets`.
3. Teach the format check in `FoodDatabaseImportServiceImpl` to recognise the file, and add the format to its `readerFor`.
4. Add the texts to `NM_L` and every `NomdLocalizationBundle*` (`LocalizationTest`).
5. Write a test like `importer/CofidImportTest` on made-up foods of the file's shape.

### Real data

`FoodDatabaseRealDataTest` imports real downloads and is opt-in: `-Dnomd.fooddb.files=USDA_SR_LEGACY=<zip>,BLS=<xlsx>` (names of
`FoodDatabase`), with `-Dnomd.reference.out=<folder>` to write the reference files into an application folder's `reference/` (to
build them without uploading each file). The downloads are never part of the repository.

## Translated names

The databases' names are in their own language, mostly English. An administrator translates them (Admin → Food databases): a model
chosen for it (an AI of the administrator, kept in `NomdAppSettings.translationAiUuid`; a small, cheap one does it well) and a language,
then **Translate names** on a database's card or on the activities' card. `NameTranslationService` (`translateFoods`, `translateActivities`):

- goes a chunk (`CHUNK = 100`) at a time, numbered, with a short prompt (`TranslationPrompts`), as many requests at once as the AI's
  connections allow (at most 8); the model answers in a structured output (`TranslationPrompts.Translated`) with every number and
  its name. Only names are sent, never values. A name the model leaves out is tried again at the next run; a stopped run keeps what
  was translated;
- stores the names in the reference file's `translation` table (`ReferenceStore.saveTranslations`); a newer release of the database
  keeps the translations of foods whose source id and name did not change;
- gives the cached copies the names (`Food.translatedNames`, in the full-text index; `FoodService.refreshTranslatedNames`).

Everything shown to a user is `Food.displayName(language)`: the translation in the user's language (`UserLanguage`), else the name.
The branded databases (USDA Branded, Open Food Facts) are not translatable (`FoodDatabase.isTranslatable`).

## Exercise activities

The **Compendium of Physical Activities** (2024 Adult Compendium) is not in the repository either. An administrator uploads its PDF
(Admin → Food databases → Exercise activities); `CompendiumReader` reads the table from the PDF by the text positions (with PDFBox),
and `ActivityCatalog` keeps it as `reference/activities.json` (translations in `reference/activity-names.json`). An activity's
**family** is its description up to the first comma within its heading; its variants are the efforts the user picks from. Energy
is net, (MET − 1) × weight × hours, because the diary's budget already holds the resting energy of the whole day.

## Providers and online lookups: not built yet

`DESIGN.md` describes **food providers** as an extension point (`search`, `byBarcode`, `get`, as OSGi extensions, with a food
fetched online stored once per server as a shared food), and an on-demand lookup of unknown barcodes in Open Food Facts. There is
no provider interface and no online lookup in the code yet: `FoodSources` says a provider will use its own source code, which is why
a food's source is a string. Open Food Facts is today only a bulk import into a reference file. The plugin for kaloricketabulky.cz is
decided against (foods from label photos cover it).
