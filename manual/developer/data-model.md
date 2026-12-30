---
label: Data model
icon: database
order: 760
covers:
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/model
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/collections
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/repository
  - nomd-server/src/main/resources/migration
  - nomd-server/src/main/java/migration
  - nomd-server/src/main/webapp/config/persistence.xml
  - nomd-protocol/src/main/resources/nomd-protocol/schemas/Nutrient.schema.json
verified: d234179
---

# Data model

The entities are in `domain.model.impl`, the enums and catalogs in `domain.collections`, the services in `domain.service`. The
rule that shapes everything: **real columns only where SQL must query, sort, sum or join; everything else is an
`@ExtendedAttribute`**. An extended attribute is a field marked `@ExtendedAttribute @Transient`; the platform stores all of an
entity's extended attributes as one compressed JSON document in the column `extendedContent`, and a `@Fulltextable` field also
goes into `_fulltext`. So a new attribute needs no migration. A nutrient value or a diary entry's grams are columns because a
day's totals are sums.

## Nutrient

`Nutrient` is not a table but the enum `domain.collections.Nutrient`: the catalog in display order. Each constant has a stable
**code** (`getCode()`, for example `"energy"`, `"fiber_soluble"`), a unit (`NutrientUnit`: kcal, g, mg, and so on), a parent
(`FIBER_SOLUBLE` is under `FIBER`, which is under `CARBS`), the USDA FoodData Central nutrient number where one fits (`0` where
USDA has none; `ofUsdaNumber`) and its localized name (`NM_L`). `ofCode` finds one by code.

- There are 94. They cover everything a Cronometer food shows: the 59 of its daily summary, alcohol, the single sugars, the
  other amino acids, carotenoids, tocopherols, choline, biotin, iodine, chromium, molybdenum, fluoride.
- **A code never changes.** It is stored in `food_nutrients.nutrient`, sent by the API and written into data files
  (`Nutrient.schema.json` lists them). A new nutrient is a new constant (parents come first; `NutrientCatalogTest` checks the
  codes are unique and fit the schema, and the units agree with it).
- A user's own nutrients are not in the enum: they are `OwnNutrient` entities whose codes start with `own_` (see below).
  `ApiJson.nutrients` skips such codes and `ApiJson.ownNutrients` reads them; `InputUnit.of` gives the units a nutrient may
  be shown and typed in (its stored unit first).
- Net carbs and kJ are computed. Labels give salt, but salt is stored as sodium (salt / 2.5) and shown back as salt where the
  user wants it.

## Entities

Every entity is an `ExtendableEntity`: owner (`userId`), `uuid`, `creation`, `modification`, `is_deleted`.

