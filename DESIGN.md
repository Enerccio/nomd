# nomd — design notes

The state of the discussion about nomd as of 2026-11-30: what it is meant to be, what is decided, what the Cronometer
data looks like, and what is still open.

Status: the Maven skeleton exists (`nomd-protocol`, `nomd-server` on llm-vaadin-commons, ported from LingoLLM): it
boots to the login and a workspace with a placeholder Diary part. The data model is built (entities, schema,
services, tests; see [Data model](#data-model)); there is no UI, import or API for it yet. Personal data
used during development (Cronometer exports, foods and recipes read from Cronometer) lives in `private/`, never in
git.

## What nomd is

A self-hosted nutrition tracker in the spirit of Cronometer: a food diary with full micronutrients, targets, recipes
and custom foods. It differs in three ways:

- **It is yours.** Self-hosted, free, the data in your own database, with an HTTP API (Cronometer has none) and an MCP
  server, so any program or agent can log food and read the diary.
- **Logging is language, not search.** "Two eggs and a slice of rye bread with butter" becomes diary entries after
  one confirmation; a photo of a nutrition label becomes a custom food.
- **It brings its history along.** The import of years of Cronometer data is a first-class feature, and the
  Cronometer numbers are the yardstick nomd's own numbers are checked against.

The name is *nom* + *daemon*: it runs in the background and eats what you tell it.

## Principles

1. **The language model never invents a nutrient value.** It maps words and pictures to foods of the database and to
   amounts; the numbers come from the database. The two exceptions are stated where they happen and shown as such:
   transcribing a label photo (it reads numbers, it does not guess them) and estimating grams ("a handful of almonds"),
   which is always shown as an editable amount.
2. **Every value has a source.** A nutrient value knows where it came from (USDA, Open Food Facts, a label, the user,
   the Cronometer import, derived from a recipe). A missing value is *unknown*, never zero.
3. **Everything the model proposes is confirmed or corrected by the user**, and corrections are remembered: the next
   "rye bread" resolves to the food the user picked last time without asking the model.
4. **Desktop is the web.** The Vaadin UI is the only desktop client. Native apps exist only for phones, where logging
   happens.

## Architecture

```
┌──────────────────────────────────────────────┐
│ nomd-server (Java, llm-vaadin-commons)       │
│ • Vaadin web UI (desktop, also mobile web)   │
│ • food database: USDA FDC, Open Food Facts,  │
│   custom foods, recipes                      │
│ • diary, targets, biometrics, exercise       │
│ • LLM: parsing, matching, label OCR          │
│ • /api/v1 (platform ApiServlet + ApiRoutes)  │
│ • MCP endpoint over the same routes          │
└───────────────▲──────────────────────────────┘
                │ HTTPS, bearer key (platform API keys)
     ┌──────────┴───────────┬───────────────────────┐
┌────┴─────────┐   ┌────────┴──────┐   ┌────────────┴─────────┐
│ nomd-ios     │   │ nomd-android  │   │ agents (MCP), scripts│
│ SwiftUI      │   │ Compose       │   │                      │
└──────────────┘   └───────────────┘   └──────────────────────┘
```

Modules, following Joi and LingoLLM:

- **`llm-vaadin-commons`, `llm-vaadin-commons-extensions`**: git submodules, the platform (users, permissions, AIs and
  inference, settings, resources, backups, extensions, localization, the HTTP API with keys). nomd uses them and never
  copies platform classes.
- **`nomd-protocol`**: the public API as JSON Schemas plus `openapi.yaml`, the single source of truth. The Swift and
  Kotlin clients are generated from it (as `joi-protocol` does with `SwiftGenerator` / `KotlinGenerator`).
- **`nomd-server`**: the application. Java 25, Vaadin Flow, Spring XML, Hibernate + SQLite + Flyway, one WAR, Docker
  or desktop launcher. Data in `~/.nomd` (`application-id=nomd`).
- **`nomd-ios`, `nomd-android`**: phone apps, in the reactor only with their profiles, like Joi's.

### API and MCP

The platform's `/api/v1` already gives bearer keys per user, scopes, and `ApiRoute` beans for the application's
calls. nomd's calls are routes: search foods, get a food, log entries, read a day (entries and totals), targets,
custom foods, recipes, biometrics. The MCP server is a thin layer that exposes the same operations as tools, so the
API and MCP cannot drift apart. Both are described in `nomd-protocol`.

## Food database

Foods are normalised to **per 100 g** (or per 100 ml for liquids with a density), plus a table of portions
("1 large egg = 50 g", "1 cup cooked = 158 g"). European labels always give values per 100 g and the package
weight, so a packaged product is per 100 g plus a portion "1 piece" (or "1 package") of the package weight; how it is
*logged* is the food's default unit (below).

### Sources

Generic foods with full micronutrients (imported in bulk, shared by all users of a server):

| Source | Country | Size | License | Notes |
|---|---|---|---|---|
| USDA FDC Foundation, SR Legacy | US | ~8 000 | public domain | the backbone: the most complete nutrients (amino acids, fatty acids, carotenoids) |
| USDA FNDDS | US | ~5 000 | public domain | dishes "as eaten"; American recipes |
| Fineli | Finland | ~4 000 | CC BY 4.0 | probably the best European source, clean download |
| CIQUAL | France | ~3 000 | open licence (Etalab) | European cheeses, charcuterie, pastries |
| CoFID (McCance & Widdowson) | UK | ~3 000 | Open Government Licence | |
| NEVO | Netherlands | ~2 000 | free, registration and licence | |
| Frida | Denmark | ~1 000 | free | very detailed per food |
| BLS | Germany | ~7 000 | historically paid; check the current version | |
| NutriDatabáze.cz | Czech Republic | smaller | check whether an app may use it | Czech foods and dishes |
| CNF | Canada | ~5 000 | open licence | close to USDA in style |

Branded products and the user's own:

| Source | What it gives | License | Used for |
|---|---|---|---|
| Open Food Facts | barcodes, branded products, label nutrients only | ODbL | branded products, filtered to the chosen countries; unknown barcodes fetched on demand |
| kaloricketabulky.cz (plugin) | ~1.1 M Czech/Slovak foods and products, label-level nutrients | site terms, see below | local products the others lack, looked up on demand |
| Custom foods | user's own, usually from a label | — | everything local the others lack |
| Recipes | sums of ingredients | — | home cooking, batch cooking |

USDA's Branded dataset is left out: it is huge and American, and Open Food Facts and the providers below cover
European supermarkets. Not available: NCCDB and CRDB (Cronometer's, licensed), EuroFIR's aggregated access (paid),
the Polish IŻŻ tables (a book). Foods that came from Cronometer's databases are matched to the open sources; the import
keeps the Cronometer values it can recover as a reference (see below). The licenses in the table are as remembered
on 2026-11-30 and must be checked before a source is imported.

**US versus European data.** Raw foods (a tomato, an egg, chicken breast) are nearly the same everywhere, so the
source matters in three places only:

1. **Fortification.** US flour, rice, cereals and milk are often enriched (iron, B vitamins, folic acid, vitamin D);
   European ones usually are not (hence Cronometer's "Unenriched" in names). Matching Czech bread to an enriched US
   bread overstates iron and folate. The matcher prefers unenriched and European entries when both exist.
2. **Regional and processed foods** (Czech bread, tvaroh, hladká mouka, Eidam, cured meats, dumplings) have no good
   USDA equivalent; CIQUAL, Fineli, NutriDatabáze or kaloricketabulky are closer.
3. **Dishes.** FNDDS's "lasagna" is an American lasagna; the user's own recipes win.

Every source maps into the same nutrient catalog, and every value keeps its source.

### Food providers (extension point)

A source is a **food provider**: `search(query, context)`, `byBarcode(code)` and `get(id)`, returning foods with
nutrients per 100 g, portions, brand, barcodes and the source's id and URL. The bulk-imported databases are providers
over the local tables; Open Food Facts and kaloricketabulky are providers that ask a website. Providers are OSGi
extensions (like the AI providers in `llm-vaadin-commons-extensions`), so a source can be installed, updated or left
out without touching nomd.

The matcher and language logging ask every installed provider and rank the candidates: the user's aliases and own
foods first, then local databases, then online providers. A food picked from an online provider is **copied into the
user's foods** with its source and URL, so each product is fetched once; later uses are local.

Online providers are asked only when nothing local fits, which means a food the user has never logged: a user action,
a few times a day at most, so speed does not matter and the load on the site is that of a person using it. Rules: one
search per lookup and one detail page for the food picked, cache every answer, fail quietly when the site changes or is
down, and never import in bulk. (Bulk work is exactly what hit HTTP 429 when Cronometer's web app was read at about
two requests a second.)

### kaloricketabulky.cz (plugin)

The largest Czech and Slovak food database (Dine4fit, a.s.): about 1.1 million foods and products at
`https://www.kaloricketabulky.cz/tabulka-potravin`, mostly entered by users from labels. It probably already has most
of what a Czech user ends up typing into Cronometer by hand, label by label, as custom foods. That work is
what this plugin (with label photos for what it lacks) is meant to remove: a new Czech product becomes a scan or a
search and one confirmation.

- **Pages:** a food is `/potraviny/{slug}` (`/potraviny/banan`), the list pages are `/tabulka-potravin?page=N`,
  categories `/{category}/{subcategory}`. The nutrient values per 100 g are in the server-rendered HTML; some parts
  (serving weights, brand) are filled in by JavaScript, so the plugin may need the JSON the page itself loads. How the
  search is sent (form or API call) is still to be found out in a browser.
- **What a food has:** energy (kcal, kJ), protein, carbohydrates, sugars, fat, saturated, trans, mono- and
  polyunsaturated fat, cholesterol, fiber, salt, calcium, sodium, water, phenylalanine; portions ("kus") whose grams are
  computed by the page. The barcode is not shown on a food's page, but **the search box finds products by barcode**:
  searching for an EAN finds the product. So the plugin implements
  `byBarcode` with the same search as `search`, and the phone apps' scanner can fall back to it when Open Food Facts
  does not know a code. Values found there can be checked against a label the user typed in earlier: a cross-check
  of the site's user-entered data.
- **Quality:** user-entered, so typos and duplicates. The language model helps pick the plausible entry among
  duplicates (values against the label, the brand, the name). For generic foods it ranks below the curated databases.
- **Uses:** looking up a local product while logging; filling the gaps of imported custom foods that have only macros
  (fiber, salt, saturated fat), each value marked with its source.
- **Terms:** the site's general terms (`/smluvni-podminky`) say nothing explicit about automated access or reuse of
  the food data; §13 gives a personal, non-commercial licence to the application and forbids copying and derivative
  works of the application. On-demand lookups for one's own diary are a different thing from copying the database,
  so the plugin only ever does the former, and it stays a separate plugin the user chooses to install. The terms are
  read again before the plugin is built.

**Search** uses SQLite FTS5 over names, brands and aliases. If that is not good enough for fuzzy matching, embeddings
are stored as blobs and compared in memory (tens of thousands of foods, fast enough). Aliases grow from use: every
confirmed match of a phrase to a food is remembered.

**Nutrients**: the catalog covers at least the 61 columns of Cronometer's daily summary (energy, macros, fiber
types, sugars, fatty acids including omega-3/6 split, amino acids, vitamins, minerals, caffeine, oxalate, phytate,
water), keyed by a stable code with the USDA nutrient number where one exists.

## Data model

Built in `nomd-server` (`domain.model.impl`, `domain.collections`, services in `domain.service`). Real columns only
where SQL must query, sort or sum; everything else is an `@ExtendedAttribute`. Every entity is an `ExtendableEntity`
(owner, uuid, soft delete).

- **Nutrient** is not a table but the enum `Nutrient`: the catalog in display order, each with a stable code (stored
  and sent by the API, `Nutrient.schema.json`), unit, parent (Fiber → Soluble/Insoluble), USDA number and its
  localized name. 94 nutrients: everything a Cronometer food shows (the 59 of its daily summary, alcohol, the single
  sugars, the other amino acids, carotenoids, tocopherols, choline, biotin, iodine, chromium, molybdenum, fluoride...);
  net carbs and kJ are computed, salt from labels is stored as sodium (salt / 2.5). A new nutrient is a new constant; a
  code never changes.
- **Food**: name, kind (food, recipe, supplement), source and source id, barcodes (columns); brand, category, source
  URL, density, aliases, state (as sold / as prepared), provenance, notes, portions, default portion, last amount
  (extended). A food with an owner is the user's own; a food without one is **shared** (imported databases), seen by
  every user and changed by administrators only (`FoodService.saveShared`). The evidence behind the values (label
  photo, the manufacturer's email, a page) is resources linked to the food.
- **FoodNutrient**: food, nutrient code, amount per 100 g (per unit for a supplement), the source of the value. A
  missing row is unknown, not zero. Replacing values deletes the old rows for good; deleting a food keeps them, so
  old diary entries still count.
- **Portion** (JSON list on the food): key, name, grams (none for a supplement's unit). The **default portion** is a
  key or none (grams): grams-first, a portion only when the user picks one ("1 piece" for a gas-station baguette).
  US portions are kept for conversion but never become the default by themselves. The last amount logged is
  remembered separately as a suggestion (own foods only, for now).
- **As sold / as prepared**: a food states which state its values describe. A product known only "as prepared" (a
  pudding powder cooked with milk and sugar) can be logged as prepared, or modelled as a recipe (powder + milk +
  sugar), from which the powder's own values follow by subtracting the milk and sugar; the language model proposes the
  preparation from the package text, the user confirms it.
- **Recipe**: a Food of kind recipe with **RecipeIngredient**s (recipe, food; amount, portion, resolved grams,
  position), the raw weight (computed), the cooked weight, servings, cooked-on day and the recipe it was copied from.
  `FoodService.computeRecipe` stores the values per 100 g of the cooked weight (the raw one when not weighed) as the
  recipe's own FoodNutrient rows, so a recipe is logged like any food. See [Recipes by weight](#recipes-by-weight).
- **Supplement**: a Food of kind supplement whose values are per unit (tablet, softgel, capsule, scoop).
- **DiaryEntry**: day, food, grams, factor (columns); time, meal group, amount and portion as entered, the portion's
  name then, the phrase, how it was matched, the batch it came from. `factor` is what the food's values are
  multiplied by (grams / 100, or units), so a day's totals are one `SUM(n.amount * e.factor)`.
- **DiaryDay**: day and completed (columns), note. **NutrientTarget**: nutrient; minimum, maximum, upper limit
  (defaults from the DRIs come later). **Biometric**: metric, time, value (columns), unit, origin. **Exercise**: day,
  energy (columns), name, minutes.
- **Cookware**: name, empty weight, lid weight, photo; `netWeight(gross, withLid)`. **Batch**: recipe, cookware,
  status (open, finished, discarded), remaining grams, cooked-on day, keep-for days, closed-on day.
- **Days** are ISO strings (`2026-11-30`) in the database; the user's **day boundary** (default 04:00) and meal groups
  are in the user's settings.

Not built yet: supplement stacks, lab results, household sharing of batches, aliases learned from use.

## Recipes by weight

Why weight matters: a recipe on kaloricketabulky has no weight, only servings, which is
useless for batch cooking. A pot of risotto is not eaten in five equal servings; it is eaten as 412 g today and 380 g
on Thursday. So in nomd a recipe is **weight-based** by default:

- The ingredients give the total nutrients and the **raw weight** (the sum of their grams).
- The user weighs the finished dish: the **cooked weight**. Cooking changes it (water boils off, rice and pasta
  absorb it), so the nutrients per gram are the totals divided by the cooked weight, never by the raw one. Without a
  cooked weight the raw weight is used, and the recipe shows that it was not weighed.
- **Cookware**: the weight on the scale includes the pot; see [Cookware and the weighing calculator](#cookware-and-the-weighing-calculator).
- A portion is logged in grams of the cooked dish; servings ("1 full recipe", "1/5") remain as optional portions
  derived from the cooked weight.
- Recipes are dated batches (named, for example, "Risotto 261115"), so "the same as last time" copies a recipe into a
  new batch to adjust and weigh again, without changing the old diary.
- The Cronometer import keeps both modes it finds: weight-based recipes (with their total weight) and
  serving-based ones.

### Cookware and the weighing calculator

Food is weighed in whatever it was cooked or stored in, so nomd keeps an **inventory of the user's cookware**: pots,
pans, baking trays, lunch boxes, bowls.

- **A piece**: name, photo, empty weight, and optionally the lid's weight separately (a lid is on or off the scale).
  Weighing an empty piece once is enough; the weight can be corrected when it was wrong.
- **The calculator** (web and phone): pick the piece by its photo, enter what the scale shows with the piece on it,
  tick "with lid" when it is, and get the net weight of the food. What to do with it:
  - **Set as cooked weight** of a recipe batch (the batch just cooked in that pot).
  - **Log a portion by difference**: weigh the pot, take a portion, weigh again; the difference is logged as grams of
    the batch. Serving straight from the pot needs no plate on the scale.
  - **Log what is in it**: the whole net weight (a lunch box packed for work).
- **Where each batch is**: a batch remembers which piece it is in now and its last net weight, so moving leftovers
  from the pot to a box is one step ("moved to the blue box": weigh the box), and the batch always shows how much is
  left. A batch can also be split into several boxes.
- The phone app puts the calculator one tap from the diary, because it is used standing in the kitchen with a spoon
  in one hand. Picking the piece by photo is faster than by name; later a vision model could recognise the piece in a
  camera picture.

## Logging with the language model

The model roles are the platform's AIs. One text model is enough to start; a vision model is needed for labels and
photos.

1. **Text and voice**: the phrase is split into items with amounts (structured output). Each item is first looked up in
   the user's aliases, then in FTS; the model picks among the candidates or says none fits. The user sees the
   proposed entries with their grams and confirms, swaps, or edits.
2. **Label photo**: a vision model transcribes the nutrition table into a custom food (per 100 g, serving size,
   barcode if visible). The user checks the numbers against the photo, which is kept as a resource.
3. **Recipe import**: text or a URL becomes ingredients matched like (1), with servings and weights.
4. **Plate photo** (later): a draft only, never logged without confirmation; portion estimates from photos are poor.
5. **Questions about the history**: the model calls the same operations as the API ("why am I low on magnesium",
   "what did I eat on the days I slept badly") over the diary, the totals and the biometrics.

## Cronometer import

What Cronometer's "Export Data" gives, and what has to be read from its web app:

| File | Contents |
|---|---|
| `servings.csv` | the diary: Day, Time, Group, Food Name, Amount ("126.48 g", "1.00 Serving", "1.00 full recipe"), Category. No nutrients, no food ids: foods are known by name only. |
| `dailysummary.csv` | Cronometer's computed totals of 61 nutrients per day **and per meal group** (Breakfast, Lunch, Dinner, Snacks, Uncategorized, Total), with the day's `Completed` flag. |
| `exercises.csv` | exercise entries (often from Garmin), minutes and energy. |
| `biometrics.csv` | biometrics; with a Garmin linked, millions of rows (heart rate samples, respiration, SpO₂, HRV, sleep, recovery, weight). |
| custom foods (JSON, read from the web app) | name, notes, serving sizes in grams, every nutrient with a value, and which serving the values refer to. Not in the export. |
| recipes (JSON, read from the web app) | ingredients (name, source database, amount, unit, kcal, grams), serving setup, notes, and the full nutrient totals. Not in the export. |

What such data says about the design (from a real account of several years):

- **About half the diary can be local food**: custom foods, recipes and branded products have an empty `Category`.
  Local names often carry their English meaning in brackets ("Segedin [Meat with cream and sauerkraut]"), which helps
  matching; batch recipes carry a numeric suffix, usually a date.
- **The other half are Cronometer's generic foods**, named USDA-style ("Rice, White, Short-Grain, Cooked,
  Unenriched"), many from NCCDB.
- **Units are messy.** Mostly grams, a large share of "Serving", then well over a hundred other unit strings ("tbl",
  "softgel", "large", "can - each 12 fl oz", "medium - 7\" to 7 7/8\" long"). Portions must be first-class.
- **Supplements matter**: they are logged daily, often bundled into a recipe as a workaround.
- **A few staples dominate**, so matching the most frequent ~50 names carefully covers most of a diary.

### Import pipeline

1. Import the custom foods and recipes from the JSON files as nomd foods and recipes (exact names, so diary entries
   resolve to them directly). The nutrient values are kept as given, source `cronometer`. **Built**
   (`CronometerImportService`, the upload in the Diary part): values are scaled to 100 g from what the page showed
   (a serving's weight, or 1 g); a recipe's share shown is its shown energy over its ingredients' kcal, so its values
   are the whole recipe over its total weight (cooked, or raw). Custom ingredients link to the imported foods and
   recipes by name; ingredients from Cronometer's databases become placeholder foods (`cronometer-nccdb`...) with the
   energy their recipe line implies, until step 2 matches them. Importing again updates. Most custom foods have a single
   serving that is the whole package; it becomes the portion "1 package", and the import proposes
   it as the default unit for foods the diary logs mostly as "1 Serving".
2. Resolve recipe ingredients and generic diary foods to USDA (or Open Food Facts) foods: aliases, FTS, then the model
   choosing among candidates, as in logging. The recipe ingredient lines give Cronometer's kcal for a known gram
   amount of each generic food, which is a check on every match.
3. Resolve the units of each diary entry to grams through the matched food's portions; unresolved ones are listed.
4. **Validate against `dailysummary.csv`.** Recompute every meal of every day and compare with Cronometer's totals per
   nutrient. Meals that differ point at a few foods; the worst foods by total error are fixed first. The completed days
   are the reference set. The outcome is a number per nutrient ("energy within 2 % on 95 % of meals") rather than a
   feeling.
5. Biometrics are stored as daily aggregates (resting and average heart rate, HRV, sleep, weight); the raw heart-rate
   series is optional.

## Phone apps

iOS (SwiftUI) and Android (Compose), on the generated clients, paired with the server like Joi's apps. Phones only.

- Barcode scanner (native camera), label photo, voice logging.
- Quick re-log: favourites, "same as yesterday", recent items per meal group.
- Offline queue, synced when the server is reachable.
- HealthKit / Health Connect: weight, sleep, HRV, activity read from the phone (Garmin already syncs there), which
  replaces what Cronometer received from Garmin, with no Garmin API needed.

### Garmin, through the iPhone

Biometrics and exercise in Cronometer often come from Garmin (heart rate, respiration, SpO₂, HRV, sleep, recovery,
weight from the scale, daily activity, workouts). nomd gets them **through the iPhone app and
HealthKit**, not from Garmin:

- **Garmin Connect writes to Apple Health**, and the nomd app reads HealthKit: weight, steps, active and resting
  energy, heart rate and resting heart rate, sleep, workouts, and whatever else Garmin shares there (HRV and SpO₂
  coverage to be checked on the phone). The app syncs in the background and on opening, sends new samples to the server
  as biometrics and exercises, and remembers what it sent (HealthKit anchors).
- **Why not Garmin directly**: Garmin's Health API (what Cronometer uses) is for approved business partners;
  unofficial clients of Garmin Connect log in with the user's password and break when Garmin changes things. HealthKit
  is official, local and already filled.
- **The other way**: the app can write the day's nutrition to HealthKit (dietary energy, macros, some micronutrients)
  for other apps. Whether Garmin Connect reads nutrition from Apple Health is to be checked; if not, Garmin's calorie
  balance stays without the intake.
- **Raw versus daily**: HealthKit gives heart rate as samples (a Cronometer export of a few years has millions of them). The server
  stores daily aggregates by default and the raw series only if the user asks (an open decision).
- **Energy expenditure** from Garmin (active + resting) gives the energy balance of a day. With the weight trend and
  the intake it also allows an estimate of the user's real expenditure over weeks, independent of the watch's
  estimate, to set the energy target.

## More features

### Supplements

Logging supplements as a recipe ("Daily Supplements") is a workaround. In nomd a **supplement stack** is first-class:
a named set of supplements with doses (per tablet, softgel, capsule, scoop) and a schedule (every day, mornings,
training days), logged with one tap or automatically as planned, with the day showing what was planned and not taken.
**Upper limits**: the targets carry the tolerable upper intake levels, and the day warns when food and supplements
together pass one (vitamin A, D, B6, zinc, iron, iodine, selenium are the usual ones once both count).

### Batches: where, how much, how old

A batch knows when it was cooked, which piece of cookware it is in and how much is left (see
[Cookware](#cookware-and-the-weighing-calculator)), so the kitchen view lists what is in the fridge: "Risotto, blue box,
640 g, 4 days old". Each batch gets a keep-for (default per kind of dish, editable) and a warning before it runs out;
finishing or throwing away a batch closes it (thrown away is recorded, not logged as eaten).

### Nutrient gaps from the user's own food

When a nutrient is low over a week, nomd suggests the foods and recipes **the user already eats** that would close the
gap, ranked by the nutrient per usual portion and how often the user eats them ("magnesium: your usual 40 g of oats
adds 55 mg"), rather than a generic list. The same ranking answers "what in my diary gives me the most sodium".

### Weight trend and energy target

Daily weigh-ins are noisy (water, salt, time of day). nomd shows a **smoothed trend** (an exponentially weighted moving
average) next to the readings, and uses the trend, not the last reading, for: the rate of change per week, the
**adaptive energy estimate** (intake minus the change of stored energy implied by the trend, over the last weeks of
completed days), and targets set per kilogram (protein per kg of goal or current weight, as the user chooses). Histories
are long (years), so the trend view needs ranges from a month to all of it.

### Completed days and the day boundary

- A day can be marked **completed**, as in Cronometer (the import keeps the flag). Analysis, the energy estimate and the
  nutrient gaps use completed days only; an incomplete day is shown as such, not as a day of fasting.
- **Day boundary**: the day starts at a time the user sets (default 04:00), so a snack at 01:30 belongs to the evening
  before.

### Buying: receipts in, foods out

Czech shops have digital receipts (Lidl Plus, Albert, Billa, Kaufland). A receipt (photo, PDF or the app's export)
becomes a list of products, matched through the food providers (Open Food Facts, kaloricketabulky) and the user's
foods; new ones are prepared as foods to confirm. Logging can then start from "bought this week". Receipt names are
abbreviated ("RAJČ.CHERRY 250G"), which is a job for the language model with the shop's product list as context.

### Czech kitchen units

Language logging knows the units Czech cooking uses: lžíce, lžička, hrnek, špetka, hrst, plátek, krajíc, kousek,
balení. Each has a default weight per kind of food (a lžíce of oil is not a lžíce of flour), refined per food by what
the user corrects.

### Water, caffeine, alcohol

Shown at a glance on the day: water from drinks and food (the USDA water values), caffeine (already a Cronometer
column), alcohol in grams and standard drinks. Fasting windows (Cronometer has them) are optional and off by default.

### Household

Several users of one server share recipes, batches and cookware when they want to: one pot of risotto, each person
logs their own grams from the same batch, and the batch's remaining weight counts both. Foods and diaries stay each
user's own (the platform's ownership).

### Owning the data

- **Export**: everything as JSON (foods, recipes, diary, biometrics, labs, with sources), and the diary as
  Cronometer-compatible CSV, so leaving nomd never needs a scraper.
- **Backups** are the platform's (database backups, resources).

### Czech interface

Since 1.1.0 llm-vaadin-commons has Czech and Slovak texts (ten languages), registered in nomd. nomd's own texts
(`NM_L`) are English only for now: a Czech interface still needs `NomdLocalizationBundleCZ`. The language model
handles Czech input either way.

## Lab results

Blood tests belong on the same timeline as intake: "the diary says iron is fine, but ferritin is low" is
the question micronutrient tracking exists to answer. Interpretation stays with a doctor; nomd shows the numbers next to
each other.

**Input: the lab's PDF.** Czech labs send a report like this (sections Biochemie, Endokrinologie, Hematologie →
Krevní obraz; the values below are made up):

```
     S_Natrium        140     mmol/l    137 - 145   |  |* |  |
     S_Kalium         5,3     mmol/l    3,8 - 5,0   |  |  |* |    (out of range: bold, coloured)
AM   S_ALT            0,40    ukat/l   0,17 - 0,85  |  |* |  |
     B_HbA1c          36      mmol/mol   20 - 42
AM   B_Hemoglobin     150     g/l        135 - 175
```

- A row: an optional marker column ("AM"), the analyte with its specimen prefix (`S_` serum, `B_` blood, `P_` plasma),
  the value with a decimal comma, the unit, the reference range, and a text bar placing the value against the range.
  Some rows are calculated (`S_CKD-EPI`, `S_Non HDL-cholesterol`) and have a note under them.
- **Reading it**: the PDF's text layer first (pdfbox), then the language model turns the lines into rows (structured
  output: section, analyte, specimen, value, unit, low, high, flag). Values are copied, never computed; a scanned PDF
  without text goes through the vision model page by page. The user checks the parsed table against the PDF side by
  side, and the PDF is kept as a resource.
- **Analytes** map to a catalog with stable codes (LOINC where known; the Czech labs' own codes come from the national
  list NČLP). The mapping of a lab's names is remembered per lab, so the next report from the same lab needs no model.
- **Units**: stored as reported, plus a canonical unit for charts across labs. Czech labs report enzymes in µkat/l
  (`ukat/l`) where others use U/l (1 µkat/l = 60 U/l); HbA1c in mmol/mol (IFCC) rather than %.
- **Reference ranges** are stored with each result, because they differ between labs, ages and methods; "out of
  range" is the lab's flag, not nomd's opinion.
- **Links to nutrition**: each analyte can name the nutrients it relates to (ferritin, MCV, MCH, haemoglobin → iron,
  B12, folate; TSH, T4 → iodine, selenium; lipids → fats, fiber; HbA1c, glucose → carbohydrates), so the analysis view
  can put a result next to the intake of the weeks before it.

## Roadmap

1. **Import and matching harness**: load USDA and the Cronometer data, match, and report the validation numbers.
   Proves the hardest part before any UI exists.
2. **Server and web diary**: platform app skeleton (done), data model (done), food database, diary, targets, day view,
   custom foods, recipes.
3. **Language logging**: text logging, label OCR, recipe import.
4. **API and MCP**: routes, `nomd-protocol`, the MCP endpoint.
5. **Kitchen**: cookware, the weighing calculator, batches and their expiry.
6. **Phone apps**: logging, scanner, calculator, HealthKit.
7. **Supplements and labs**: stacks with upper limits, lab PDFs.
8. **Analysis**: weight trend and energy estimate, nutrient gaps from the user's own food, labs next to intake,
   correlations with sleep, HRV and weight.
9. **Later**: receipts, household sharing, Czech interface (nomd's texts), export to Cronometer CSV.

## Open decisions

- Whether USDA and Open Food Facts foods are shared by all users of a server (one copy, read-only) or copied into a
  user's own foods when first used.
- How far to go with nutrients Cronometer had and USDA lacks for a matched food: leave unknown, or fill from a similar
  food with the source shown.
- Whether to keep the raw Garmin heart-rate series.
- Which Open Food Facts countries to import by default.
- Plate photos at all, given how poor portion estimates from photos are.
- Which shops' receipts to support first, and in what form (photo, PDF, the shop app's export).
- Whether a GDPR export from Cronometer (a data request under Articles 15 and 20) replaces the data read from its web
  app or only checks it.