| Entity (table) | Columns | Extended attributes (the main ones) |
|---|---|---|
| `Food` (`foods`) | `name`, `kind`, `source`, `sourceId`, `barcodes`, `basedOn` (V5: on a user's own version of a shared food, the original's uuid; `FoodService.versionOf` / `withVersions` put it in the original's place for its user), `sharedFrom` (V9: on a copy got from another user, the uuid of their food; see [Sharing](#sharing)) | brand, category, source URL, photo, more photos (`morePhotos`, uuids; `getPhotos()` the main one first; `FoodService.addPhoto`, `removePhoto`, `photos`), density, aliases, translated names, state, provenance, notes, portions (a JSON list of `Portion`), default portion, last amount, unit name, a supplement's unit weight (`unitGrams`), and a recipe's raw weight, cooked weight, cooked-on day the recipe it was copied from and who shared it (`sharedBy`) |
| `FoodNutrient` (`food_nutrients`) | `food_id`, `nutrient` (the code), `amount` | the source of the value |
| `RecipeIngredient` (`recipe_ingredients`) | `recipe_id`, `food_id` | amount, portion, resolved grams, position |
| `DiaryEntry` (`diary_entries`) | `day`, `food_id`, `grams`, `factor`, `batch_id`, `keptValues` (V5: a supplement's values when it was logged, JSON by code, own nutrients' codes too; the day sums take them instead of the food's, `FoodService.getEntryNutrients`, `DiaryEntry.getKeptCodes`) | time, meal group, position, `planned` (not eaten yet: logged ahead or ticked; see DESIGN, Planned food), amount and portion as entered, the portion's name then, the phrase, how it was matched (`MatchMethod`), origin name and id, the supplement stack, `bundle` and `bundleName` (the user's group of foods in the meal, eaten as one dish: every entry of a group holds its key and name; see DESIGN, Groups of foods) |
| `DiaryDay` (`diary_days`) | `day`, `completed` | note, `aiNote`, `aiNoteAt`, `opinion` (the user's message to the evaluator, `DiaryDayService.setOpinion`), `holiday` (the day's limit is the TDEE, `DiaryDayService.limitOn`), `savedEnergy` (kcal moved to the next day's budget, counted only while the day is finished: `DiaryDayService.savingFor`, `budget`), skipped stacks, `skippedMeals` (JSON list of `SkippedMeal`: a group's key and whether it is only planned; read them with `DiaryDayService.findSkippedMeals`, which leaves out meals with food and turns the plans of days over or finished into skipped) |
| `NutrientTarget` (`nutrient_targets`) | `nutrient` | minimum, maximum, upper limit |
| `OwnNutrient` (`own_nutrients`, V6) | `code` (`own_` and 16 hex digits, made by `OwnNutrientService.saveOwn`, never changed) | name, unit (`NutrientUnit`: g, mg, µg, IU), minimum, maximum, upper limit; a nutrient the user tracks for themselves, its values are `food_nutrients` rows with its code on the user's own foods (`FoodService` keeps them apart from the catalog's: `getOwnValues`, `getAllValues`) |
| `Biometric` (`biometrics`) | `metric`, `measuredAt`, `value` | unit, origin, photo (a body photo is metric `body_photo` with a resource), whether the photo is private (no thumbnail) |
| `Exercise` (`exercises`) | `day`, `energy` | name, minutes, the activity code and MET, the weight used, origin, start time, position |
| `SupplementStack` (`supplement_stacks`) | name | items, days of the week, time, active from and to, whether it logs itself, position |
| `Cookware` (`cookware`) | name | empty weight, lid weight, photo; `netWeight(gross, withLid)` |
| `RecipeChat` (`recipe_chats`) | `recipeKey` (a recipe's uuid, `new`, or `plan:<uuid>` for the cooking planner) | the messages (`RecipeChat.Message`: role, text, photo count, time, the recipe sent with it); see [language model](language-model.md) |
| `FoodDescription` (`food_descriptions`) | `foodUuid` (any food the user sees, own or shared) | the text, at most 500 characters; the user's own description of the food for the language model, see [language model](language-model.md) |
| `Review` (`reviews`) | `fromDay`, `toDay`, `period` (`ReviewPeriod`: WEEK, MONTH, DAYS) | the text (Markdown), the user's question, the model's name; see [language model](language-model.md) |
| `FoodShare` (`food_shares`, V9) | the recipient, the source food's uuid, the status (`ShareStatus`: pending, accepted, declined) | owned by the sender; kind (`ShareKind`), name, message, times, and while it waits the snapshot of what is offered (`SharedFoods`, JSON); see [Sharing](#sharing) |
| `LabReport` (`lab_reports`, V8) | `day` (the day the blood was taken) | time, lab, note, `files` (uuids of the resources kept with it, linked to it: the lab's PDF as it is, photos as pictures; `LabReportService.saveReport(report, added)`, `files`, `removeFile`), the results (a JSON list of `LabResult`: marker code, the name the report printed, value or text, unit, low and high of the lab's range; `flag()` says low, normal or high). A marker is one of the catalog `LabMarker` (with its `LabCategory` and usual unit; its codes are stored, never rename one) or of the user's `OwnLabMarker` (`own_` and a random part), kept in `UserSetting.labMarkers`; `LabReportService.saveReport` makes a result naming no marker into one of the user's |
| `Batch` (`batches`) | recipe, cookware, status (`BatchStatus`: open, finished, discarded) | remaining grams (the net weight at the last weighing), cooked-on day, keep-for days, closed-on day; extended: `weighedAfter` (the highest diary entry id when it was weighed), `place` (`StoragePlace`: fridge, freezer, room), `keepForNote` (the storage assistant's reason), `onlyMarked` (never stored, only marked eaten up: deleted when the mark is taken off). A recipe has at most one open batch, its **storage** (`BatchService.storage`): new entries of the recipe get it (`DiaryEntry.batch`, set by `DiaryEntryServiceImpl.save`), and what is left is `remaining` less the grams of its entries after `weighedAfter` that are not planned (`BatchService.remaining`), so an entry changed or deleted later counts right. The use-by day is the cooked-on day plus the keep-for days; past it the batch is expired, and the diary's search hides the recipe (as one whose last batch was thrown away) |
| `StockPlace` (`stock_places`, V10) | `kind` (`StoragePlace`), `waiting` (the one *To put away*), `position` | name; see [The inventory](#the-inventory) |
| `StockItem` (`stock_items`, V10) | `food_id`, `place_id`, `trip_id`, `unit` (`StockUnit`), `status` (`StockStatus`), `barcode`, `untilDay`, `dateKind` (`StockDateKind`) | name, size of one, opened on, days it keeps opened, bought on, frozen on, price and currency, note, the staple's level, the photos (`ProductPhoto` → resource) and what was read from them (`ProductDraft`) |
| `Cooking` (`cookings`, V12) | `recipe_id`, `batch_id` (the storage it went into), `day`, `clientKey` (unique per user) | the amount and the portion, the share of the whole recipe, the grams stored, what it took of other recipes' storages (`leftovers`); see [Cooking](#cooking) |
| `PlannedRecipe` (`planned_recipes`, V13) | `recipe_id`, `cooking_id` (the cooking that fulfilled it), `day` (none: some day), `clientKey` (unique per user) | the amount and the portion, the share of the whole recipe, `shopping` (what it lacks goes on the list); see [Planned recipes](#planned-recipes-and-the-shopping-list) |
| `ShoppingItem` (`shopping_items`, V13) | `food_id`, `status` (`ShoppingItemStatus`: open, ticked, bought, dismissed), `origin` (`ShoppingItemOrigin`: hand, ran out, plan), `clientKey` (unique per user) | the words, amount, unit, size of one, not food, `own` (the user changed what a plan put there), the plans it is for, what ticked it |
| `StockMove` (`stock_moves`, V10) | `item_id`, `entry_id`, `cooking_id` (V12), `kind` (`StockMoveKind`), `amount` (signed), `day`, `clientKey` (unique per user) | |
| `ShoppingTrip` (`shopping_trips`, V10) | `status` (`TripStatus`: open, done) | shop, when it was done |
| `Receipt` (`receipts`, V11) | `trip_id`, `status` (`ReceiptStatus`: waiting, running, failed, draft, done), `day`, `clientKey` (unique per user) | shop, time, total, discount, currency, the lines (`ReceiptLine`, JSON), what the model said, the error, the files (resources) |
| `StockLink` (`stock_links`, V11) | `food_id`, `kind` (`StockLinkKind`), `shop` and `text` (normalized) | the text as printed, the size of one package; see [Receipts](#receipts) |
| `Webhook` (`webhooks`, the platform's) | name, `enabled`, `secret` (encrypted, `EncryptedStringConverter`) | URL, events (codes of `WebhookEvent`), `hours` (the hour of `targets.short` and `diary.nothing_logged` the user set, by code), the day each scheduled event was last sent for |
| `WebhookDelivery` (`webhook_deliveries`, the platform's) | `webhook_id`, `eventId`, `type`, `status` (`WebhookDeliveryStatus`), `attempts`, `nextAttempt` (epoch ms) | the body as signed, the last status code, error and attempt time; see [HTTP API](api.md#webhooks) |

`UserSetting` (per user) and `NomdAppSettings` (per installation, one row; the AI that translates names and the language it
was last translated into) are `Setting` subclasses with extended attributes only. The user's diary groups (`MealGroup`), the
energy and nutrient warnings (`NutrientWarning`), the body and the daily energy choices, the nutrition label templates and the
four prompts of the language model are in `UserSetting`. `NomdAppSettings` needs `@DiscriminatorValue("NomdAppSettings")`: the
discriminator must be the simple class name.

### The inventory

A `StockItem` is a **lot**: food bought together, with one date, in one place. How much of it there is, is not stored: it is the **sum of its moves**
(`StockMove`), without the moves of a deleted diary entry or [cooking](#cooking). So changing, deleting and restoring an entry corrects the stock by itself, and two devices
add up in any order. `StockService.Lot` is a lot with what is left, never below zero. Only throwing the rest away closes a lot; *used up* follows from the sum.
`ranOut` empties every lot of a food with `CORRECTED` moves that share a key (`StockMove.ranOut`), so they are not waste and `undoRanOut` takes them back together; a staple gets the level `OUT`.
`usedUp` lists the foods with nothing left, the latest lot of each. `tookLast` says which of the entries just logged took the last of their food: the API answers `lastOne` on such an entry, the web shows `StockNotices.last`.

`StockService.follow(entry, eatenNow)` is called by `DiaryEntryServiceImpl` for every entry saved, so each way of logging (web, API, MCP, copying, groups, the phones'
queue) takes from the stock alike: from the opened lot first, then by date, then by the day bought, and only from lots bought by the entry's day. Planned entries, recipes, entries of an import and
those with `notFromStock` take nothing. The moves are owned by the entry (cleanup removes them with it). Opening a package splits it off as a lot of its own.

The waiting place and the first places are made when the inventory is first used (`StockPlaceService.places`). One trip is open at a time; its lots are in the stock once `ShoppingTripService.finish`
is called. `StockScanService` looks barcodes up (the user's own answers, the databases, `OffProductService`), counts scans (a scan's `clientKey` makes it safe to send again) and has photos read in the
background (`resume` goes on after a restart). `ShopCode` knows the shops' own codes. `StockTransferService` is the inventory in the data file.

Tests: `StockTest` (the ledger, the order of taking, entries changed, deleted and restored, ownership, the data file), `StockScanTest`, the CRUD tests of the four entities, `InventoryUITest`, `NomdApiTest`.

### Receipts

`ReceiptReadingService.add` stores the files and queues the receipt; one worker (a virtual thread) per user reads them one after another and `resume` goes on after a restart. The reading
(`DiaryAssistantService.readReceipt`, see [language model](language-model.md)) leaves a **draft**: `ReceiptLine`s with their kind (`ReceiptLineKind`), amount, price, food and where the food comes from (`ReceiptMatch`: scanned
before remembered before proposed; chosen is the user's own).

`ReceiptService.plan` compares a draft with what was bought that day (scanned or added by hand) each time it is shown, and nothing of it is stored: a `ReceiptEffect` per line, what was scanned and is not on the receipt, the
difference between the lines' sum and the total, and the receipt it repeats (the same day and total, a shop and a time that do not contradict). A package whose size differs by more than a quarter (`SAME_SIZE`) from the scanned
one is other goods, unless they are the same goods packed otherwise (`packed`: six cans scanned as one package). `confirm` does what the plan says: prices and weights onto the scanned lots, new lots in *To put away* bought on the receipt's day (never in the
future), an open trip finished, the texts remembered as `StockLink`s. It refuses a repeated receipt unless told `again`.

A `StockLink` is found by the shop and the text in their normalized form (case, accents and spacing do not count). A lot without a food that is identified later teaches its link too. A price is per package, per 100 g or per
piece, by the lot's `unit`.

`StockLinkKind.STANDS_FOR` is a food at home that stands for another food of a recipe: `StockLinkService.standFor` keeps one (its `text` is the uuid of the recipe's food) and `standIns` reads them; `StockAdvisorService.cookable` and
`CookingService.plan` use them. `replaceFood` moves both ends of a link; the data file has both kinds.

### Recipes against the stock

`StockAdvisorService.cookable` compares the user's recipes with the lots that are not past their use by: each ingredient is there, partly or missing (95 % counts as enough), matched by the food, its versions and its stand-ins, never by the name.
Water is left out; a recipe in a recipe counts as its stored batch when there is one, else as its ingredients. The order is the share of ingredients and of weight at home, with a bonus for food that ends soon.
A missing ingredient names the lots without a food whose name fits (`maybe`): making one of them the food is a change of the lot, not a link.
`missing(shares, day)` adds up what several recipes, each with its share, lack.

### Cooking

`CookingService.plan(recipe, share, day)` says what so much of a recipe takes: per ingredient the needed and the available amount, the lots to take from (the food's own first, then its stand-ins; the opened one, then by date), what is
lacking, what is past its use by and the names that may be it. A rest of a lot under a gram, at most a tenth of it, is taken with it. It writes nothing. `share` turns an amount of a portion into the share of the whole recipe. `cook(recipe, request)` makes a `Cooking` with its moves (`StockMoveKind.COOKED`,
and `OPENED` where it opens a package), as the plan says or as the request's takes do. A key used before returns the first cooking. With *store* the recipe's weight goes into its `Batch`: one that is open grows, an expired one is closed
as thrown away first.

`undo` deletes the cooking (soft): its moves then count no more, and a batch is `remaining` without it. Nothing is written back, so nothing can be written back wrong. The key stays used. A recipe in a recipe is taken from its open batch
(`Cooking.leftovers`), else by its ingredients. Logging the cooked recipe follows its batch only, so nothing is counted twice.

Tests: `CookingTest` (what is taken and from where, shares, shortages, undo, nested recipes, a repeated key, stand-ins, ownership), `CookingCrudTest`, `CookedDialogTest`, `DataTransferTest`, `NomdApiTest`.

### Planned recipes and the shopping list

A `PlannedRecipe` is open while no cooking that counts is linked, so undoing the cooking opens it again. It is no diary entry and counts nothing there. `RecipePlanService` plans, moves, cancels and cooks one (`cooked`: the plan's
amount, today). A cooking made elsewhere fulfils the plan of its day, else one up to 7 days over, else one without a day.

**What is reserved is computed, never stored** (`RecipePlanService.held`, `reservations`, `missing`): the open plans whose day is not over take from the stock one after another, by day, those without a day last, each only what the earlier ones leave; planned diary
entries of the next 60 days do so before the cooking of their day. What a plan does not get is what it lacks. Reservations are told (`StockItem.reserved`, `RecipeMatch.reserved`), nothing is refused because of them.

`ShoppingListService.follow` makes the list agree with the plans at each reading and each scan. What the plans lack is added up per food (stand-ins and versions count as the food), rounded to whole packages of the size known from the
stock (95 % of an amount is enough), else grams, and one `PLAN` row per food carries it. The user's rows of the food cover their amount first and are never changed. A `PLAN` row the user changes becomes `own` and is theirs; one they remove is
`DISMISSED` for those plans. `BOUGHT` rows are kept (the latest 200) to know the words again.

**Ticks** are safe to repeat and to come in any order. `tick` has a key; a repeated key changes nothing; an untick names the tick it takes back (`of`), so one that arrives first voids it. A tick for a row that is gone uses the food or words
the phone sent. A tick by hand makes a lot in the trip's basket (after *Done*: in *To put away*). `StockScanService` ticks the row whose food, version or stand-in was scanned. `ShoppingTripService.finish` turns ticked rows into bought ones,
dropping the trip opens them, and `ReceiptService.confirm` takes off what the receipt has.

Tests: `ShoppingListTest` (reservations, following the plans, packages, ticks, repeated and out of order, ownership, the data file), `PlannedRecipeCrudTest`, `ShoppingItemCrudTest`, `ShoppingListUITest`, `NomdApiTest`.

Tests: `ReceiptTest` (matching, completing without doubling, the repeated receipt, remembered texts, ownership, the data file), `ReceiptCrudTest`, `StockLinkCrudTest`, `ReceiptDialogsTest`, `NomdApiTest`.

### Sharing

`FoodShareService` offers a food, recipe or diary entries to another user. The offer keeps a snapshot (`SharedFoods`) made when it is
sent, so the recipient never reads the sender's rows, and an answered offer drops it. `look` plans what accepting does and `accept`
does the same plan: each food of the snapshot is matched to one the recipient has (`Food.sharedFrom`, a column: the uuid of the food a
copy was made of; then source and id, barcode, or name, brand and alike macronutrients) or copied. Recipes are matched by the link
only. `sharedFrom` is a weak link: nothing follows it but the next offer, and the source may be gone. A food offered to the same
person again uses the same row (`isUpdate`), and `accept(share, true)` puts the snapshot onto the recipient's copy. Own nutrients are
left out.

### Food

- `kind` is `FOOD`, `RECIPE` or `SUPPLEMENT` (`FoodKind`).
- `source` is a string, not an enum: `FoodSources` has the codes nomd itself makes (`custom`, `recipe`, `cronometer`, the
  reference databases such as `usda-sr-legacy`, `bls`, `off`).
- A food with an owner is the user's own. **A food without an owner is shared** (the cache of the imported databases): every user
  sees it, only administrators change it (`FoodService.saveShared`).
- **Values are per 100 g**, or per unit for a supplement (a tablet, a softgel). A missing `food_nutrients` row is *unknown*, never
  zero. Replacing the values deletes the old rows for good; deleting a food keeps them, so old diary entries still count.
- A `Portion` is `(key, name, grams, servings, units)`. A recipe's portion "by count" has `servings` (the dish divided into so many) and
  its grams follow the final weight (`forFinalWeight`). A supplement's portion of units (`Portion.ofUnits`) has `units`, the
  units it is: `Amounts` multiplies the amount by `unitCount()`, and its grams follow the unit's weight (`forUnitGrams`, applied
  by `Food.getPortions`, which also reads a supplement's `servings` written by older phone apps as units). A supplement's
  portion with grams and no units is one unit of that weight. The **default portion** is a portion's key, `@grams`, or none, meaning
  the user's default (`UserSetting.portionsFirst`).
- A recipe's values are computed: `FoodService.computeRecipe` stores the values per 100 g of the cooked weight (the raw weight when
  it was not weighed; the difference is water) as the recipe's own `FoodNutrient` rows, so a recipe is logged like any food.
  A recipe cannot contain itself, not even through another recipe.

### Diary entries and the factor

`DiaryEntry.factor` is what the food's values are multiplied by: grams / 100 for a food or a recipe, a number of units for a
supplement. A day's totals are therefore one query, `SUM(n.amount * e.factor)` over the entries and the foods' nutrient rows
(`StatisticsService`). `Amounts` turns an amount as entered (2 of the portion "1 large", 150 g, 1 tablet) into grams and a factor.

A stack taken is ordinary diary entries carrying the stack's id and the match method `STACK`, with no meal group, so totals and
statistics count them.

### Days are ISO strings

A day is an ISO string (`2026-11-30`) in `day` columns (`DayKeys.of`, `DayKeys.parse`): SQLite has no date type and the string
sorts and compares as a date. The day of an entry is the user's day, whose boundary (default 04:00) is a setting; it is not the
calendar day of the entry's time. Exception: a biometric's day is the calendar day, since a watch stamps its daily values at
midnight. Applying the day boundary to logging is not built yet.

## The schema: migrations

The Flyway migrations are in `nomd-server/src/main/resources/migration`: `V1__initial.sql` has the platform's tables first (copied
from the platform's test migration), then nomd's after the line `-- === nomd ===`; the later ones add to it. Hibernate only validates. **A migration that
was applied anywhere is never edited** (its checksum stops the server). When you change an entity:

1. add the entity to `config/persistence.xml` if it is new;
2. write a new `V<n>__<what>.sql` (a table is `create table x (...)` plus `x_SEQ` with `INSERT INTO x_SEQ (next_val) VALUES (1)`, and the
   indexes the queries need);
3. run the CRUD test of the entity (see [Testing](testing.md)).

A change of extended attributes that must rewrite stored data is a Java migration in the package `migration`
(`nomd-server/src/main/java/migration`, found in the same `classpath:migration`): the extended content is JSON, gzipped when long
(`ExtendableEntity.plain` / `compress`). `V7__webhook_hours` moves the old hours of the webhooks into the platform's `hours`.

`NomdDatabase` names the migration folder and the core tables (`foods`, `diary_entries`, plus the platform's) that the start, a
restore and the backup before a migration check.

Full-text search: `foods_fts` is an FTS5 virtual table over `foods` (`name`, `_fulltext`) kept by three triggers, with
`unicode61 remove_diacritics 2`, so a search for "sunka" finds "šunka". `FoodTextQuery` builds the match expression; a word
matches at the start of a word of the name, brand, aliases or translated names.

## Not in the main database

The reference food databases are not in `nomd.sqlite`: each is a read-only SQLite file of its own, and only the foods in use are
copied in as shared foods. See [Food databases](food-databases.md). nomd's data file (the user's foods, recipes, diary,
biometrics, exercise and targets as JSON) is described in [HTTP API](api.md). Not built yet: lab results, household sharing
of batches, aliases learned from use.
