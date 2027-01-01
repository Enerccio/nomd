# nomd — design notes

The state of the discussion about nomd as of 2026-12-05: what it is meant to be, what is decided, what the Cronometer
data looks like, and what is still open.

Status: the Maven skeleton exists (`nomd-protocol`, `nomd-server` on llm-vaadin-commons, ported from LingoLLM): it
boots to the login and a workspace with the diary and the food sections (see [Workspace](#workspace)). The data model is built (entities, schema,
services, tests; see [Data model](#data-model)). A food opens in its section with its label, portions and values, editable when it is the user's own; a recipe is edited there by its ingredients (a tree that opens recipes in recipes), final weight (the difference counted as water) and portions by count or weight (see [Workspace](#workspace)). The settings have the user's body and daily energy (BMR, TDEE, the daily calorie limit, see [Body and daily energy](#body-and-daily-energy-settings--general)). nomd's own data file (export and import of a user's foods, recipes, diary, biometrics, exercise and targets, an
upload in the Diary part, see [Data file](#data-file)) and the shared foods: reference databases (one read-only SQLite file each; the foods in use are cached in the main database, see [Reference databases](#reference-databases-and-the-cache-of-used-foods-decided)): imports for USDA FoodData Central (with Branded Foods), the German BLS 4.0, the Czech NutriDatabáze, the Canadian Nutrient File, the Swiss Food Composition Database, the Swedish Food Agency's database, the Japanese standard tables, Ciqual, CoFID, Fineli and Open Food Facts (Admin
→ Food databases, see [USDA import](#usda-import), [BLS import](#bls-import) and
[NutriDatabáze import](#nutridatabáze-import), [CNF import](#cnf-import), [Swiss import](#swiss-import), [Swedish import](#swedish-import), [Japanese import](#japanese-import), [Ciqual import](#ciqual-import), [CoFID import](#cofid-import), [Fineli import](#fineli-import), [Open Food Facts import](#open-food-facts-import)). The diary is built, with its AI evaluation of the day (see [The diary](#the-diary) and [The diary's language model](#the-diarys-language-model)), and so are the Dashboard and the Statistics with the language model's reviews of weeks and months (see [Dashboard and statistics](#dashboard-and-statistics)), logging and creating foods from photos, foods' photos and the recipe assistant (see [Logging from photos](#logging-from-photos)), the models' web search (see [The web search](#the-web-search-decided-built)), supplement stacks with nutrient targets and their upper limits (see [Supplements](#supplements)), the kitchen: cookware, the weighing calculator and stored recipes with what is left and their expiry (see [Cookware and the weighing calculator](#cookware-and-the-weighing-calculator)), blood tests with their markers over time (see [Lab results](#lab-results)), and the inventory with the phones' shopping mode, the receipts of shops, the suggestions of the language model from it and cooking that takes from it (phases 1 to 5, with the shopping list and planned recipes, of [Inventory, shopping and planned cooking](#inventory-shopping-and-planned-cooking)); the HTTP API for the phone apps, the MCP server for agents and outgoing webhooks (see [API and MCP](#api-and-mcp)), and the iOS app on the API, with the sync with Apple Health (see [Phone apps](#phone-apps)); matching and language logging are not yet. The manual (user and developer guide, Retype, English) is in `manual/`, its pictures taken by `screenshots/`. Personal data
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
   amounts; the numbers come from the database. The three exceptions are stated where they happen and shown as such:
   transcribing a label photo (it reads numbers, it does not guess them), estimating grams ("a handful of almonds"),
   which is always shown as an editable amount, and estimating the water, fiber or sugars of a food that lacks them
   (labels often leave them out; see Water), each number checked against the food's own values, confirmed by the user
   and kept marked as the model's estimate. The vitamins and minerals a food lacks are never guessed either: the model
   only maps the food to measured foods of the databases (one, or a mix by shares), nomd copies their values, and the
   user confirms them; they are kept marked with their references. Energy, protein, fat and carbohydrates are never
   estimated.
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

Built (the HTTP API): the routes are in `nomd-server`'s `api` package (`DiaryApi`, `FoodsApi`, `SupplementsApi`,
`ProfileApi`, `AssistantApi`, `InventoryApi`, `ReceiptsApi`, `HealthApi`, `SharesApi`, registered by `NomdApi`), described by `nomd-protocol`'s `openapi.yaml` and its JSON
Schemas, which `NomdApiTest` checks the answers against. They cover everything a phone user does without the web: the
diary day (entries, exercise, measurements, supplement ticks, the budget, finishing, the note, the evaluation and the
chat), foods (search, barcode, own foods with their photos, recipes with a preview), supplement stacks, kitchenware,
the profile (body and daily energy), targets (read only), statistics, and the assistant (logging and foods from words
and photos, the recipe assistant, kitchenware from photos), and the phone's health store (`POST /health/sync`). Not in the API: prompt templates, labels, meal groups and
other advanced settings, administration. Login of a phone: the platform's OAuth (on by default in nomd, for every
user): scanning the pairing QR of Settings → API keys logs the app in by itself (`pairing_offer`), or login and
password (the platform's `password` grant), or the device code approved in the web.

Built (the MCP server): the platform's endpoint `POST /api/v1/mcp` (Model Context Protocol, Streamable HTTP without
sessions) with nomd's tools in `NomdMcpTools`. The reading tools are the diary model's own (`DiaryTools`: search foods,
a food, a day, a week, a range of days, a measurement's history, the top foods of a nutrient) and routes of the API
(a day's entries with their ids, the calendar, a barcode, the targets, the catalog, the activities); the logging tools
are routes (log a food, change or remove an entry, log exercise, record a measurement, tick a stack, finish a day). Each
route tool calls its route, so the API and MCP cannot drift apart. A key with read access sees the reading tools.
**No tool creates or changes a food**: an agent is a language model, and the model never invents nutrient values; a
missing food is added in nomd (from its label). An agent's app logs in with the platform's authorization code grant
with PKCE (dynamic registration of the client; the user allows it in the web, and it is then one of the user's clients
in Settings → API keys), or an agent on the user's computer is given a key.

Built (outgoing webhooks): a user's webhooks (Settings → Webhooks) are told about the diary as it happens, so another program
(Joi's nomd extension first) need not poll the API. Each event is a signed `POST` of the envelope `WebhookEvent`
(`id, type, version 1, createdAt, user, actor, day, data`; `actor` is the key (`key` uuid, `name`, `kind`) of an API or MCP call that made the change,
missing for the web app, a schedule or nomd itself: a receiver with its own key ignores the events of its own changes (`GET /me` → `key.uuid`); headers `X-Nomd-Event`, `X-Nomd-Delivery`, `X-Nomd-Timestamp`,
`X-Nomd-Signature: sha256=<hex HMAC-SHA256(secret, timestamp + "." + body)>`), described in `openapi.yaml`'s `webhooks` and
the `Webhook*` schemas. Events: entries added, changed and deleted, a day finished, the evaluation written, the budget
passed (today, once a day), macronutrients short of their `MacroTargets` and nothing logged (at hours the user sets), a
measurement recorded (never a private body photo or a picture), the week's summary, and `ping`. They are made in the
services, so the web, the API, MCP and the phone all fire them. A delivery is stored with the change and sent after the
commit by one background thread (`WebhookWorker`), retried with the same id after 1, 5, 30 minutes, 2 and 12 hours,
then failed. Only an administrator or a user with the platform's `NOTIFICATIONS` permission has webhooks, and only
public addresses are called (`OutboundAddressGuard`) unless that permission allows local ones; the secret is stored
encrypted and shown once.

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
| BLS 4.0 | Germany | 7 140 | CC BY 4.0 (free since 2025; name the Max Rubner-Institut) | **imported**; Central European foods, 138 nutrients, no portions |
| Fineli | Finland | 4 238 (release 20) | CC BY 4.0 (stated in the package's descript.txt) | ZIP of CSV tables, household measures; **imported** |
| CIQUAL | France | 3 185 (2020) | Licence Ouverte (Etalab) | European cheeses, charcuterie, pastries; a newer edition at DOI 10.57745/RDMHWY; XML package **imported** |
| CoFID (McCance & Widdowson) | UK | 2 887 (2021) | Open Government Licence v3 (the page's general statement) | XLSX, 2021; **imported** (the 31 alcoholic beverages, per 100 ml, with 1 ml as 1 g) |
| NEVO | Netherlands | 2 300+ | use "only unchanged", with source and version; an agreement before download | |
| Frida | Denmark | ~1 000 | not checked (the site is a script app) | very detailed per food |
| NutriDatabáze.cz | Czech Republic | 1 136 | free with registration, the data may not be passed on; cite "Na základě dat z NutriDatabaze.cz, verze X.X, ÚZEI, Praha" | **imported**; the free export has only ~15 basic components |
| CNF | Canada | 5 690 | free without permission, values not to be changed (serving sizes may), Health Canada named as the source | CSV tables in a ZIP, USDA nutrient numbers; **imported** |
| Swiss Food Composition Database (FSVO) | Switzerland | 1 246 | free, also commercially, with acknowledgement of the source (naehrwertdaten.ch, downloads page) | XLSX, English names, ~45 nutrients; **imported** |
| Livsmedelsverkets livsmedelsdatabas | Sweden | 2 606 | CC BY 4.0; values not to be changed; name "Livsmedelsverkets livsmedelsdatabas version X" | XLSX export (English or Swedish), ~55 nutrients, JSON API too; **imported** |
| Standard Tables of Food Composition in Japan (MEXT, 8th ed., 2023 supplement) | Japan | 2 538 | "may be used freely"; applications cite 日本食品標準成分表（八訂）増補2023年 | XLSX, Japanese names only, INFOODS identifiers; amino and fatty acid tables separate; **imported** (main table) |

Branded products and the user's own:

| Source | What it gives | License | Used for |
|---|---|---|---|
| Open Food Facts | barcodes, branded products, label nutrients only | ODbL | branded products, every product with a name and energy (**imported**, a reference file); unknown barcodes fetched on demand |
| USDA FoodData Central Branded Foods | US packaged products, barcodes, label nutrients only | CC0 | US products (**imported**, a reference file) |
| kaloricketabulky.cz (plugin, not planned) | ~1.1 M Czech/Slovak foods and products, label-level nutrients | site terms, see below | was: local products the others lack; label photos cover them now |
| Custom foods | user's own, usually from a label | — | everything local the others lack |
| Recipes | sums of ingredients | — | home cooking, batch cooking |

USDA's Branded dataset was left out at first (huge and American); with the reference files (see [Reference
databases](#reference-databases-and-the-cache-of-used-foods-decided)) its size costs the main database nothing, so it
is imported too, next to Open Food Facts; kaloricketabulky (a provider, below) covers Czech supermarkets. Not available: NCCDB and CRDB (Cronometer's, licensed), EuroFIR's aggregated access (paid),
the Polish tables of NIZP PZH-PIB (4th edition, 2017: an XLSX sold under a licence agreement), the Slovak Food
Composition Data Bank (pbd-online.sk: only an online browser, non-commercial use, datasets on request); both were
checked on 2026-12-03 and skipped. Foods that came from Cronometer's databases are matched to the open sources; the import
keeps the Cronometer values it can recover as a reference (see below). The licenses in the table were checked on the
sources' pages on 2026-12-03 where noted.

**Licences are the administrator's matter (decided).** nomd ships no food data: the administrator of a server
uploads each download, and whether a database's licence allows using it on that server (and showing it to its other
users) is the administrator's or the host's responsibility, not nomd's. The import page says so.

**The supported databases are a fixed list (decided).** Admin → Food databases lists every database nomd can import
(`FoodDatabase`: USDA Foundation Foods, SR Legacy, FNDDS, BLS 4.0, NutriDatabáze, CNF 2015, the Swiss, Swedish and Japanese databases, Ciqual, CoFID, Fineli, USDA Branded Foods, Open Food Facts), each as a card with what it is,
which file to upload and its licence, a link to its download page, the number of its foods on the server, and its own
upload. There is no guessing which database a file is: the administrator uploads into a database, and a file of
another one is refused before anything is written ("This file is not BLS: it looks like a USDA FoodData Central
download"). The format is checked from the file's start; USDA's three databases share one format, so their file is
told by its first food's data type. Uploading a newer release into the same card replaces the database's reference
file and refreshes the foods of it that are in use.

**US versus European data.** Raw foods (a tomato, an egg, chicken breast) are nearly the same everywhere, so the
source matters in three places only:

1. **Fortification.** US flour, rice, cereals and milk are often enriched (iron, B vitamins, folic acid, vitamin D);
   European ones usually are not (hence Cronometer's "Unenriched" in names). Matching Czech bread to an enriched US
   bread overstates iron and folate. The matcher prefers unenriched and European entries when both exist.
2. **Regional and processed foods** (Czech bread, tvaroh, hladká mouka, Eidam, cured meats, dumplings) have no good
   USDA equivalent; CIQUAL, Fineli, NutriDatabáze or kaloricketabulky are closer.
3. **Dishes.** FNDDS's "lasagna" is an American lasagna; the user's own recipes win.

Every source maps into the same nutrient catalog, and every value keeps its source.

### Reference databases and the cache of used foods (decided)

The imported databases (USDA, BLS, NutriDatabáze and the other national tables, then Open Food Facts and USDA
Branded) are **reference data**, not part of the main database. Each source is a **read-only SQLite file of its own**
(`<application folder>/reference/<source>.sqlite`, `ReferenceStore`): one wide table (source id, name, brand, aliases,
category, link, portions, barcodes, and a column per nutrient of the catalog, per 100 g), an FTS5 index of the name and
the rest (diacritics do not matter, the name weighs more) and a barcode index. Only administrators import them (Admin
→ Food database): an import builds a new file next to the old one and swaps it in, so a newer release replaces the
source as a whole, and a source is removed by deleting its file.

- The main database (`nomd.sqlite`) keeps the users' own foods, recipes, diary and settings, and a **cache of the
  reference foods in use**: a reference food is copied in as a shared food (no owner, its source and source id) the
  first time it is logged, used in a recipe, duplicated or referred to by an imported data file
  (`FoodService.cache`). Everything the diary and recipes point at is then in the main database, and a day's totals
  stay one SQL sum.
- **Re-importing a source refreshes the cached copies** of its foods from the new file (name, category, portions,
  values), so the diary entries and recipes that use them follow the new release (decided: the corrections of a new
  release are wanted more than past days staying as they were). A cached food the new release no longer has stays as
  it is.
- Searching, barcode lookup and the matcher's candidates ask the user's own foods (the main database's index) and the
  reference files (each file's index, merged by rank). A reference food not cached yet is shown as a food without an
  id, read only, its values read from its file; using it caches it.
- Why: the reference data is most of the size (44,000 foods and 2.3 million value rows of the national tables were
  most of a 423 MB `nomd.sqlite`, of which about 800 foods were used; the branded databases are gigabytes), and none of
  it belongs in the backups, exports or migrations of the users' data. A file per source is rebuilt or dropped without
  touching anything else.

### Translated names

The interface is in the platform's languages: English, German, French, Spanish, Italian, Czech, Slovak, Japanese and
Korean (`NomdLocalizationBundle*` beside the platform's `LocalizationBundle*`). English is the source; the others were
translated by a language model (Sonnet) with the platform's own translations as a glossary, and `LocalizationTest`
checks that every language has every key with the same placeholders. A new key gets its text in every bundle.

The databases' names are in their own language, mostly English. An administrator translates them (Admin → Food
databases): a model chosen for it (an AI of the administrator, kept in `NomdAppSettings`; a small, cheap one does it
well) and a language of the interface, then **Translate names** on a database's card or on the activities' card
(`NameTranslationService`). Decided against translating a name on first access: the names would not be found in the
user's language before someone opened them, every page with new names would wait for the model, and the same name
would be translated per request instead of once.

- The names go a chunk of 100 at a time, numbered, with a short prompt (`TranslationPrompts`), as many requests at once
  as the AI's connections allow (8 at most); the model answers in a schema (structured output) with every number and
  its name. Only names are sent, never values. A name the model leaves out stays untranslated and is tried again on the
  next run; a stopped run keeps what was translated.
- Kept in the database's file (`ReferenceStore`): a table `translation` (food, language, name) with an FTS5 index of
  its own, so the search finds a food by its translated name too. A newer release of the database keeps the
  translations of the foods whose source id and name did not change, so only new and renamed foods cost anything.
- The cached copies of the foods get the names (`Food.translatedNames`, an extended attribute in the full-text index), and
  everything shown to a user (the diary, foods, recipes, supplements, the API) is `Food.displayName(language)`: the
  translation in the user's language, else the name. Editing a food edits its name.
- Not translated: the branded databases (USDA Branded, Open Food Facts): product names, and millions of them.
- The activities' texts (headings, activities, efforts) are translated the same way into `reference/activity-names.json`;
  the exercise dialog and the API's catalog show them, and a logged exercise is named in the user's language.
- Cost, measured (2026-12-04): 10,000 names of USDA SR Legacy and FNDDS into Slovak with Haiku 5.5, a chunk of 100 per
  request as the app sends them: $0.41 in all, every name translated, 10 to 56 s a chunk (about 5 minutes with 8 at
  once). The output is most of it (about 66 tokens a name, a third of them the model's thinking: a low reasoning
  effort on the AI saves about that). The translations read well; a few are too literal ("cured" as "healed",
  "Mouse nuts"), which is why the original name stays searchable.

### Exercise activities: Compendium of Physical Activities

- The **2024 Adult Compendium of Physical Activities** (Herrmann et al., J Sport Health Sci 2024; pacompendium.com):
  1 111 activities, each a code, a major heading, a MET value and a description. The site says the Adult Compendium
  is free to use, commercial use included. Like the food databases it is not in the repository: an administrator
  downloads its PDF and uploads it (Admin → Food databases → Exercise activities); `CompendiumReader` reads the table
  from the PDF by the text's positions (a long description wraps above and below its row) and `ActivityCatalog` keeps
  it as `reference/activities.json` in the application folder.
- An activity's **family** is its description up to the first comma within its heading ("Bicycling, stationary, 50
  watts" is Bicycling); the family's variants are the efforts the user picks from, the variant called "general" first.
- **Energy** is net, (MET − 1) × weight × hours: the diary's budget already holds the resting energy of the whole day
  (BMR or TDEE), so the gross MET × weight × hours would count the exercise's own minutes of rest twice. The weight
  is the latest measured by the end of the day (else the first one after it); without a weight the user enters the
  calories.

### Food providers (extension point)

A source is a **food provider**: `search(query, context)`, `byBarcode(code)` and `get(id)`, returning foods with
nutrients per 100 g, portions, brand, barcodes and the source's id and URL. The bulk-imported databases are providers
over the local tables; Open Food Facts and kaloricketabulky are providers that ask a website. Providers are OSGi
extensions (like the AI providers in `llm-vaadin-commons-extensions`), so a source can be installed, updated or left
out without touching nomd.

The matcher and language logging ask every installed provider and rank the candidates: the user's aliases and own
foods first, then local databases, then online providers. **A food fetched from an online provider (Open Food Facts,
kaloricketabulky) is stored once per server as a shared food (decided)**, with its source, source id, barcode and URL:
when one user scans or picks a product, every user of the server finds it locally from then on, and it is fetched only
once. Like the imported databases' foods it is read-only to users (admins change it); a user who wants other values
makes an own copy. The provider's source and URL stay on the food, which is also the attribution ODbL asks for.

Online providers are asked only when nothing local fits, which means a food the user has never logged: a user action,
a few times a day at most, so speed does not matter and the load on the site is that of a person using it. Rules: one
search per lookup and one detail page for the food picked, cache every answer, fail quietly when the site changes or is
down, and never import in bulk. (Bulk work is exactly what hit HTTP 429 when Cronometer's web app was read at about
two requests a second.)

### kaloricketabulky.cz (plugin)

**Not planned (decided 2026-12-04):** foods from label photos (the photo dialogs and the recipe assistant create a missing product from its label, see [Logging from photos](#logging-from-photos)) cover what this plugin was for, without depending on a site's terms, its user-entered data or scraping. The notes below stay in case it is wanted after all.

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

### USDA import

**Built** (`FoodDatabaseImportService` with `UsdaReader`, Admin → Food databases, a card per USDA database). An
administrator uploads a JSON download of FoodData Central
as it comes from `fdc.nal.usda.gov` (Download Datasets: the ZIP, or the JSON inside it): Foundation Foods, SR Legacy or
FNDDS or Branded Foods. The server does not download anything itself, so it works offline and the
administrator picks the release.

- **Reference foods.** Every food goes into the database's reference file, source `usda-foundation`,
  `usda-sr-legacy`, `usda-fndds` or `usda-branded`, source id the FDC id, provenance `DATABASE`, the FDC page as its
  URL and the food category (WWEIA's for FNDDS, the branded category for Branded). One read-only copy for all users; a
  food in use is cached in the main database (see [Reference
  databases](#reference-databases-and-the-cache-of-used-foods-decided)).
- **Again is a refresh.** Importing a file again (a newer release) replaces the file and refreshes the cached foods by
  source and FDC id. Portions are keyed by FDC's portion id (unique; the sequence number repeats within some
  Foundation foods), so diary entries keep them.
- **Branded foods** add the brand (the brand name, else the owner), the barcode (GTIN/UPC) and the label's serving as
  the first portion ("2 cookies (30 g)"; a serving in ml weighs as many grams, since FDC's values are then per 100
  ml). All-capital names are written as a sentence ("TEST OAT COOKIES" as "Test oat cookies").
- **Values** are per 100 g, as FDC gives them, matched by the nutrient number to the catalog's USDA number and
  converted to the catalog's unit. A row without an amount is unknown, not zero. Where a food lacks the catalog's
  number, the same quantity under another number stands in, only then: energy from Atwater specific (958), general
  (957) factors or kJ (268), since Foundation Foods stopped carrying 208 in October 2020; carbohydrates by summation
  (205.2), total sugars (269.3), NLEA fat (298), vitamin D in µg (328, × 40 IU), Foundation's cis isomers for EPA,
  DHA, LA and ALA (837, 839, 831, 833; cis 18:3 holds a little GLA too), SR Legacy's undifferentiated 18:3 and 18:2
  (619, 618) for ALA and LA, and Foundation's cysteine (526) for cystine (the same grams within 1 %). Nothing is
  computed from other nutrients (no omega-3 total from its parts). Foundation Foods have no folate DFE (435), only
  total folate (417), which is left out: for enriched flours and pasta (in the file) it understates DFE, so their
  folate is unknown until a decision says otherwise (see Open decisions).
- **Portions** are FDC's with a weight: FNDDS's description ("1 cup"), the others' amount, unit and modifier
  ("1 tablespoon", "1 oz"; the unit "undetermined" left out, "RACC", the US label serving, shown as "serving (RACC)").
- **Reading.** The file is read as a stream (SR Legacy's JSON is about 200 MB) and every array of foods in it is read,
  whatever its name; a food's data type decides its source. The foods are written into a new reference file, on a
  thread of its own; the page shows the progress and, at the end, the nutrients nomd's catalog
  lacks (by number and how many foods have them) and other warnings.
- **Tests** on made-up foods of each dataset's shape; an opt-in test imports a real download
  (`-Dnomd.fooddb.files=USDA_SR_LEGACY=<zip>,...`, with `-Dnomd.reference.out=<folder>` to write the files into an
  application folder's `reference/`). Checked against the real downloads (2026-12-03):
  - Foundation Foods 2026-10-29: 424 foods in about 2 s; 50 have no energy (dry beans at 0 % moisture, salt), energy
    of 279 comes from the Atwater numbers; no folate (see above).
  - SR Legacy 2018-04 (210 MB of JSON): 7,793 foods in about 45 s; the stand-ins give ALA and LA to about 5,000 foods.
  - FNDDS 2021-2023 (released 2024-10-31): 5,432 foods in about 20 s; ALA, LA and vitamin D come only from the
    stand-ins (619, 618, 328); FNDDS has no amino acids, ash, sugars by kind, manganese or pantothenic acid. Portion
    ids repeat between foods (not within one), which is fine for keys per food.

  What the catalog lacks is mostly single fatty acids, theobromine, folate's parts (total, food, folic acid), the
  added vitamin B12 and E, vitamin A in IU, nitrogen, betaine, tocotrienols and the other vitamin K forms.

### BLS import

**Built** (`BlsReader`, the same upload). The Bundeslebensmittelschlüssel 4.0 of the Max Rubner-Institut (2025, CC BY
4.0, DOI 10.25826/Data20251217-134202-0) is one XLSX main file, `BLS_4_0_Daten_2025_DE.xlsx` or the English edition
`BLS_4_0_Data_2025_EN.xlsx`: 7,140 foods, 138 components. The two editions hold the same numbers and both names (German
and English); only the headers, the origin labels and two remarks are translated, so either imports the same. Its download is on OpenAgrar (the DOI's page), which checks browsers, so the administrator downloads it by
hand; the documentation is on `blsdb.de`.

- **Layout.** One row per food: the BLS code (letter and six digits), the German and the English name, then three
  columns per component: the value, its origin (analysis, recipe, literature, logical zero...) and its reference. A
  value column is headed `CODE Name (explanation) [unit/100g]`; codes are EuroFIR's ("ENERCC", "PROT625",
  "F18:3CN3"). The reader takes the value columns by that header (origin and reference are left out) and reads the
  sheet as a stream (POI's event reader; about 3 million cells).
- **Foods** are shared foods, source `bls`, source id the BLS code, named in English (German when the English name is
  missing) with the German name as an alias, provenance `DATABASE`. BLS has no portions and no per-food page.
- **Values** are per 100 g edible part, converted from the header's unit. "-" is unknown; "TR" (trace) and
  "<LOQ"/"<LOD" (below the limit) are 0. Text numbers may have a decimal comma.
- **Carbohydrates.** BLS gives available carbohydrates (CHO, without fiber), the catalog total carbohydrates (as USDA
  and Cronometer; net carbs are computed), so carbs are CHO + total fiber, and unknown when the fiber is. Energy is the
  kcal column (kJ / 4.184 only where kcal is missing).
- **Choices.** Vitamin A is the RAE (VITAA), not the older RE; vitamin K is K1 (the catalog's phylloquinone), not
  K1 + K2; vitamin E is alpha-tocopherol; niacin is preformed niacin, not the equivalent; cysteine stands in for
  cystine as for USDA (the documentation calls it CYS, the file CYSTE; both are read). Sums of components (mono- and disaccharides, essential amino acids), salt and the totals of
  omega-3 and omega-6 are taken where the catalog has them and not reported as missing otherwise.
- **Tests** on a made-up workbook of the layout, and the real files (2026-12-03): 7,140 foods in about 45 s from
  either edition. Markers in the file: "-" (about 110,000), "<LOD" (2,733), "TR" (1,806), "<LOQ" (746) and "<LOD or
  <LOQ" (392). 53 foods have no fiber value (honey, some cheeses, apple must, malt extract), so their total
  carbohydrates are unknown. What the catalog lacks is single fatty acids, organic acids, sugar alcohols one by one,
  folate's parts, vitamins D2, D3 and K2, nitrogen, chloride, sulphur and the fiber fractions by molecular weight.

### NutriDatabáze import

**Built** (`NutriDatabazeReader`, the same upload). The data export of NutriDatabáze.cz (ÚZEI; version 11.26, 2026)
that a registered user downloads: a semicolon separated CSV in Windows-1250 (UTF-8 is accepted too), recognized by its
first column `OrigFdCd`. 1,136 Czech foods with the free "basic package" of components: energy, fat and its kinds
(saturated, mono- and polyunsaturated, trans), total and available carbohydrates, sugars, fiber, protein, ash, sodium,
salt and water. The other components are only on the website or in a paid service.

- **Foods** are shared foods, source `nutridatabaze`, source id the food code ("0562"), named in English with the
  Czech name as an alias (the Czech name where the English one is missing). Non-breaking spaces in names become spaces.
- **Values** are per 100 g; "-" is unknown; decimal points, a few commas. Energy is the kcal column (kJ / 4.184 where it
  is missing). Carbohydrates are CHOT, the total with fiber, as the catalog's (it equals CHO + FIBT in 1,081 of 1,098
  foods that have all three). Sodium is NA; salt only stands in (salt / 2.5) where sodium is missing (one food).
- **Licence.** The terms forbid passing the data file to third parties and ask for the citation above where data is
  made public; using it on a server with several users is the administrator's matter (see above).
- **Tests** on a made-up export in both encodings; the real export imports 1,136 foods in about 2 s with nothing the
  catalog lacks.

### CNF import

**Built** (`CnfReader`, the same upload). The Canadian Nutrient File 2015 of Health Canada, the CSV package of the
entire database (`cnf-fcen-csv.zip`, about 5 MB) as downloaded: twelve CSV tables in Windows-1252 (UTF-8 is accepted
too; quoted cells may hold line breaks), recognized by `NUTRIENT AMOUNT.csv` in the ZIP. Read are FOOD NAME, FOOD
GROUP, NUTRIENT NAME, NUTRIENT AMOUNT, CONVERSION FACTOR and MEASURE NAME; refuse and yield are not used.

- **Foods** are shared foods, source `cnf`, source id the `FoodID`, named in English with the French name as an alias,
  the food group as the category, linked to the food's page on `food-nutrition.canada.ca`.
- **Values** are per 100 g edible portion. NUTRIENT AMOUNT points at NUTRIENT NAME by its `NutrientID`, whose
  `NutrientCode` is the USDA nutrient number, so the values go through the USDA matching (`UsdaNutrients`, with its
  fallbacks: vitamin D from 328 in µg where 324 in IU is missing, ALA from 619, ...).
- **Portions** are the household measures: grams = `ConversionFactorValue` × 100.
- **Licence.** Free to use without permission; the values may not be changed (other serving sizes may be shown), and
  Health Canada is named as the source. nomd stores the values as given.
- **Tests** on made-up tables; the real download imports 5,690 foods in about 17 s, all with energy, protein, fat and
  carbohydrates. Not in the catalog (as with USDA): the single fatty acids, DPA, folic acid and food folate apart (DFE
  is imported), total folacin, niacin equivalents, theobromine, sugar alcohols, betaine, the sterols but the total.

### Swiss import

**Built** (`SwissReader`, the same upload). The Swiss Food Composition Database of the Federal Food Safety and
Veterinary Office (V 7.1, 2026), `Swiss_food_composition_database.xlsx` from naehrwertdaten.ch: one English workbook
with the sheets "Generic Foods" and "Branded foods" (a few alcoholic drinks and mineral waters), each a title row, a
header row starting with "ID", then a food per row: ID, older ids, name, synonyms, category, density, then value,
derivation and source for each of about 45 components, headed "Protein (g)". Recognized by its sheet "Generic Foods";
any other workbook is taken for BLS. The XLSX streaming is shared with BLS (`XlsxSheets`).

- **Foods** are shared foods, source `swiss`, source id the ID, named in English with the synonyms as aliases, the
  category ("Dairy products/Cheese") as the category. A food with a density gets a "100 ml" portion (density × 100 g).
  The site has no page per food, so there is no link.
- **Values** are per 100 g edible portion; "n.d." is unknown; "tr." (trace) and "<x" (below a limit, 453 cells) are 0,
  as BLS's. Carbohydrates are the available ones plus fiber (only one food has no fiber value), salt stands in for
  sodium only where sodium is missing, kJ only where kcal is. Vitamin A is the RAE value (RE, beta-carotene equivalents
  and niacin equivalents are other expressions of mapped values); folate is total folate, as BLS's.
- **Licence.** Free, also for commercial use, with acknowledgement of the source.
- **Tests** on a made-up workbook of both sheets; the real file imports 1,246 foods in about 2 s, all with energy; only
  chloride is not in the catalog.

### Swedish import

**Built** (`SwedishReader`, the same upload). The food database of the Swedish Food Agency (Livsmedelsverket, version
2026-07-01). There is no fixed file link: on the search tool (soknaringsinnehall.livsmedelsverket.se) "Download the
whole database" makes `LivsmedelsDB.xlsx` in the tool's language (switch to "In English" first for English names; the
Swedish export is read too). One sheet, two title rows, a header row (food name, food number, group, then about 58
components headed "Protein (g)", "Retinol equivalents (RE/µg)"), a food per row; values per 100 g, empty is unknown.
Recognized by its title in the workbook's first strings. A JSON API exists (dataportal.livsmedelsverket.se) but is not
used: the export holds everything in one file.

- **Foods** are shared foods, source `swedish`, source id the food number, named as in the export, the group as the
  category. No portions; the waste share is not used. The search tool has no stable page per food, so no link.
- **Values.** Columns are matched by their English or Swedish header. Carbohydrates are the available ones plus fiber
  (every food has fiber), kJ only where kcal is missing, salt for sodium only where sodium is missing. Vitamin A is
  the RAE computed from retinol + beta-carotene / 12 (the database's retinol equivalents are not the RAE and are left
  out; it has no alpha-carotene or beta-cryptoxanthin, so a food rich in them comes out a little low). Niacin
  equivalents and vitamin D with 25-OH-D3 are left out. Folate is total folate.
- **Licence.** CC BY 4.0; the values may not be changed, and the source is named with its version.
- **Tests** on made-up workbooks in both languages; both real exports import 2,606 foods in about 5 s, all with energy
  and carbohydrates. Not in the catalog: the single fatty acids (12:0 to 20:0, 16:1, 18:1, DPA), mono- and
  disaccharides, free sugar and wholegrain.

### Japanese import

**Built** (`JapanReader`, the same upload). The main table of the Standard Tables of Food Composition in Japan
(日本食品標準成分表（八訂）増補2023年, MEXT, with the errata of March 2026): the Excel "第2章（データ）" from
mext.go.jp. The sheet 表全体 is the whole table (the other sheets are the food groups; only their names are read, as
the categories): spaced-out Japanese header rows, a units row (a unit spans the columns up to the next), a row of
INFOODS component identifiers (成分識別子), then a food per row. Recognized by its sheet 表全体. The amino acid,
fatty acid and carbohydrate tables are separate files and not imported (omega-3/6 and amino acids are missing).

- **Foods** are shared foods, source `mext`, source id the five-digit food number, named in Japanese (there is no
  English edition of the 8th tables; full-width spaces become spaces), the group as the category, linked to the
  food's page on fooddb.mext.go.jp (`details.pl?ITEM_NO=<group>_<number>_7`).
- **Values** are per 100 g edible portion, matched by identifier: total protein (`PROT-`, not the amino-acid
  protein), total fat (`FAT-`), total carbohydrates by difference (`CHOCDF-`, fiber included, as the catalog's),
  vitamin A as RAE. "-", "*" or empty is unknown, "Tr" and "(Tr)" are 0, an estimate "(x)" is x, a footnote "†" is
  dropped. Salt equivalent stands in for sodium only where sodium is missing, kJ only where kcal is.
- **Licence.** "May be used freely"; applications state the source.
- **Tests** on a made-up workbook of the layout; the real table imports 2,538 foods in about 5 s, all with energy;
  only organic acids are not in the catalog.

### Ciqual import

**Built** (`CiqualReader`, the same upload). The Ciqual table of ANSES, 2020 edition, in its XML package
(`XML_2020_07_07.zip` from ciqual.anses.fr, listed on data.gouv.fr; the Excel files are not read): `alim` (code, French
and English name, group codes), `alim_grp` (group names), `const` (67 constituents with codes) and `compo` (a value per
food and constituent, with min, max and a confidence code), in Windows-1252. Recognized by `compo_*.xml` in the ZIP.
The files hold a few unescaped "&", which an XML parser refuses, so they are read line by line (a field per line;
the 57 MB `compo` streams). Tested on a Wayback Machine copy of the official file: ciqual.anses.fr was down for
maintenance on 2026-12-03, and the newer edition on recherche.data.gouv.fr (DOI 10.57745/RDMHWY) sits behind a bot
check; its layout is not verified.

- **Foods** are shared foods, source `ciqual`, source id the alim_code, named in English with the French name as an
  alias (French where English is "-"), the group/subgroup in English as the category. No portions; no link (the
  site's food pages could not be checked).
- **Values** are per 100 g edible portion, matched by constituent code: energy by the EU regulation (kcal, kJ where
  kcal is missing; the Jones-factor energy and protein are left out), carbohydrates are the available ones plus fiber
  (only where fiber is known), salt for sodium only where sodium is missing, vitamin K is K1, vitamin A is the RAE computed from retinol +
  beta-carotene / 12 (Ciqual has no RAE, alpha-carotene or beta-cryptoxanthin: a food rich in them comes out a little
  low). "-" is unknown,
  "traces" and "< x" are 0, decimal commas.
- **Licence.** Licence Ouverte / Etalab; name the source with its year.
- **Tests** on a made-up package; the real 2020 package imports 3,185 foods in about 6 s. 887 foods have no energy:
  Ciqual gives none for them (drinks and dishes with unknown macronutrients) and nomd does not compute it. Not in the
  catalog: organic acids, single fatty acids (4:0 to 18:0, 18:1), chloride, vitamin K2.

### CoFID import

**Built** (`CofidReader`, the same upload). McCance and Widdowson's Composition of Foods Integrated Dataset 2021
(`McCance_Widdowsons_Composition_of_Foods_Integrated_Dataset_2021.xlsx` from gov.uk; the separate "old foods" file is
not read): a sheet per table, each with three header rows (titles with the unit in the last parentheses, component
codes such as `WATER`, `PROT`, `AOACFIB`, long names), then the same foods in the same order. Recognized by its sheet
"1.3 Proximates". Read: proximates, inorganics, vitamins, vitamin fractions, polyunsaturated fatty acids per 100 g food
(only the mapped LA, ALA, AA, EPA, DHA) and phytosterols; the per-100-g-fatty-acid sheets, the single saturated and
monounsaturated fatty acids and the organic acids are skipped.

- **Foods** are shared foods, source `cofid`, source id the food code, named in English, the main food group (the code's
  first letter, A cereals ... W soups and sauces) as the category. The foods are joined across the sheets by code and
  name: the 2021 workbook gives one code (13-669) to two foods, and such foods get the code and the name as their id
  (with a warning). No portions, no link.
- **Values** are per 100 g. Alcoholic beverages (group Q) are per 100 ml in CoFID; the dataset has no densities, so
  they are taken as per 100 g (1 ml as 1 g: close for beer and wine, about 5 % too much for spirits) with a "100 ml"
  portion of 100 g. Carbohydrates are the available ones (CoFID's are in
  monosaccharide equivalents) plus fiber, only where fiber is known; fiber is AOAC fibre, else NSP (Englyst); vitamin
  E is alpha-tocopherol, else the main table's vitamin E (alpha-tocopherol equivalents); kJ only where kcal is
  missing. Vitamin A is the RAE computed from retinol + carotene / 12: CoFID's carotene is beta-carotene equivalents
  (beta-carotene and half the alpha-carotene and beta-cryptoxanthin), so this is the RAE exactly; its own retinol
  equivalents (carotene / 6) are left out.
  "Tr" is 0, "N" (present, no reliable figure) and empty are unknown.
- **Licence.** Open Government Licence v3.0; name the source (Public Health England, CoFID).
- **Tests** on a made-up workbook; the real 2021 workbook imports 2,887 foods in about 6 s (the 31 drinks with 1 ml as 1 g). 33
  foods have no energy value in CoFID. Not in the catalog: chloride, oligosaccharides, branched-chain fatty acids,
  lutein (alone; the catalog's is lutein with zeaxanthin), single phytosterols, tocotrienols.

**Search** uses SQLite FTS5 over names, brands and aliases. **Built:** `foods_fts` in V1, an external-content index
over `foods` (name, and the fulltext column with name, brand and aliases) kept by triggers, unicode61 without
diacritics. `FoodService.search` needs every word as a word prefix ("sunk" finds "Šunka"), an English plural cut to the
start it shares with its singular (`FoodTextQuery.singular`: "pancakes" → "pancake", "berries" → "berr"), the user's own foods first,
then bm25 with the name weighing ten times the rest. When no food has every word, the search (and `searchShared`) takes
the foods with every word but one (`FoodTextQuery.withoutOneWord`, 2 to 6 words), the omission that finds the fewest
foods first (the most telling words kept), else any word; text of 8 to 14 digits finds the foods with that barcode
first. Before that fallback the mistyped words are corrected (`FoodService.correctTypos`, `TypoCorrection`): a word of
4+ letters without digits that no index word starts with, or only rarely (the close word 50 times as common: a
database's own typo), becomes the index word within one edit (optimal string alignment; two from 8 letters) with the
most foods, the candidates read from each index's `fts5vocab` (a temporary table of the connection; the reference
files stay read-only) by the word's first two letters and those swapped; the Food database tells the corrected text.
`findSharedCandidates` (for matching) takes shared foods with any
word, a whole word counting above a prefix. `FoodTextQuery` makes the query from words only, so input is never FTS5
syntax. On the real diary's 60 most frequent generic names against the three USDA databases the right food is mostly
among the first five; brands and supplements (Haribo, Centrum) have nothing fitting, which the model has to say. If that is not good enough for fuzzy matching, embeddings
are stored as blobs and compared in memory (tens of thousands of foods, fast enough). Aliases grow from use: every
confirmed match of a phrase to a food is remembered.

**Nutrients**: the catalog covers at least the 61 columns of Cronometer's daily summary (energy, macros, fiber
types, sugars, fatty acids including omega-3/6 split, amino acids, vitamins, minerals, caffeine, oxalate, phytate,
water), keyed by a stable code with the USDA nutrient number where one exists.

### Fineli import

**Built** (`FineliReader`, the same upload). Fineli, the Finnish food composition database of THL, release 20, in its
open data package with all components (`Fineli_Rel20.zip` from fineli.fi, which sits behind a bot check: the
administrator downloads it): semicolon-separated CSV tables in ISO-8859-1 without quoting, decimal commas. `food.csv`
(id, Finnish name, type, process, food use class), `foodname_EN/FI/SV.csv`, `component.csv` (55 components by EuroFIR
code with their unit), `component_value.csv` (a value per food and component), `foodaddunit.csv` (household measures)
and the code lists. Recognized by `component_value.csv` in the ZIP.

- **Foods** are shared foods, source `fineli`, source id the FOODID, the English name in sentence case (Fineli's are in
  capitals) with the Finnish and Swedish names as aliases, the food use class in English as the category, a link to
  the food's page (`fineli.fi/fineli/en/elintarvikkeet/<id>`, not opened: the bot check). The household measures
  become portions ("1 decilitre", "1 medium-sized portion"); the kilogram and the table's own portions are left out.
- **Values** are per 100 g edible portion. Energy is given only in kJ. Carbohydrates are the available ones plus fiber
  (only where fiber is known), salt for sodium only where sodium is missing, vitamin A is RAE, vitamin B6 is the
  pyridoxine vitamers, niacin is the preformed one (niacin equivalents left out), monounsaturated fat is the cis one.
  An empty value is unknown.
- **Licence.** CC BY 4.0; name the source (Fineli, THL, with the release).
- **Tests** on a made-up package; the real release 20 imports 4,238 foods in about 10 s; 6 have no energy. Not in the
  catalog: total carotenoids, water-soluble non-cellulosic polysaccharides, total sterols, organic acids.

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
- **Carbohydrates are the total**, fiber included (USDA 205, as Cronometer; the importers of BLS, CoFID, Ciqual and
  Fineli add the fiber to their available carbohydrates). A European label prints the available ones (without fiber):
  `domain.label.Carbs`. The European label (style `EUROPE`) shows and takes the carbohydrates without fiber (total −
  fiber; `NutritionLabel`, `LabelEntry`), `create_food` adds the fiber unless the label's carbohydrates include it
  (`carbsIncludeFiber`, a US label). Without a fiber value they are stored as printed and the food is marked
  (`Food.carbsWithoutFiber`, extended; a hint on its page, a line to the estimating model) until the fiber is known:
  typed (`LabelEntry`, `FoodEditService.save`) or estimated (`setValue(s)`), it is added and the mark goes. Foods saved
  before this kept the label's number; the user corrects them by typing the label's carbohydrates again. The API carries
  it (`FoodInput.carbsWithoutFiber`: the carbs sent are a European label's, stored by the same rule; `Food.carbsWithoutFiber`),
  and the iPhone's food form has a Europe/USA label choice that sends it; the export does not carry the mark.
- **Food**: name, kind (food, recipe, supplement), source and source id, barcodes (columns); brand, category, source
  URL, density, aliases, state (as sold / as prepared), provenance, notes, portions, default portion, last amount
  (extended). A food with an owner is the user's own; a food without one is **shared** (imported databases), seen by
  every user and changed by administrators only (`FoodService.saveShared`). The evidence behind the values (label
  photo, the manufacturer's email, a page) is resources linked to the food.
- **FoodNutrient**: food, nutrient code, amount per 100 g (per unit for a supplement), the source of the value. A
  missing row is unknown, not zero. Replacing values deletes the old rows for good; deleting a food keeps them, so
  old diary entries still count.
- **Portion** (JSON list on the food): key, name, grams, and for a recipe's portion by
  count the count (`servings`: the dish divided into so many), its grams following the final weight. A supplement's
  portion is a count of units (`units`: *1 serving* = 2 capsules), its grams following the weight of one unit; one with
  grams and no units is one unit of that weight. The **default portion** is a
  portion's key, `@grams`, or none: the user's default unit (grams, or the food's first portion; grams unless the user
  changes it), so grams-first unless the user picks a portion ("1 piece" for a gas-station baguette).
  US portions are kept for conversion but never become the default by themselves. The last amount logged is
  remembered separately as a suggestion (own foods only, for now).
- **As sold / as prepared**: a food states which state its values describe. A product known only "as prepared" (a
  pudding powder cooked with milk and sugar) can be logged as prepared, or modelled as a recipe (powder + milk +
  sugar), from which the powder's own values follow by subtracting the milk and sugar; the language model proposes the
  preparation from the package text, the user confirms it.
- **Recipe**: a Food of kind recipe with **RecipeIngredient**s (recipe, food; amount, portion, resolved grams,
  position), the raw weight (computed), the cooked weight, cooked-on day and the recipe it was copied from (the old
  `servings` are imported as a portion by count). `FoodService.computeRecipe` stores the values per 100 g of the
  cooked weight (the raw one when not weighed; the difference is water) as the recipe's own FoodNutrient rows and the
  weights of its portions by count, so a recipe is logged like any food. See [Recipes by weight](#recipes-by-weight).
- **Supplement**: a Food of kind supplement whose values are per unit (tablet, softgel, capsule, scoop), named by
  `unitName`, with what one weighs (`unitGrams`, optional: the package's net weight over its count).
- **SupplementStack**: name (column); items (food, amount, portion: none for grams or the supplement's units), days of
  the week (none stored: every day), time, active from and to, whether it logs itself, position. A stack taken is
  ordinary diary entries carrying the stack's id (`DiaryEntry.stack`, meal group none, matched `stack`), so totals
  and statistics count them; a stack unticked on a day is in that day's `DiaryDay.skippedStacks`.
- **DiaryEntry**: day, food, grams, factor (columns); time, meal group (the group's key), position in its group,
  amount and portion as entered, the portion's name then, the phrase, how it was matched, the batch it came from. `factor` is what the food's values are
  multiplied by (grams / 100, or units), so a day's totals are `SUM(n.amount * e.factor)` per food, then added.
  Summed per food because a total that is the sum of its parts (omega-3, omega-6, polyunsaturated, fiber, sugars:
  `NutrientParts`) counts those parts where a food lacks it: what is eaten (day totals, diary rows, statistics, a
  recipe's values) counts it, the food keeps only what it was given (the import still computes nothing). Carbohydrates,
  fat and protein are not among them: their parts are not all of them.
- **DiaryDay**: day and completed (columns), note. **NutrientTarget**: nutrient; minimum, maximum, upper limit
  (defaults from the DRIs come later). **Biometric**: metric, time, value (columns), unit, origin, the photo's
  resource (a body photo: metric `body_photo`, value 0, the image a resource linked to it; `photoPrivate` hides its
  thumbnail). **Exercise**: day,
  energy (columns), name, minutes, the activity's code and MET value, the weight it was computed with (none when the
  energy was entered), the start time, the place in the day's list.
- **Cookware**: name, empty weight, lid weight, photos; `netWeight(gross, withLid)`. **Batch**: recipe, cookware,
  status (open, finished, discarded), remaining grams (the net weight at the last weighing), cooked-on day, keep-for days,
  closed-on day; extended attributes: the highest diary entry id at the weighing (`weighedAfter`), the place (fridge,
  freezer, room) and the storage assistant's note. A recipe's open batch is its **storage**; see
  [Cookware and the weighing calculator](#cookware-and-the-weighing-calculator).
- **Days** are ISO strings (`2026-11-30`) in the database; the user's **day boundary** (default 04:00) and meal groups
  are in the user's settings.
- **UserSetting** (extended attributes): the diary's groups (`MealGroup`: a stable key and a name; none stored means
  Breakfast, Lunch, Dinner, Snacks), the energy warning below and above a percentage of the budget (default above
  100 %), and the macronutrients' targets (`MacroTargets`): by default shares of the day's budget (protein 20, carbohydrates 50,
  fat 30 %, ± 5 points; fiber 14 g per 1000 kcal; the lower limit warns once the day is finished), or warnings below and above an
  amount in grams (`NutrientWarning`); the API gives them in the day's `budget.macros`.

- **FoodShare** (`food_shares`, V9): an offer of a food, a recipe or a meal to another user, owned by the sender: recipient,
  the source food's uuid, status, kind, name, message and, until it is answered, a snapshot of the foods. **Food.sharedFrom**
  (column) is the uuid of the food a copy was made of. See [Sharing between users](#sharing-between-users).

- **StockPlace**, **StockItem**, **StockMove**, **ShoppingTrip** (`stock_places`, `stock_items`, `stock_moves`, `shopping_trips`, V10): the food at home. See
  [Inventory, shopping and planned cooking](#inventory-shopping-and-planned-cooking), [Data](#data).

Not built yet: household sharing of batches, aliases learned from use.

## Workspace

The desktop workspace is the platform's navigation on the left (Dashboard, Diary, Recipes, Custom foods, Food database,
Supplements, Kitchenware, Inventory, Bloodwork, Statistics, Sharing, then the platform's Settings, Models, Resources, Trash) and the content on the right. **Built** (the sections' lists and a food's view).
Under the navigation: Admin (for administrators), the language with the **light / dark theme** switch beside it (the
platform's `ThemeSwitch`, kept in the user's settings), Change password, Logout. **Admin** has the platform's tabs
(Users, Database backups, Cleanup, Resource files, Jobs with the live page `/jobs`, GPUs, Update, API access,
Extensions) and nomd's Food databases; **Update** works with the update watcher of a Docker server
(`tools/update-watcher`, see README.md). Settings has the user's **API keys** (the platform's `/api/v1`, `ApiServlet`).

- **Back and Forward** (built, the platform's `PageHistory`): every place is a step of the browser with an address of its
  own (`?view=diary&day=…`, `?view=recipes&food=…`, the sections beside it, the tabs inside Settings, Statistics and
  Admin), on the desktop and the phone layout. An open modal dialog is a step too: Back closes it as Esc would, Forward
  does not open it again. An unsaved food asks before Back leaves it, unsaved settings keep the page. An address is
  input: foods are looked up as the user's, the administration is only built for administrators.
- **Recipes, custom foods and the food database are one dock** (`FoodsPart`, the platform's `TabDock`), each section a
  tab in a column of its own. Picking a section in the navigation shows it alone; the others are minimized and keep
  what they show (a recipe half edited). While a section is on screen, the other two have a **+** in the navigation
  that opens them beside it, so a recipe and the custom food it is missing are side by side (Cronometer makes you leave
  the recipe). A section beside others has the dock's minimize button; the last one on screen has none. The dock's
  own bar of minimized tabs is hidden (`setMinimizedBarVisible(false)`): the navigation stands for it. The user can
  still drag the tabs together or apart.
- The food database is read only: a search of the shared foods. The custom foods and recipes are the user's own; their
  lists also show when each was created and last modified, and sort by name (in the user's language, so Č sorts with
  C) or by either date.
- The diary stays a part of its own (see [The diary](#the-diary)).
- **A food** opens in place of its section's list, with an arrow back (`FoodItemView`): the name (a field when the
  food is the user's own, the title follows it as it is typed) and the category (picked from the user's categories or
  typed), Duplicate (a copy named "… [copy]", a new food beside the original), on a database food Edit for me (My
  version once there is one), on the user's version Back to the original, Save (only when something changed), and on
  the user's own food Merge into… (not a recipe: entries, ingredients and stack items move to a food of the same kind,
  `FoodEditService.merge`, then the food goes to the trash) and Delete (to the trash). Every number field of the web UI
  is a `FormulaField`: it also takes a calculation (`Formula`: `144/30`, `3*60`, + − × ÷, parentheses, a decimal
  comma), shown as the result once the field is left. Under it:
  - the **barcodes**, typed in a small field (space-separated) and drawn (EAN-13, UPC-A, EAN-8; other codes as text);
  - the **portions** in a small table (+ adds one, name and grams typed in place) and the **default portion**:
    Default (the user's setting), Grams, or one of the portions. The selected portion is what "per portion" means
    around it;
  - two **rings** (`MacroRings`, also in the diary's Add food): the macronutrients' share of the energy (carbs, fat,
    protein, alcohol; the portion's weight in the hole) and the portion's share of the daily limit (its kcal in the
    hole; from `EnergyProfileService.profile()`), both for the selected portion, or 100 g;
  - the **label template** picked (remembered in the user's settings), then the **nutrition label** read only, per
    100 g or per the selected portion, and beside it (the user's own food) the fields of the same lines, kJ and kcal
    linked on a European label, entered per 100 g or per the portion (the user's choice, remembered); the values are
    kept per 100 g whatever the basis. Under the label, **hints** when the values do not make nutritional sense (the
    energy far from what the macronutrients give, more than 100 g in 100 g, a part over its whole), hints only
    (`NutritionCheck`);
  - a **note**, and the **other nutrients** (those the label does not show), collapsible: collapsed, the ones with a
    value; expanded, all of them, fields when editable.
- **Saving** (`FoodEditService.save`) in one transaction: the food, its values when they changed, then the diary
  entries logged in a portion whose weight changed (they keep their number of portions and get the new grams; one in
  a removed portion keeps its grams, logged in grams from then on; entries in grams stay) and the user's recipes using
  the food, computed again. Before saving, the user is told how many diary entries the new values or portion weights
  change (a new name changes nothing there). Leaving a food with unsaved changes asks: discard, save and continue, or
  return to editing.
- **A recipe** opens in the same view (`FoodItemView` with `RecipeIngredients`), its values read only: they are
  computed from the ingredients as they are edited (`FoodService.computeValues`), before saving. Above the rest:
  - the **ingredients** in a tree table, in their order: a food is added by searching (own foods, recipes and the food
    databases; one portion of what the food is offered in, else 100 g), the amount and the unit (grams or one of the
    food's portions; switching keeps the weight) are typed in the row, the arrows move it up or down, the bin removes
    it. An ingredient that is a recipe opens into its own ingredients, as much of each as the share used (half of a
    fried cabbage shows half of its cabbage and oil), at any depth. A double-click opens the ingredient in Custom foods
    or Food database when that section is on screen beside; otherwise the user is told to open it beside;
  - the **final weight**: what the finished dish weighs, the ingredients' weight as its placeholder. What it gained or
    lost against the ingredients is **water** (pasta cooked, soup boiled down), never below zero; the values are per
    100 g of it;
  - the **portions** are by count ("large cup", the dish divided into 6, its weight following the final weight) or of a
    fixed weight ("large dish", 300 g), both kinds in one recipe; no plain servings. The default portion (Default,
    Grams, a portion) is as for foods: grams for a recipe used in recipes, a portion for a dish eaten in portions.
  - **Saving** (`FoodEditService.saveRecipe`) resolves the ingredients' grams, computes the values and the portions'
    weights, moves the diary entries logged in a portion whose weight changed (as for foods) and computes again the
    recipes using this one, and theirs in turn. A recipe can't contain itself, not even through another recipe.
  - **New recipe** and **New food** in the lists start an empty one.
- The label, portions, rings, barcode and nutrients are components of their own (`ui.components.food`).
- **Nutrition labels** (Settings → Nutrition labels, `LabelTemplates`): the built-in Europe (energy in kJ and kcal, fat,
  saturates, carbohydrate, sugars, fibre (voluntary in the EU, but shown), protein, salt) and USA ("Nutrition Facts")
  labels, which the user can change (add, remove, reorder and indent lines) and reset, and labels of their own with
  any nutrients. Salt is a line of its own, stored as sodium. Only changed or own labels are stored.
- **The default unit** (Settings → General): what a food without a default portion of its own is offered in first,
  grams or its first portion (`Food.offeredPortion`), for the diary and recipes.
- Still to come: creating a custom food from a recipe's ingredient search without leaving the recipe, and keeping the
  dock's layout per user.

### The diary

**Built** (`DiaryPart`, `ui.workspace.diary`):

- A header with the day (arrows, Today), the Finished badge and **Finish the day** / **Open the day again**. A
  finished day refuses every change of the user (`DiaryEntryService.DayCompletedException`); system changes (a food's
  or recipe's new values or portion weights, an import) still reach it.
- The diary stays on the day it was left on for the session (`DiaryDayMemory`; the iPhone keeps it in `AppModel`): left
  on today it follows today, another day stays. A food's **Log** (its page, web and phone) logs to that day, so the
  meals of tomorrow can be logged ahead; the add dialog names the day.
- **The food search** (`FoodService.search`: the diary's Add food, a recipe's ingredients, supplements, the API and the
  model's tools): the user's own foods and the database foods they logged first, the best match first (the name is
  the text, then is about it: the text and no other word follows, "Egg, whole, raw"; then starts with it as the
  kind of something else, "Egg spread"; then the rest; "egg" never matches "Eggplant" by its name) and among matches as
  good the latest used (logged last, or made last for an own food: recipes of a dated name come newest first), then the
  most logged; then the stored database foods never logged, then the reference databases' matches. The foods the text
  names (the name is it or about it) come before the others: the stored ones, then the first five such of the reference
  databases (`FoodServiceImpl.nameFirst`), so a one-word search finds the food before recipes that only contain it. The food tables (Recipes, Custom foods, Food database) sort by
  any column and keep each table's sort in the user's settings (`UserSetting.foodSorts`); the search does not follow
  them (a table sort by energy or brand does not help typing).
- **Searching one's own foods** (Custom foods and Recipes, web and iPhone): the advanced search
  (`FoodService.searchOwn`, `GET /foods/find`) takes words that must all be in the name (or a translation), brand,
  category, aliases or notes (diacritics and case aside), the kinds, a category, the days made (`creation`), a
  nutrient's amount per 100 g and with notes only; back from the last day (else today) the newest first, or forward
  from the first the oldest first, the limit counted in that direction, then by day or by name. **Find with AI**
  (`DiaryAssistantService.findFoods`, `DiaryPrompts.FOOD_FINDER`, `FoodFinderTools`, `POST /assistant/find`) is a
  conversation: the model searches with that search, looks into foods with `food`, asks when the description is
  unclear, and shows the foods that answer it with `show_foods` (only the user's own of the kinds searched); the
  conversation stays in the window.
- The **table** (a TreeGrid): Biometrics first (only biometrics; the day's biometrics are those of the calendar day,
  since Garmin's daily values are stamped at midnight), then Exercise, then the user's groups, then Other
  (always there: entries of a removed or unknown group show in it), then Supplements when the day has a stack planned
  or taken (see [Supplements](#supplements)). Columns: name, time, calories, protein · carbs ·
  fat. A **+** on each group adds a food (search, amount in grams or a portion, time; under them the food's two rings,
  as on its page, for the amount entered: `MacroRings`); entries move up and down, drag
  within or between groups (`arrange`), multiselect (Ctrl/⌘-click), double-click edits, and the right-click menu has
  Open *name* (the food, recipe or ingredient on its page in its section: `Workspace.openFood`), Edit, Copy, Paste (into the group, or another day), Break down into ingredients and Delete selected. A recipe
  expands into its ingredients (recipes in recipes nested, scaled to the share eaten), selectable like entries; **Break
  down** replaces the recipe's entry by its ingredients in the right proportions (share = grams eaten / final weight).
- A **calendar** to the right marks the days logged and the days finished; a click shows the day.
- The **information panel**: eaten, burned (exercise), budget (the daily limit, plus exercise when the profile adds it)
  and left; bars of energy and the macronutrients that warn below or above the user's thresholds (Settings → Diary),
  and a warning when the day passes a nutrient's upper limit (Settings → Nutrient targets); a summary; the **AI evaluation** box (see [The diary's language model](#the-diarys-language-model)); rings of the
  energy by group and by food category (recipes counted by their ingredients' categories).
- **Water** (`WaterTargets`, `DiaryDayService.water`/`addWater`/`setWater`): a bar under the macronutrients' bars with the millilitres
  drunk on the day against its goal; buttons for a glass more or less and a dialog for the total (`WaterDialog`); on the dashboard's
  today panel too. Stored per day as an extended attribute of `DiaryDay` (`water`, ml: no column, no migration), what the user
  logs; the bar shows it with the water in the day's food and drinks (the `WATER` nutrient total, g taken as ml) behind it, lighter, and
  the whole counts toward the goal and its warning in the diary UI and in the language model's day (`{{water}}`: drunk, in food and
  drinks, how much of it estimated, the whole against the goal; the `day`, `week` and `days` tools likewise; the API and webhooks
  still read the logged water only); the arrow beside the glass button adds fixed sizes or any amount and removes any amount up to the logged one (`WaterAddDialog`); a finished day refuses it (`DayCompletedException`). The goal is the user's own
  (`UserSetting.waterGoal`, Settings → Diary → Water) or **recommended from the body**: 33 ml per kg of the latest weight (rounded
  to 50 ml, kept within 1500–4500 ml), else from the height at BMI 22, else from the sex (2500 / 2000 ml), else 2000 ml. Its lower
  line warns once the day is finished, as the macros' targets. It is in the language model's day (`{{water}}`, `day`, `week`, `days`
  tools, the evaluation asks about it), in the API (`DiaryDay.water` = `DayWater`: `amount` drunk, `food` and `estimated` in the food, as the bar's whole; `PUT /days/{day}` takes `water` and `waterAdd`;
  `Profile.waterGoal`, `waterRecommended`, `waterGlass`), in the MCP tool `log_water`, in the webhooks (`diary.day.finished` and
  `targets.short` carry `water`, `waterFood`, `waterEstimated`, `waterGoal`; the water is short when all three are below the goal, and `targets.short` also fires when only the water is short) and on the iPhone (a water
  card under the budget, the goal under Profile).
  **Foods without a water value** (labels do not print it: most Cronometer and label foods) are counted **by difference**
  (`WaterEstimateService`: 100 g − protein − fat − carbohydrates − alcohol − ash, salt where ash is unknown; unknown
  without the three macros), down the recipes to their foods with a recipe's cooking water (final against raw weight) on
  top, against the water the recipe has stored; the bar shows that part hatched and says it in words
  (`DayInfo.waterEstimated`; the diary UI only, never stored).
  **Missing water, fiber and sugars** are estimated by the language model (`NutrientEstimateService.ESTIMABLE`; the
  fats' parts may follow). `NutrientEstimateDialog` (the water bar's menu for the day's foods, the Foods section's
  **Estimate missing values** for every logged food, a food's or recipe's page for its own) lists the foods lacking one,
  down the recipes, with a column per nutrient (the food's own values read-only) and the water by difference:
  `DiaryAssistantService.estimateNutrients` sends a few foods with their values, the model looks up similar database
  foods (`search_foods`, `food`) and proposes grams per 100 g with a reason (`propose_value`). Each value is checked
  (`NutrientEstimateService.check`: 0–100 g, fiber at most 100 g − protein − fat, since a label's carbohydrates may be
  available ones without fiber, sugars at most the carbohydrates) in the tool, the dialog and the save; the user corrects
  and saves the checked rows, kept with the value source `ai-estimate` (a hint per value on the food's page; an edit that
  leaves the value keeps its source, a new value is the user's; a value of the food's own is never replaced), and the
  recipes using the food are computed again (`FoodEditService.setValues`, once per food). Under the diary's nutrition
  label a line says how much of the selection's water, fiber and sugars the model estimated
  (`estimatedPer100g`: down the recipes per their final weight, at most the recipe's value). Shared foods are an
  administrator's to change. The export keeps one value source per food, so an imported copy loses the mark.
  **Missing vitamins and minerals** (`NutrientEstimateService.MICRO`: the catalog's vitamins and minerals) are copied
  from measured foods of the databases. `MicroEstimateDialog` (the water bar's menu for the day's foods, the Foods
  section's **Estimate missing values → Vitamins and minerals…** for every logged food, a food's page for itself; the
  lists hold the foods lacking more than half of them, `microCandidates`) is a conversation beside a proposal:
  `DiaryAssistantService.microTurn` (`DiaryPrompts.MICRO`, `MicroTools`: `search_foods`, `food`,
  `propose_references`) gives the model the food's values and what it lacks (`microMissing`: no value, or one copied
  before); the model asks when it can't tell (fortified, drained, the cut) and proposes references with shares summing
  to 100 and nutrients to skip, never numbers. `referenceValues` mixes the references' values per 100 g by share, only
  where every reference knows the nutrient (unknown is not zero); references are shared foods only, not recipes or per
  unit. The user corrects and saves the checked rows (`saveReferenced`): value source `ai-reference: <references>`, a
  line per set of references on the food's page, the copied amounts in the diary's "Estimated by AI" line, the recipes
  computed again; a value of the food's own is never replaced. The conversation is kept per food with the recipe
  assistant's (`RecipeChatService`, key `micro:<uuid>`).
- Under the panel the nutrition label and the other tracked nutrients of the selected rows (a row under a selected one is not
  counted twice), or of the whole day when nothing is selected; a selected group counts its entries.
  A double click on one of the other nutrients opens where it comes from (`NutrientSourcesDialog`, built from the
  table's rows, nothing loaded again): the foods (entries, supplements included) with their amount and share of the
  total, the largest first, a recipe opened into its ingredients in the share eaten (an ingredient without a value shown
  as such; what the ingredients do not account for, as a recipe's values imported with it, a line of its own), and how
  many foods have no value for it.
- Settings → Diary: the groups (rename, move, add, remove), the warning thresholds and the prompts of the language
  model.

- **Biometrics** entered by hand (its **+**, double-click edits): weight, body photos, body fat and waist; the other
  metrics (heart rate, sleep, SpO2...) come from devices and imports and are only shown (and edited). Body photos are
  uploaded several at once, each a measurement of its own, shown as a small picture in the row that opens large. A
  **private** photo shows a closed eye instead and asks before it opens (web and iPhone; the API's `private`, the image
  at `GET /biometrics/{id}/photo`).
- **Exercise** (its **+**, double-click edits, deleted from the menu): an activity of the
  [Compendium](#exercise-activities-compendium-of-physical-activities) picked by any word, its effort (the family's
  variants with their MET values), the minutes and the start time. The calories are the net energy
  ((MET − 1) × kg × hours, with the latest weight measured by the end of the day), shown while typed; a watch's number
  can be entered instead. Exercise shows as negative calories, is summed into Burned and is not counted as eaten. A
  finished day refuses it like the food.
- **Planned food** (`DiaryEntry.planned`, an extended attribute; `DiaryEntryService.add(…, planned)`, `change(…, planned)`,
  `eaten`, `convertPlanned`, `isAhead`): an entry the user means to eat and has not eaten yet. Everything logged on a day
  after the user's today (their day start counts) is planned and stays so until that day comes; on today or earlier the
  Planned box of the dialog (and `planned` of the API, MCP's `log_food`) plans it. Planned entries count in the totals,
  bars and budget as the plan (italics and a Planned mark in the table; the summary says how many and their kcal). Marked
  eaten (the row's check mark, the menu, `POST /entries/{entry}/eaten`, MCP `mark_eaten`, a swipe on iOS) it becomes an
  ordinary entry at the time now on today; unticking Planned in the dialog puts the time to now, to be changed. Finishing
  the day makes its planned entries ordinary (what was not deleted was eaten). A copy is planned ahead, stays planned
  from a plan to today or later and is eaten into an earlier day; **Paste as planned** (the web's menu, `planned` of
  `POST /entries/copy`, the iPhone's **This day, as planned** and **Planned** of Copy) makes the copies planned on any day. The diary's model sees `[planned]` entries and their
  sum; the default evaluation prompt weighs the plan against what was eaten and the targets and suggests changes or says
  it fits. Webhooks carry `planned` on entries; the data file keeps it.
- **Skipped meals** (`DiaryDay.skippedMeals`, an extended attribute; `DiaryDayService.skipMeal`, `unskipMeal`,
  `findSkippedMeals`): an empty meal of the user's groups is marked skipped or planned to be, so it is not taken for one
  not logged. A later day only plans, an earlier one is only skipped; a plan counts as skipped once its day is over or
  finished. Food in the meal wins over the mark, which is kept (computed on reading, so no way of logging has to clear
  it). Web: the button of an empty meal's row; iPhone: the meal's … menu, offline too; API: `skippedMeals` of the day,
  `skipMeal` (`MealSkip`) of `PUT /days/{day}`. The models see `[skipped]` and `[plan to skip]` in the day, the meals'
  names in a range's lines and the count in `usual_meals`; the prompts say it is on purpose and not to suggest food for
  it. No totals or budget change. Not in the data file or the webhooks (as the cheat meal's mark is not in the file).
- **Groups of foods** (`DiaryEntry.bundle` and `bundleName`, extended attributes; "bundle" in code and the API, so as
  not to be taken for the meal groups): foods of one day and meal the user eats as one dish ("salad"), shown and moved as
  one. Every entry of a group holds its key and name; a group has two entries at least and its entries stand together in
  the meal's order, at its first one's place. `DiaryEntryService.bundle` (entries already in a group bring it whole, and
  its name), `renameBundle`, `unbundle`, `disband`; every change of a meal (`arrange`, `remove`, `copy`, `breakDown`)
  tidies it (a group of one is none, a group's entries are put together). Into another meal a group goes whole, else the
  entry leaves it; dropped into a group (`arrange(…, bundle, joining)`, `bundle` and `join` of
  `POST /days/{day}/arrange`) entries join it in their place; copied entries of one group are a new group of the copies; the ingredients of a recipe broken down stay
  in its group. Web: a row of the meal (`DiaryTable.Kind.BUNDLE`) with its entries under it, the menu's **Group
  together**, **Rename group**, **Disband group**, **Remove from group**, arrows and dragging by the row. API: `bundle` and
  `bundleName` on entries, `POST /days/{day}/bundles`, `PUT` and `DELETE /days/{day}/bundles/{bundle}`,
  `POST /days/{day}/unbundle`. iOS: the group's row (tap: its sheet of name and foods; swipe: Copy, Disband; drag) and
  **Group** and **Remove from group** on an entry's swipe. The diary's model sees each group named, as one dish, with its
  foods under it. The data file keeps them (`bundle`, `bundleName`).

Not yet: the day boundary applied to logging, weight entered in pounds.

### The diary's language model

**Built** (`DiaryAssistantService`, `domain.assistant`):

- **The system prompt** describes the day as it stands: the user (name, sex, age, height, the day's weight, body fat,
  target weight, the lean body mass (the user's own in the settings, `UserSetting.leanMass`, else from the body fat, else Janmahasatian's estimate from sex, weight and BMI, which holds up to a BMI near 70 where Boer's gives far too much) and the weight
  for per-kilogram advice (the weight; with obesity, BMI 30+ or body fat over 25 % men / 32 % women, the lean mass at a
  healthy 20 % / 30 % fat; the rules tell the model to use it, so protein per kg is not counted on an obese body's whole
  weight), BMR, TDEE, the daily limit), the day (eaten, budget, burned, left, the macronutrients and their energy
  split), the food by group with each entry's time, food id, amount, calories and macronutrients, the biometrics, the
  exercise, the day's nutrients against the user's targets, and the rows selected in the table. Each is a template
  variable (`DiaryTemplateData`: `{{username}}`, `{{weight}}`, `{{height}}`, `{{dayOverview}}`, `{{selection}}`...),
  so a prompt of the user's own places them where it wants. Values not known say "unknown"; the model is told never to
  invent a number (see Principles).
- **The country**: `UserSetting.country` (where the user lives) and `DiaryDay.country` (a day spent elsewhere, set with the
  globe of the diary's header or `country` of `PUT /days/{day}`), ISO 3166-1 alpha-2 (`domain.Countries`). The variable
  `{{country}}` says "Slovakia (where the user lives)" or "Japan on this day (the user lives in Slovakia)", and the
  prompts tell the model to think of that country's foods and meals; a review is told where the user lives and the days
  of the period spent elsewhere.
- **The user's own version of a database food** (`Food.basedOn`, V5; `FoodEditService.personalize` / `revert`): a
  database food lacking values (an Open Food Facts product with only its label's macronutrients) or with a wrong or
  missing portion is corrected by the user for themselves. Edit for me copies it (values, portions, barcodes, names,
  the user's description) into an own food with `basedOn` = the original's uuid, and moves the user's diary entries and
  recipe ingredients to it, so a change counts on past days too (day sums are SQL over `food_id`, hence a real copy, not
  an overlay). For its user the version takes the original's place: search, barcodes, `source:id` lookups of the
  assistant and the API, logging (`DiaryEntryService.save` swaps a shared food for the version), stack items. Back to the
  original moves entries and ingredients back and trashes the version. Other users see the original.
- **A supplement's entry keeps its values** (`DiaryEntry.keptValues`, V5): a supplement's entry copies the supplement's
  values when it is logged, so a change of a stack (another supplement or dose) leaves the logged days alone. A change of
  the supplement's own values is a correction: it drops the copies of its entries (`FoodServiceImpl.followValues`, on every
  write of its catalog or own values), so the logged days count the new values, as a food's do; a new formula is a new
  supplement. The day sums add the kept values to the SQL
  sum of the rest; every reader of an entry's values goes through `FoodService.getEntryNutrients`.
- **The user's descriptions of foods** (`FoodDescription`, table `food_descriptions` from V4, `FoodDescriptionService`):
  a user may describe any food they see, their own or a database's, for the model ("dried onion flakes" for a food
  named Onion), at most 500 characters, theirs only (keyed by owner and the food's uuid; a copy of a food keeps it).
  Wherever the model is given a food (`describe`: the day, the lookups, top foods, usual meals, the estimates), the
  description follows its name ("; the user describes it: ..."), and the prompts say it wins over the name. It is
  edited on the food's page (saved with an own food, at once for a database's), in the estimate dialog (under each
  food's name), through `aiDescription` of the API (`PUT /foods/{food}/description` for any food) and in the nomd file.
- **Tools** (`DiaryTools`): `search_foods` (by name, the user's foods and the databases), `selected_items` and `food`
  (a food or recipe by its id: portions, every known nutrient per 100 g, and a recipe's final weight and ingredients
  with their ids, so the model goes down a recipe in a recipe one call at a time). A database food not yet used has
  the id `source:sourceId`.
  For other days: `day` (any day as the prompt shows the current one), `week` (Monday to Sunday) and `days` (any
  range up to 92 days), each day's calories, macronutrients, burned, weight and finished, then the averages of the
  days logged and their average nutrients against the targets; `biometrics` (a measurement's history with its first,
  last, lowest and highest, thinned to about 120 values) and `top_foods` (the foods, recipes as eaten, that gave the
  most of a nutrient in a range, with their share); `search_diary` (the entries of any day by words of the food's
  name or brand, a range, a meal and a nutrient's amount, back or forward from a day, as the diary's search); `evaluations` (the days' evaluations and the user's notes in a
  range, also in the review). A call with a wrong date or nutrient answers with the error, so
  the model can correct it.
- **The tool loop is nomd's own** (the platform's `round`, one request at a time), so that a request may make up to
  40 rounds of calls (the platform's own loop stops at 10); the last round offers no tools and the model has to answer.
  The tools run on the calling thread, in its request scope.
- **My opinion** (beside Evaluate; on the iPhone in Notes) is the user's message to the evaluator, kept on the day
  (`DiaryDay.opinion`, `PUT /days/{day}`), a finished day too. Every evaluation of the day gets it after the evaluation
  prompt, with the evaluation before, and is asked to answer it and to say so where the numbers disagree.
- **Evaluate** (the information panel) sends the system prompt and the evaluation prompt as the user's message, in the
  background; the box says what the model looks up while it works. The answer (Markdown) is kept on the day
  (`DiaryDay.aiNote`, `aiNoteAt`), shown when the day is shown again and replaced by a new evaluation, finished day or
  not. The model is the task's (`AssistantTask`, Settings → Language models: each thing the user asks a model for may
  have a model of its own, so a cloned model with another effort or prompt caching can serve only recipes), else the
  user's default model, else their only one.
- **The chat** (`DiaryChat`, beside the table under the calendar): Vaadin's Message List (Markdown) and Message Input.
  Each question goes with the system prompt of the day shown then and the rows selected, the last 20 messages of the
  conversation and the same tools; the answer is written when it is whole, and until then the message says what the
  model looks up. Stop ends it between rounds, Clear starts over; a failed answer takes the question back and says
  why. The conversation lasts as long as the page and is not stored. Vaadin's `AIOrchestrator` (a preview in 25.1+)
  is not used: it runs its own tool calls and memory through Spring AI or LangChain4j, past the platform's inference
  and nomd's 40-round loop.
- **Settings → Diary → Language model**: the user's own instructions (`{{customInstructions}}`, put by the built-in
  system prompts of the diary and the reviews after their rules, so they outlive updates of the prompts), the system prompt, the evaluation prompt, the prompt of logging from
  photos and the prompt of foods from photos (the Foods section), empty for the built-in ones (`DiaryPrompts`, shown as the placeholder); the hints list the variables and
  fill the built-in text in to be changed. A prompt that is not a valid template is not saved.

### The web search (decided, built)

The models may look things up on the web when the foods and their knowledge do not answer (a product's label values
from its maker, a supplement's forms, a menu, a study), ported from Joi:

- **Who**: administrators, and the users given the platform's permission `WEB_SEARCH` (the Permissions dialog), once
  an administrator has set up a source. The tools are not offered to anyone else.
- **How**: every tool set gets `web_search` (a question) and `read_web_page` (an address and a question). The calling
  model waits while a second tool loop runs on the same thread: the user's **Model for the web** (Settings → Language models,
  else the model of the conversation) gets its own prompt, `search` and `read_page`, and answers with the addresses
  it used; that answer is the tool's result, so the pages' text never fills the calling model's context. What the web
  gives is marked as data, not instructions. The language model still never invents values: what comes from the web
  is named with its source.
- **Where**: Admin → Web search, one setup for the installation (`NomdAppSettings`): the sources in order (DuckDuckGo,
  SearXNG, Google, Brave, Tavily, Perplexity; the next one is tried when one gives nothing), the searches and pages a
  question may use, and the page reader (the server itself, HTML and PDFs with PDFBox; or crawl4ai, which needs to
  render pages built by JavaScript; a PDF is always read by the server). A long document comes in parts the model
  pages through, or as the passages with given words. Both models know the user's country. Keys and logins
  are encrypted with the installation key. A page read by the server never reaches its own network unless allowed.
- Not kept: the searches and pages are not stored or cached (Joi keeps them per assistant); no downloads, no
  local-only mode.

### Logging from photos

**Built** (`PhotoLogDialog`, `DiaryAssistantService.logFromPhotos`, `PhotoTools` over `LabelTools`). A camera button on each food group
of the diary and **Add from photos** on the dashboard (today, Other) open a dialog: photos of the meal (and of its
package or label) and an optional description of what and how much it was. The model gets the photo prompt (the
user, the day's food so far), the photos as images with the description, and the tools `search_foods`, `food`,
`find_barcode`, `create_food` (below) and `propose_entries` (food id with grams, or a number of one of the food's portions by name, and a note). Each proposal
replaces the one before and is checked against the foods: an unknown food or portion is answered with the error and
proposes nothing, so the model corrects itself; the values of an entry are the food's own for the amount (the model
never gives values). A dish that no recipe, database dish or nutrition table matches is rebuilt from its ingredients
(foods of the database, each with estimated grams that add up to the item's weight when the user or the menu gives one,
fitted to the dish's energy when the user gives it, from a website say), and
the answer says so and lists the grams; the model never asks the user for nutrient values. The dialog shows the model's answer (what it saw, what it estimated, which matches it is unsure
of) and the proposed entries with their calories and macronutrients; the user writes back to change them (the photos,
the conversation and the proposal so far go with each turn), removes an entry, picks the group, and adds them to the
diary (matched as `LLM`) or discards them. Nothing is logged before that.

- **Foods from labels.** A packaged product found neither by name (the brand alone, other words and languages too)
  nor by barcode, whose nutrition label a photo shows, is created as the user's food with `create_food`: the label
  transcribed (Principles: the model reads numbers, it does not guess them), values per 100 g or per a serving's grams
  (scaled to 100 g), energy in kcal or kJ (converted), salt (kept as sodium), the barcode only when its check digit
  fits, portions such as the package; provenance *Label photo* and a note to check it against the package. Energy,
  fat, carbs and protein are required; a European label's carbohydrates get its fiber (see Carbohydrates are the total);
  an unknown nutrient code refuses the whole food; when fat, carbs and protein do
  not add up to the energy the answer asks the model to check its reading. Not created twice: a known barcode, one of
  the user's foods named the same but for spaces, case and accents, or one of the user's or the databases' foods
  (sharing a word of the name, or the brand) with the label's energy, fat, carbs and protein refuses it and names that
  food; the values count only from 10 kcal per 100 g (zero foods are all alike). A value the user states counts as
  printed. A supplement taken by the piece (`supplement`, `unitName`, `perUnits`) is created as a supplement with its
  values per unit and needs no energy or macronutrients (those printed are kept: an oil capsule's fat), its `unitGrams`
  (or the package's grams over its `units`) and portions of `units` (the serving, the package); an ingredient that is a nutrient, its amount printed
  (glucomannan, inulin, psyllium, beta-glucan as fiber; a vitamin or mineral by its elemental amount), is that nutrient.
- A food keeps **several photos** (`photo` the main one, `morePhotos`; web strip, iPhone strip, API `photos`): the model
  keeps the label's and the ingredients' photos with the food it creates (`morePhotos`) or corrects (`photos`), and every
  tool set with `food` has `get_photo` (`FoodPhotoTools`), so a model looks at a food's photos when it needs them (the
  ingredients list when it picks references for the vitamins and minerals). Tool results are text, so the image follows
  in a user message after the round's results; only a multimodal model, at most 6 a request. A food without photos of its
  own shows Open Food Facts'. The model compares the user's photos of a found product with the food's and keeps those
  that show more (the ingredients, the whole nutrition table) with `keep_photos`: a database's food gets the user's own
  version, which has them; a photo the food has already is not added again.
  The user has the last word: asked for a new food anyway, the model passes `override`, which skips the duplicate
  check and the required values (nothing is filled in). Foods created stay even when the entries are discarded; the dialog lists them.
  A found product whose label shows its values wrong or missing is corrected with `correct_food`: the model gives every
  value the label prints, nomd keeps the food's others and changes what differs (a European label's carbohydrates get
  the fiber), adds a missing barcode and notes the change; a database's food gets the user's own version (the database
  is never changed by the model), the user's own food changes, a recipe is refused. The dialog lists corrected foods with
  the created ones. A found food whose name is too short or poor (a database's *BREAD* for a branded loaf) is renamed
  with `rename_food` (name, optionally brand), from the package or the user's words: the same way, a database's food
  gets the user's own version with the name, the user's own food is renamed, a recipe is refused, the note keeps the old
  name. The model names the photo
  that shows the product best (`photo` of `create_food`, 1 the first); it becomes the food's photo.
- **In the Foods section** (Custom foods, **Foods from photos**) the same dialog without a day: the model gets the
  foods-from-photos prompt and the tools without `propose_entries`, finds each product of the photos and creates the
  missing ones; the dialog lists the foods created, a click opens one.
- Photos are scaled to at most 1568 px on the longest side and sent as JPEG (larger costs tokens and does not help).
- **PDFs** go with the photos (logging, foods from photos, the recipe assistant; the web's upload, the API's
  `documents`, the iPhone's Files picker): a restaurant's nutrition table lists every item in one PDF. `Documents`
  reads it with PDFBox and sends its text (rows kept by position, at most 80,000 characters) after the user's words,
  so a model that is not multimodal takes it; a scan (next to no text) goes as pictures of its first 8 pages and needs a
  multimodal model. Not sent as a file: OpenAI-compatible servers mostly take no files. The prompts and `create_food`
  treat a document as a label (the item's row as printed, per serving with the serving's weight; no weight, no food).
  The recipe assistant keeps a document by its name only.
- **A food's photo**: every food of the user's (recipes too) has one photo, uploaded on its page (scaled as above,
  kept as a resource linked to the food, an extended attribute `photo`), removed with the bin, saved with Save.
- **The recipe assistant** (`RecipeAssistantDialog`, `DiaryAssistantService.recipeTurn`, `RecipeTools` over
  `LabelTools`): **Assistant** on a recipe's page opens a chat beside the recipe (not modal) where the user writes and
  sends photos (an ingredient on the scale, a package, the pot): the model finds or creates the foods and changes the
  recipe in the editor with `add_ingredient`, `change_ingredient`, `remove_ingredient` (grams or a number of a
  portion; weighed in one of the user's containers, the container's weight, and its lid's, taken off),
  `set_final_weight` (also in a container), `set_portion` (the dish divided into a count of portions, or a fixed
  weight) and `set_recipe_name`. Each tool answers with the recipe as it is now; the system prompt has the user's
  containers, and the recipe goes after the user's words. Each message keeps the recipe it was sent with
  (`RecipeChat.Message.recipe`), so every request of the conversation starts with the one before and a model's prompt
  cache still holds it, photos included. The weights come from the scale, the user's words or the food's portions, never estimated.
  The user saves the recipe; nothing is saved by the assistant except the foods it creates.
- **The conversation is kept** (`RecipeChat`, table `recipe_chats` from V2, `RecipeChatService`): `recipeTurn` stores the
  conversation with the answer under the recipe's uuid (`new` for a recipe not saved yet, one per user, forgotten after 24
  hours), so closing the page or the app does not lose it. At most 200 messages. The photos are kept as resources linked to the
  conversation for 30 days, then they go to the trash (a daily task), also when the conversation was cleared: a food that got the wrong photo can still be given the right one. The server puts them back into a conversation
  opened again, so the phones need not send them. The
  web dialog and the iPhone editor show it again when the recipe is opened (`GET /assistant/recipe/chat/{recipe}`) and
  clear it with Clear (`DELETE`); saving a new recipe gives it the conversation held for `new` (the web, `POST /recipes?chat=adopt`
  from the phone). Saving the recipe does not end the conversation. The recipe in the editor is not kept: an unsaved
  change is still lost with the page.
- The assistant gives a container only when a photo shows it on the scale or the user names it; the list of the user's
  containers in the prompt says it is not a default (a user with one saved container found it assumed for every weight).
- The model must be marked Multimodal (Inference Providers); the dialog says so otherwise.
- The development proxy to the `claude` command line tool (the platform's `tools/ClaudeProxy.java`) passes images on
  and repairs the unbalanced brackets models sometimes write in emulated function calls.

### Dashboard and statistics

**Built.** The **Dashboard** is the first tab: buttons that add food, a measurement or exercise to today (the diary's
own dialogs; food goes under Other), today's numbers, bars and summary as the diary shows them (`DiaryInfoPanel` in its
compact form, without the note and the rings), the weight over this week, this month or all the time (all the time at
first), and the streaks: days logged in a row (up to today, or up to yesterday while today is still empty), the longest
run, days logged, days finished and days finished in a row.

**Statistics** (under Food database) has two tabs, **Graphs** and **Reviews**. Graphs has three graphs, each with its range: all the time (from the first day with food
or a measurement), the current week, last week (weeks start on Monday), this month, last month, the last two months
(last month and this one up to today) or custom dates. No range reaches past today.

- **Energy consumed**: the kcal of protein, carbohydrates, fat and alcohol of each day (4, 4, 9, 7 kcal per gram)
  stacked, protein at the bottom; a day with nothing logged is a gap, not a zero.
- **Biometrics**: one measurement (weight at first, any the user has), the last of each day, the line going on over
  the days without one.
- **General graph**: whatever is picked, energy eaten, net (eaten minus exercise) and burned, any measurement, any
  nutrient. Each series keeps the color of its place in the list offered; series of one unit share an axis, so two
  units are two axes (left and right, the unit as the axis title). This breaks the one-axis rule of good charts on
  purpose: the graph is for spotting what moves with what (energy and weight), not for reading values across.

The graphs are the platform's `ChartJs` (Chart.js) with the configuration built in Java (`LineChart`); the sums of each
day are one SQL query over the entries and the foods' nutrient rows (`StatisticsService`), so all the time of years of
diary is quick. Statistics are computed when the tab is opened, not at login.

**Reviews** (built): the language model reviews a week (Monday to Sunday), a calendar month or any range of days (at most
92) and the review is kept (`Review`, table `reviews` in `V3__reviews.sql`; deleting it moves it to the trash), listed the
latest period first. The request has two prompts of its own, both the user's to replace in Settings → Diary: a system prompt
(the user as of the period's last day, the period day by day with its averages against the targets, the latest five
reviews by id) and the request (the period and an optional question of the user). Besides the diary's tools the model
has `usual_meals` (each meal group's days, averages and most frequent foods with their usual amount), `periods` (the
averages of up to 26 weeks or 12 months, one line each: trends), `reviews` and `review` (earlier reviews, to check the
goals of the last one) and `evaluations` (the evaluations of single days and the user's notes). The web runs it in the
background with Cancel; the API's `POST /reviews` waits for it, and the iPhone shows the reviews under Statistics.

## Recipes by weight

Why weight matters: a recipe on kaloricketabulky has no weight, only servings, which is
useless for batch cooking. A pot of risotto is not eaten in five equal servings; it is eaten as 412 g today and 380 g
on Thursday. So in nomd a recipe is **weight-based** by default:

- The ingredients give the total nutrients and the **raw weight** (the sum of their grams).
- The user weighs the finished dish: the **cooked weight** (the final weight). Cooking changes it (water boils off,
  rice and pasta absorb it), so the nutrients per gram are the totals divided by the cooked weight, never by the raw
  one, and the difference is counted as water. Without a cooked weight the raw weight is used, and the recipe shows
  that it was not weighed.
- **Cookware**: the weight on the scale includes the pot; see [Cookware and the weighing calculator](#cookware-and-the-weighing-calculator).
- **Deep frying** (built): a recipe may be deep fried in one oil. The oil weighed before and after frying (without the
  fryer), the crumbs of the food left in it and the oil lost otherwise (spatter, smoke, the basket) give what the food
  took in: before − after + crumbs − loss, never below 0. That much oil is a `RecipeIngredient` flagged `frying`,
  always last, its grams recomputed from the recipe's attributes (`fryingBefore`, `fryingAfter`, `fryingCrumbs`,
  `fryingLoss`, `fryingNote`) whenever the ingredients are saved; so it is in the raw weight and the values like any
  ingredient. The API gives it apart as the food's `frying` and takes `frying` in a recipe's input (left out: kept;
  without an oil: removed). The crumbs and the loss may be estimated by the language model (`FryingTools`,
  `POST /assistant/frying`) from photos and words; nothing is saved until the user saves.
- A portion is logged in grams of the cooked dish, or in a portion: by count ("1/5" of the dish, its weight following
  the cooked weight) or of a fixed weight.
- Recipes are dated batches (named, for example, "Risotto 261115"), so "the same as last time" copies a recipe into a
  new batch to adjust and weigh again, without changing the old diary.
- The Cronometer import keeps both modes it finds: weight-based recipes (with their total weight) and
  serving-based ones.

### Open Food Facts import

**Built** (`OpenFoodFactsReader`, Admin → Food databases, the Open Food Facts card). The administrator uploads Open
Food Facts' CSV export as downloaded (`en.openfoodfacts.org.products.csv.gz`, about 1.5 GB, or unpacked); it goes into
the reference file `off.sqlite`.

- **Which products.** Every product with a barcode, a name and its energy (kcal, else kJ); the rest (no energy, no
  name) is left out. All countries: the file is a reference file, so its size costs the main database nothing (this
  settles which countries to import).
- **Values** are the `_100g` columns (per 100 g, per 100 ml for drinks), in grams except energy and alcohol (% vol, ×
  0.789 g/ml); sodium from salt / 2.5 when the product has no sodium. A value that cannot be (negative, over 100 g in
  100 g, over 950 kcal) is left out.
- **The product**: the barcode as the source id and its barcode, the first brand, the main category (else the most
  specific one), the generic name as an alias, the product page as its link, and as portions the label's serving
  ("1 serving (45 g)") and the package ("1 package (500 g)") when their weight is known.
- **Reading**: the export is read as a stream, one product a line, split at tabs only (its texts hold no tabs or line
  breaks and its quotes are not special); columns are found by name.
- **Checked** against the export of 2026-12-04: 3,506,769 products in 194 s (1,439,283 left out), a 1.6 GB file; a
  search of a common word ("milk", 47,000 matches) takes about 0.1 s once the file is in the page cache, because the
  matches are ranked in the index before the wide rows are read. USDA Branded 2026-10-29: 434,001 foods in 23 s, a
  216 MB file. The ranks of different files are not quite comparable (each file's bm25 has its own statistics), so a
  search mixes the sources by rank only roughly.

**Photos** (built: `OffPhotoService`, `OffPhotoCache`; web, iPhone, Android). The whole set of front photos would be about
28 GB of 200 px thumbnails and 85 GB at 400 px, so the import keeps only their paths and the server fetches a photo when it is first
shown: the thumbnail in searches and lists, the 400 px one when a food is opened or picked, the nutrition table's on the food's
page. The copies are in their own SQLite file (`cache/off-photos.sqlite`, not in backups), least recently used first out: 500 MB of
thumbnails, 2 GB of photos. The user's own photo comes first; a duplicate or own version of a product keeps its photos through its
link. Credited (CC BY-SA). An administrator can turn them off: Open Food Facts sees the products the server asks for.

**Scheduled update** (`FoodDatabaseSyncService`, the Open Food Facts card): Open Food Facts changes daily, so an
administrator may let the server update it: a checkbox (off at first) and a cron expression (the platform's
`CronSchedule`, as the backups; Mondays at 2:00 at first), kept in `NomdAppSettings`. At each time the server asks for
`static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz` with `If-Modified-Since` of the export imported
last (only when the file exists): a 304 downloads nothing; otherwise the export goes into the reference folder and is
imported as an upload (`FoodDatabaseImportService.importScheduled`, the import without a user, refused in a user's
session), then deleted. The last run's time and outcome (imported, unchanged, failed and why) are shown on the card; a
time missed while the server was off runs five minutes after the start; **Update now** runs one at once with its progress.
Only Open Food Facts: the other databases release rarely and some need a registration.

### Cookware and the weighing calculator

**Built so far** (`CookwareService`, `KitchenwarePart`, `KitchenwarePhotoDialog`, the container of
`RecipeIngredients` with the pieces' photos in its list and the picked one's in the field, large on a click
(`CookwarePhotos`); the phone's pot picker the same): the **Kitchenware** section lists the pieces (photo, name, empty weight, lid) and edits one:
name, photos (several: with the lid and without; uploaded, scaled and turned upright; the first is the main one, in lists; `photo` plus `morePhotos` in the extended attributes), empty weight and lid weight; **New piece**, **Delete**. **From
photos** sends photos of the empty piece (best on the kitchen scale) and an optional description of its weights to
the user's multimodal model, which saves each piece with `save_cookware`: a name and only the weights a scale shows or
the description gives (a scale's ml are grams), never estimated; given with and without the lid, nomd computes the
lid's weight. Each piece keeps the photos that show it (`save_cookware`'s `photos`: their numbers; all when it names none). A recipe's final weight can be weighed in a **container**: with
a piece picked (and **With lid** when its lid is on the scale) the field is the weight on the scale and the food's
weight, the piece's taken off, is shown under it and saved; the container itself is not saved with the recipe. 

**Storage of a cooked recipe** (built: `BatchService`, `RecipeStorage`, `StorageGaugeDialog`, `WeighingDialog`, the
Kitchenware tab's **Stored food**, `StorageApi`; on the iPhone `StorageViews`): a recipe of the user's is **stored** as one open
batch, with its container, place (fridge, freezer, room temperature), made-on day and keep-for days. Entries of the recipe
logged while it is stored carry the batch (`DiaryEntry.batch`), and what is left is **derived, not counted down**: the net
weight at the last weighing less the grams of the batch's entries logged after it (`weighedAfter` is the highest entry id
then; planned entries do not count), so an entry changed or deleted later is right without bookkeeping. **Logging by what is
left**: the user weighs the pot or box after eating and the difference from what was left is logged (refused when it is not
less); the server works it out, so the phone does it only online. **Weighing** sets what is left without logging (after
moving leftovers, or to correct the count), and the calculator's **Set what is left** moves the batch into the piece weighed.
**Expiry**: use by = made on + keep-for days; past it the recipe is marked expired (red in its panel, the Kitchenware list and
the diary's dialog), and the diary's search hides it (and an eaten-up or thrown-away one: the last batch decides, so storing
it again shows it) unless **Show expired and eaten-up recipes** is ticked (API: `hideExpired`). **Gauge with AI** is a chat with the user's model (`DiaryPrompts.STORAGE`, the tool `set_keeps_for`): from the
recipe's name and ingredients and what the user says (how it was cooked and cooled, the freezer) it sets the days and says
why; the prompt follows home food-safety guidance (cooked leftovers 3 to 4 days in the fridge, less for rice, fish, cream and
eggs; the freezer's days are about quality), takes the most perishable ingredient and the shorter time when unsure. Eaten up
and thrown away close the batch. Not built: splitting a batch into several boxes, household sharing.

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

1. Import the custom foods and recipes as nomd foods and recipes (exact names, so diary entries resolve to them
   directly), source `cronometer`. The custom foods and recipes are not in Cronometer's export; reading them from its
   web app is personal tooling, not part of nomd (Cronometer's terms forbid using its content to build an automated
   system), so nomd's way in is its own [data file](#data-file), which any converter can write. **Done privately**
   for the reference account: values scaled to 100 g from what the page showed (a serving's weight, or 1 g); a
   recipe's share shown is its shown energy over its ingredients' kcal, so its values are the whole recipe over its
   total weight (cooked, or raw). Custom ingredients refer to the custom foods and recipes; matched ingredients (step 2)
   to the shared database foods; the rest become placeholder foods (`cronometer-nccdb`...) with the energy their
   recipe line implies. A recipe whose ingredients are all real foods is computed by nomd; one with a placeholder keeps
   Cronometer's totals (`valuesAsGiven`).
2. Resolve recipe ingredients and generic diary foods to the shared database foods: full-text candidates
   (`FoodService.findSharedCandidates`, any word, BM25), then a language model choosing among them or answering none
   (brands, supplements and composite products usually have no fitting generic entry). The recipe ingredient lines
   give Cronometer's kcal for a known gram amount of each generic food, which is a check on every match. Done for the
   reference account with Sonnet over the 11 imported databases, outside nomd.
3. Resolve the units of each diary entry to grams through the matched food's portions; unresolved ones are listed.
4. **Validate against `dailysummary.csv`.** Recompute every meal of every day and compare with Cronometer's totals per
   nutrient. Meals that differ point at a few foods; the worst foods by total error are fixed first. The completed days
   are the reference set. The outcome is a number per nutrient ("energy within 2 % on 95 % of meals") rather than a
   feeling.
5. Biometrics are stored as daily aggregates (resting and average heart rate, HRV, sleep, weight); the raw heart-rate
   series is optional.

## Data file

nomd's own format for a user's data (`NomdFile.schema.json` in `nomd-protocol`, format `nomd`, version 1): what the
Diary part exports and imports (`DataTransferService`), and what a converter from another program writes. One file has
every section, each optional: `foods` (own foods, recipes and supplements), `diary` (days with their entries, the
completed flag and the note), `biometrics`, `exercise` and `targets`. An import changes only what the file has.
**Built.**

- Every food has an `id` unique in the file; ingredients and diary entries refer to a food of the file (`ref`) or to a
  food by its `source` and `sourceId` (a shared database food, or one the user already has). An export writes own foods
  by their uuid and shared ones by source and id, so a file moves an account to another server that has the same
  databases. An own food a recipe or an entry uses is written even when it is deleted.
- Import finds a food again by `source` + `sourceId`, else by `id` as the uuid of an own food, else creates it, so
  importing again updates. Recipes are written after the foods they use; a recipe that contains itself is refused. A
  recipe is computed from its ingredients unless `valuesAsGiven` keeps the file's values (a recipe of another program
  whose ingredients are only partly known).
- A diary day of the file replaces that day's entries (and its completed flag and note); exercise is replaced by day the
  same way; a biometric is updated when one of the same metric, time and origin is there; a target replaces the
  nutrient's target. So the same file imported twice changes nothing.
- A diary entry has the amount in a portion of its food, or grams, and the unit as it was logged (`unitLabel`), the
  time, the meal group, and `origin`: its name and id in the program it came from (Cronometer's food id, or only the
  name for a recipe Cronometer has deleted), so a better export of that program (a GDPR data request) can replace it
  later.
- Biometric metrics are codes (`weight`, `body_fat`, `bp_systolic`, `resting_hr`, `hr_avg`, `hrv`, `spo2_avg`, `sleep`,
  `sleep_score`... listed in the schema), the source in `origin`; dense series (heart-rate samples) are meant to arrive
  as daily values. A time is an ISO date-time with an offset, a local date-time (the server's zone) or a date.
- Unknown nutrient codes, foods not on the server and amounts that cannot be resolved are warnings, not errors.

## Phone apps

iOS (SwiftUI) and Android (Compose), on the generated clients, paired with the server like Joi's apps. The iOS app is for phones, the
Android app for phones and tablets.

The apps are in the web's languages: the iOS app's texts are in String Catalogs (`App/Localizable.xcstrings`,
`App/InfoPlist.xcstrings`), translated like the web's (Sonnet, with the web's texts of each language as the glossary),
and it shows the phone's language. What the server sends (nutrient, metric and choice names, foods' translated names)
is in the user's language of the web (`UserLanguage`). The default meal groups are data (named in English when the
user was made) and stay as they are.

**iOS (built, `nomd-ios`).** A user without the web does everything but the advanced settings and administration
(prompt templates, labels, diary categories, AIs, users): those stay in the web. Built with XcodeGen and three Swift
packages: `NomdProtocol` (the records of the schemas, generated by `nomd-protocol`'s `SwiftGenerator` with fixture
tests, `mvn -Pswift`), `NomdClient` (the HTTP client, an actor; the session in the Keychain, tokens refreshed) and
`NomdApp` (the screens; iOS only). iOS 17+, tried on a current iPhone and the iPhone SE (2nd generation).
- **Login**: the server and a password (the OAuth password grant), an API key, or the pairing QR code of the web
  (Settings → API keys → Pair a device), which logs in by itself after the scan; the camera app opens the code too.
- **Diary**: the day by meal groups with its totals and budget, the calendar, adding foods (search, barcode scanner,
  recent), editing entries (amount, meal group, time; held, an entry drags within its meal or into another (no menu on the hold, it would take it); a swipe copies it to a meal of a day, a meal's menu copies it whole), exercise, measurements (with body photos), supplement stacks ticked as taken,
  the note, finishing the day, the AI evaluation and the chat about the diary.
- **Assistant**: logging by words and photos (the model proposes, the user changes amounts and logs), foods from
  label photos, the recipe assistant beside the recipe editor; each takes PDFs from Files too (sent as their text).
  Every photo menu has Paste: the clipboard's pictures (and PDFs, where PDFs are taken). The chats' text field
  (`ChatTextField`, a UITextView: SwiftUI's field pastes text only) pastes pictures and PDFs into the message too.
  A turn is sent with a key (`?turn=`): iOS cuts the connection of an app in the background, so the client sends it again
  with the same key and the server (`ApiTurns`) answers with the turn it kept or still runs, not a second turn.
- **Foods**: search and own foods (with the advanced search and Find with AI), a food's page with its values and photo, new and edited own foods, recipes by weight
  (ingredients, final weight also in a container, portions, the server's preview); a missing ingredient is made from
  the ingredient picker, by hand or from label photos, and picked.
- **Sharing** (More): offers to look at and answer, what the user shared, **Share…** on a food's page and a meal's menu.
- **Statistics** (with the **Reviews** of weeks, months or days: asking for one, reading and deleting them), **Supplements** (stacks with days, time and items), **Kitchenware** (pieces with their weights and
  photos, from photos too) and the **weighing calculator**.
- **Settings**: body and daily energy (the BMR equation, activity, the deficit or surplus); nutrient targets are
  shown, edited in the web.
- **Apple Health** (More → Apple Health): measurements, sleep and workouts read from Health and kept in nomd, the
  day's nutrition written to Health if the user wants (see [Garmin, through the iPhone](#garmin-through-the-iphone)).

**Distribution**: TestFlight, built and uploaded by `nomd-ios/testflight.sh` (archive, App Store signing, upload;
no Xcode window). Internal testers are App Store Connect users; external ones need Apple's beta review, a privacy
policy (HealthKit) and a demo server with a login for the reviewers.

- **Offline**: without a connection the diary shows the days as they were last read on the iPhone, and its changes (logging, editing,
  removing, eating planned food, water, note, skipped meals, finishing, supplements, exercise, measurements) are kept in a queue on the device,
  shown on the day at once (calories and macronutrients from the foods' values) and sent in order when the server answers; a change
  the server refuses is told and dropped. Only a request that surely never reached the server is queued, so nothing is logged twice.
  Searching the databases needs the server; the foods logged before are found offline.
- **Drafts** (`Drafts`, `keepsDraft`): iOS may stop the app in the background, so every editor (foods, recipes, stacks,
  kitchenware, entries, the note, exercise, measurements), the chats (log by words with its proposal, Ask, Find with AI)
  and the text not sent of any chat are written to a file per server as they change, with the value the editor started
  from; the editor opening from that same value brings the draft back (a food changed meanwhile elsewhere does not get
  an old draft). Save, Cancel and Close forget it; the Foods tab lists the unsaved foods and recipes. Photos are not kept.

**Android (built, `nomd-android`).** The iOS app's features in Kotlin and Compose, Android 11+, in three Gradle modules like the
Swift packages: `protocol` (generated by `KotlinGenerator`, `mvn -Pkotlin`), `client` (plain JVM: the client, offline, the
health sync's logic) and `app`. No Google Play services (ZXing reads the codes).
- **Tablets**: the window's width decides. From 600 dp a navigation rail; from 840 dp (a tablet held sideways) two panes: the
  diary's meals beside the day's numbers, lists beside what is picked, statistics in two columns, the recipe beside its assistant.
- **Row menus** (⋮) in place of the iPhone's swipes; an entry held drags as on the iPhone.
- **Health Connect**: read and written like Apple Health, with the source `health_connect`.
- **Distribution**: an APK built from the source; no store yet.

Still to do: voice logging.

- Quick re-log: favourites, "same as yesterday", recent items per meal group.

### Garmin, through the iPhone

Biometrics and exercise in Cronometer often come from Garmin (heart rate, respiration, SpO₂, HRV, sleep, recovery,
weight from the scale, daily activity, workouts). nomd gets them **through the iPhone app and
HealthKit**, not from Garmin:

- **Garmin Connect writes to Apple Health**, and the nomd app reads HealthKit (built): weight, body fat, height, waist
  and blood pressure as they were measured; resting heart rate, the day's lowest, average and highest heart rate, HRV,
  SpO₂ (average and lowest) and respiration as daily values; hours asleep per night (counted on the morning's day; each
  source's stretches merged, and of several sources the one that saw the most sleep, so a watch and the phone are not
  added up); workouts with their active energy. Whatever Garmin, a watch or a scale write to Health comes along.
- **A window, not anchors**: each sync sends everything of its window (from a week before the last sync, or from the
  user's "Read from" day the first time, to the end of today) to `POST /health/sync`, and the server makes its rows of
  that origin in the window the same: adds, changes and removes (`HealthSyncService`). So late data (a watch synced
  days later) and deletions in Health follow for a week. Rows of other origins (typed by the user, imported from
  Cronometer) are never touched; the "Read from" day keeps Health from doubling an import. Measurements are keyed by
  metric and time (origin `apple_health`), workouts by Health's id (origin `apple_health:<id>`); a finished day's
  workouts are left as they are. A failed query aborts the sync, so nothing is removed because Health did not answer.
- **When**: on opening the app (at most every ten minutes), when Health has new data (background delivery, hourly) and
  on "Sync now".
- **Why not Garmin directly**: Garmin's Health API (what Cronometer uses) is for approved business partners;
  unofficial clients of Garmin Connect log in with the user's password and break when Garmin changes things. HealthKit
  is official, local and already filled.
- **The other way** (built): the app writes each day's totals of the last two weeks to HealthKit (dietary energy,
  macronutrients, fats, cholesterol, sodium, caffeine and the vitamins and minerals Health has; not water, which in
  nomd is the food's) for other apps, one sample per day and nutrient with a sync identifier, so a newer one replaces
  it. Whether Garmin Connect reads nutrition from Apple Health is to be checked; if not, Garmin's calorie balance
  stays without the intake.
- **Access**: the first sync asks Health for reading (and for writing when that is on); iOS also asks how far back
  the app may read (the last 30 days or everything), which limits the first sync whatever "Read from" says. A real
  device needs the HealthKit capability of the App ID (automatic signing adds it from the entitlements).
- **Raw versus daily**: HealthKit gives heart rate as samples (a Cronometer export of a few years has millions of them). The app
  sends daily aggregates; the raw series stays in Health (keeping it is an open decision).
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

**Built** (`SupplementStack`, `SupplementStackService`, `SupplementsPart`, the diary's Supplements group,
`TargetsSection`):

- **Single supplements are foods** in Custom foods: a kind filter (foods, supplements), **New supplement**, and the
  unit's name (tablet, capsule) on the supplement's view; its values are per unit.
- **The Supplements tab** lists the stacks (name, days, time) and edits one: name, time, days of the week (none ticked:
  every day), active from and to, **Log by itself**, and its items (any food or supplement, an amount in grams, units
  or one of its portions).
- **The diary's Supplements group** (after Other) has a row for each stack planned that day (and each other one taken
  on it) with a **Taken** box; its entries stand under it. Ticking logs the items (at the stack's time), unticking
  sends them to the trash and records the skip, so a stack that logs itself is not logged again that day (deleting
  its entries does the same). Stacks that log themselves are logged when their day is opened in the diary or today's
  dashboard is shown: not ahead of today, not on a finished day, and a stack without a start date not on the days
  before it was created. A stack's entries are not dragged or moved between groups.
- **Settings → Nutrient targets**: minimum, maximum and upper limit of every nutrient but energy (whose budget is the
  profile's), filtered by name or to those set. The diary's information panel warns with the nutrients above their
  upper limit and the amounts. Defaults from the DRIs are not filled in yet.
- **Own nutrients** (`OwnNutrient`, V6, `OwnNutrientService`, `OwnNutrientsView` in Settings → Nutrient targets): a user
  adds a nutrient the catalog lacks (hyaluronic acid, collagen) for themselves, with a name, a unit (g, mg, µg, IU; fixed
  once made) and a minimum, maximum and upper limit, instead of a new `Nutrient` constant for everyone. Its code is
  `own_` and 16 hex digits, stored in `food_nutrients` like a catalog code, so the day sums take it; its values are on
  the user's own foods only (a database food gets them through the user's version), a recipe sums them from its
  ingredients, a supplement's entry keeps them, the diary shows a bar for each with a target and warns past its upper
  limit, and the diary's model sees them in the day. In the API they are among a food's `nutrients` and a day's
  `totals`, and the catalog lists them (`own`, the targets). Removing one sends it to the trash; its values stay.
- **The unit switch** (`InputUnit`): a nutrient's values are shown and typed in a unit the user picks, cycled by the
  unit beside the value and kept in the user's settings (`UserSetting.inputUnits`; on iOS on the phone): g, mg and µg for
  a mass, IU and µg for vitamin D (40 IU = 1 µg), IU for vitamin A (0.3 µg) and E (0.67 mg natural, 0.45 mg synthetic).
  Values are always stored in the nutrient's own unit; the catalog of the API lists each nutrient's `units`.

### Batches: where, how much, how old

A batch knows when it was cooked, which piece of cookware it is in and how much is left (see
[Cookware](#cookware-and-the-weighing-calculator)), so the kitchen view lists what is in the fridge: "Risotto, blue box,
640 g, 4 days old". Each batch gets a keep-for (default per kind of dish, editable) and a warning before it runs out;
finishing or throwing away a batch closes it (thrown away is recorded, not logged as eaten). Recipes → Mass changes →
Eaten up marks many recipes at once, found with the advanced search and previewed first (`BatchService.setEatenUp`: a
recipe never stored gets a batch closed as eaten up, `Batch.onlyMarked`; unmarking opens the last batch again, and deletes
one that was only marked). The checkbox **Eaten up** on a recipe's page (web and phone apps, `PUT /foods/{food}/eaten`) does
the same for one recipe, without storing it first.

### Nutrient gaps from the user's own food

When a nutrient is low over a week, nomd suggests the foods and recipes **the user already eats** that would close the
gap, ranked by the nutrient per usual portion and how often the user eats them ("magnesium: your usual 40 g of oats
adds 55 mg"), rather than a generic list. The same ranking answers "what in my diary gives me the most sodium".

**Built** (`StatisticsService.gaps` and `sources`, Statistics → Nutrients on the web (`NutrientGapsPanel`), the iPhone's
Statistics → Nutrient gaps, `GET /statistics/gaps` and `/statistics/sources`, the MCP tools `nutrient_gaps` and
`nutrient_sources`):

- **A gap**: a nutrient whose target has a minimum (not energy; protein, carbohydrates, fat and fiber without one have the
  diary's warning below them, `MacroTargets` of the profile's limit), eaten below it on average over the finished days of the last
  7 days (14 or 30, at most 90 in the API); a finished day without a value of it ate none. It needs 3 finished days. The lowest
  share of the minimum first.
- **The foods**: those eaten (not planned) in the last 90 days. The usual amount is the amount and portion most of a food's
  entries share (at least half of them), else the entry of the middle weight. A food is ranked by what its usual amount gives
  times the square root of the days it was eaten (a daily food before a rare one), at most five, none that gives under 2 % of
  the minimum. A supplement's kept values count.
- **Sources**: a nutrient's amount by food over a range, every day (finished or not), planned entries not; its share of all of it.
- **Not built yet**: own nutrients' targets, gaps against the upper limit (too much), labs next to intake.

### Body and daily energy (Settings → General)

**Built** (`EnergyProfileService`, `EnergyCalculator`, the User section of the settings, `UserProfileSection`). The
user's age, sex and height, the units (kg or lb, cm or feet and inches; stored in kg and cm), the target weight, the
basal metabolic rate equation and the daily calorie limit. Weight and body fat are not settings: they are the latest
`weight` and `body_fat` biometrics, shown read only with an **Enter weight** dialog that records a new one.

- **Equations** (the set of sailrabbit.com/bmr): Mifflin-St Jeor (the default), Harris-Benedict original and revised
  (Roza-Shizgal), Katch-McArdle, its hybrid and Cunningham (these three need a body fat measurement), the average of
  all that can be computed, or a BMR the user enters. The age entered grows with the years since.
- **Compute TDEE**: the daily energy is the BMR times an activity level (the common 1.0 to 1.9 list). Above sedentary
  the level already counts the usual exercise, so logged exercise is not added to the day's budget nor to its deficit;
  it is still logged, and the diary shows it separately (what was burned, not counted in the limit). At sedentary or
  below (next to no exercise), and without the TDEE (the daily energy is the BMR), logged exercise is extra on top of
  the daily energy (`EnergyProfileService.exerciseInDailyEnergy`): it adds to the day, unless **Exercise does not count
  for the calorie budget** is checked: then it is extra burn that only adds to the deficit (`Profile.exerciseAddsToBudget()`,
  for the diary to apply).
- **Units** are picked at the end of the target weight and height fields themselves; switching converts the value.
- **Daily calorie limit**: manual, the maximum of the energy target; or automatic, the daily energy minus a desired
  deficit (towards a lower target weight) or plus a surplus (towards a higher one), from 100 kcal to the daily energy.
  Automatic needs what the equation needs (age, sex, height and weight, or an own BMR).
- **Nothing computed is stored**: the profile is computed whenever it is read, by the settings page (a live preview
  while it is edited) and by the diary later, so an automatic limit always follows the latest weight. An automatic
  limit leaves the energy target as it is, so whatever shows energy's target (the diary model's nutrients, the API's
  `/targets`) takes the limit in force as its maximum, never the stored one.
- **Target day**: the weight difference times 7,700 kcal/kg over the daily balance (daily energy minus limit), both
  ways; "not with this limit" when the balance leads away from the target.
- **Charts**: the weight of the last year with the projected way to the target (weekly points on a time axis, at most
  three years; flat from the last weigh-in to today, the weight the profile assumes) and the target line; the BMR of every equation, the chosen one marked.

### Weight trend and energy target

Daily weigh-ins are noisy (water, salt, time of day). nomd shows a **smoothed trend** (an exponentially weighted moving
average) next to the readings, and uses the trend, not the last reading, for: the rate of change per week, the
**adaptive energy estimate** (intake minus the change of stored energy implied by the trend, over the last weeks of
completed days), and targets set per kilogram (protein per kg of goal or current weight, as the user chooses; with obesity the weight for per-kilogram advice, from the lean mass). Histories
are long (years), so the trend view needs ranges from a month to all of it.

**Built** (`domain.energy.WeightTrend`, `StatisticsService.trend`, `WeightTrendCard` first in Statistics → Graphs, `GET
/statistics/trend`, the MCP tool `weight_trend`, the iPhone's Statistics):

- **Trend**: each day it moves a tenth (`SMOOTHING`) of the way to the day's last weigh-in and holds on days without one; a
  weigh-in after a gap of `n` days moves it `1 - 0.9^n` of the way (as if it had been weighed each day), so weekly weighing
  and a return after months are followed. It starts at the first weigh-in after the start of the tracking.
- **Change per week**: the least-squares slope of the trend over the last 28 days, from their first weigh-in to their last;
  none with fewer than 4 weigh-ins in them or less than 14 days from the first to the last (no flat zero from old data).
- **Daily energy from the trend** (adaptive): the average kcal of the finished days of the 28 days up to the last finished
  day, less the trend's change over them times 7,700 kcal/kg divided by the days; needs 10 finished days and the weigh-ins of
  the change per week. A finished day has no planned entries left, so the sums of the day are what was eaten. Shown beside
  the equation's daily energy, with what eating the limit does a week (`Result.weeklyChangeEating`).
- **Weeks** (Monday to Sunday): finished days, the average eaten on them, the trend at the end (none without a weigh-in in
  the week), its change from the last week weighed, and the estimate of the 28 days up to the end.
- **Not built yet**: the automatic limit from the trend's energy instead of the equation's, per-kilogram targets from the trend.

### Completed days and the day boundary

- A day can be marked **completed**, as in Cronometer (the import keeps the flag). Analysis, the energy estimate and the
  nutrient gaps use completed days only; an incomplete day is shown as such, not as a day of fasting.
- **Day boundary**: the day starts at a time the user sets (default 04:00, **Day starts at** in Settings → General), so
  a snack at 01:30 belongs to the evening before. At that time an open diary on today moves to the new day: the web
  checks the user's day every 30 seconds off the page (`ui.DayTurn`) and pushes only a change; the iPhone app waits for
  the next start from the day's `dayStart` and checks again when it comes to the foreground (no server push).
- **Live web pages**: an open diary or dashboard on the web reloads when the user's data changes elsewhere (the phone,
  the API, MCP, another tab): an entity listener (`domain.live.UserDataChanges`) on the diary's entities, foods, targets and
  user settings tells the owner's open pages after the commit, once per transaction, and `ui.DataChangesOnPage` pushes the
  reload (at most once in 400 ms). The page that made the change is not told.

### Cheat meal (decided, built)

- A day can be marked as a **cheat meal** (`DiaryDay.cheat`, an extended attribute; web header **Cheat meal**, the
  iPhone's day section, `PUT /days/{day}` with `cheat`). What it eats over its **base budget** (the limit, plus the
  exercise when it adds) is taken off the budgets of the **7 days after it** in equal parts; its own day keeps its whole
  budget. The amount is computed when asked (`DiaryDayService.cheatFor`, `cheatDeficit`, `budget`), so entries logged on
  the cheat day later count, and nothing is stored on the following days.
- **Repaying early:** a day after it may repay more than its share (`DiaryDay.cheatRepay`, `setCheatRepay`, the API's
  `cheatRepay`, **Repay early** on the web and the iPhone). Each day pays what is left of the debt shared among it and the
  days still to come, plus its repayment (capped at what is left), so the days pay equal parts until one repays more
  (`Cheat.of`). Taking the cheat meal back clears the repayments of its days.
- **One at a time:** a day may have a cheat meal only while no other is being paid off: none within 7 days before it with
  debt left before the day, none within 7 days after it (`cheatNear`, `CheatActiveException`, 409 in the API). A finished
  day refuses either change.
- **Webhooks:** `diary.cheat.changed` (set, taken back, a repayment changed) carries the `DayCheat`; the entries of a cheat
  day carry `cheatMeal`, `diary.day.finished` and `budget.exceeded` the `cheat` that concerns the day, `summary.weekly` its
  `cheatMeals`.
- Everything that uses the day's budget uses the lowered one: the information panel, the dashboard, the API's `budget`,
  the webhooks. The diary's language model gets `{{cheat}}` (the day's cheat meal or the cheat meal that lowers it) and
  the reviews mark the cheat days and the lowered days, so neither judges a planned cheat meal as a lapse.

### Saved calories (decided, built)

- The reverse of a cheat meal: a **finished** day with calories left in its budget may move them, or a part of them, to the
  budget of the day after it (`DiaryDay.savedEnergy`, an extended attribute of the day that saves; `DiaryDayService.savingFor`,
  `setSavedEnergy`; `DaySaving` in the API's day, `saveEnergy` of `PUT /days/{day}`; **Save calories** on the web and in both apps).
- **Not two days in a row:** refused when the day before or after saved some. Only **today and yesterday** can save (or take
  it back), and only while the day after is not finished (`SavingRefusedException`, 409 in the API).
- What a reopened day saved does not count until it is finished again, then at most what it leaves then.
- `DiaryDayService.budget` adds what the day before saved, so everything that uses the budget uses the raised one. A cheat
  meal's debt is what its day eats over the raised budget. The day that saved keeps its own budget.
- The language model is told in `{{budget}}` that the budget was raised (and by how much), and on the day that saved what was
  moved on; the lines of the days in a review say the same.

### Holiday (decided, built)

- A day can be marked as a **holiday** (`DiaryDay.holiday`, an extended attribute; `DiaryDayService.setHoliday`, `limitOn`;
  `DayHoliday` in the API's day, `holiday` of `PUT /days/{day}`; **Holiday** on the web and in both apps): its limit is the
  TDEE instead of the usual one, so the user maintains on it. Any day, one by one, a day to come too; a finished day refuses it.
- It **never lowers** a budget: a limit above the TDEE stays. Without a limit or a TDEE it has no effect.
- Exercise adds to it only when the activity level does not count it (sedentary or below) and the user eats it back.
- A holiday has **no share of a cheat meal's debt**: the other days of the seven pay it (nobody, when all seven are holidays).
- `DiaryDayService.budget` counts it, so everything that uses the budget does; `{{budget}}` and the lines of the days in a
  review say that the day is a holiday, so that no deficit is asked for.

### Start of the tracking (decided, built)

- One date in Settings → General, **Tracking starts on** (`UserSetting.trackingStart`), for starting over: nothing dated
  before it is shown anywhere (the diary, water, notes, the day's evaluations, exercise, measurements and body photos,
  statistics and streaks, the language model's data and tools, the HTTP API and so the phone, the lists of logged foods),
  and the user changes nothing there (`TrackingStartService.BeforeStartException`, a `DayCompletedException`: the
  same refusal as a finished day, 409 in the API). It is kept: clearing the date shows everything again.
- The exception is the diary itself and its search, on the web and in the API (so the phone): a fresh start, not a
  lost history. A day before the start is read in `TrackingStartService.everything` and shown as it was, closed as a
  finished day (`beforeStart` in the API's day, its stacks not logged, it cannot be reopened); the calendar marks those
  days and the diary's search finds their entries. The language model's `search_diary` still begins at the start.
- The services clamp what they read (`TrackingStartService.clamp`, `isHidden`), so every reader follows; the
  repositories stay unfiltered. What the program follows up itself still reaches the old entries (a portion's new
  weight, a recipe computed again). The data file's export and import and the health sync run in
  `TrackingStartService.everything`: they see and keep all the data (an old import is kept, hidden).
- Foods, recipes, kitchenware, targets and settings are not dated and stay. The date cannot be in the future.

### Buying: receipts in, foods out

Part of the inventory now: see [Inventory, shopping and planned cooking](#inventory-shopping-and-planned-cooking).
Czech shops have digital receipts (Lidl Plus, Albert, Billa, Kaufland).

### Czech kitchen units

Language logging knows the units Czech cooking uses: lžíce, lžička, hrnek, špetka, hrst, plátek, krajíc, kousek,
balení. Each has a default weight per kind of food (a lžíce of oil is not a lžíce of flour), refined per food by what
the user corrects.

### Water, caffeine, alcohol

Shown at a glance on the day: water from drinks and food (the USDA water values), caffeine (already a Cronometer
column), alcohol in grams and standard drinks. Fasting windows (Cronometer has them) are optional and off by default.

### Sharing between users

Built: a user offers a food, a recipe or a meal (diary entries) to another user of the server, who accepts or declines it, on the
web (**Sharing** in the navigation), the iPhone (More → Sharing) and the API (`/shares`).

- **What is accepted is a copy**, a food of the recipient's own. Nothing is shared live: neither side's later changes reach the
  other. The offer holds a snapshot made when it is sent, so what the recipient looks at is what they get.
- **Foods the recipient has are used, the others copied**: a database's food as it is (or their own version of it), a copy or the
  original of an earlier share (`sharedFrom`), the same source and id, the same barcode, or the same name and brand with alike energy
  and macronutrients. A recipe inside a recipe is matched by the link only, since two recipes of one name are rarely the same.
- **An update is pushed by hand**: offering the same food to the same person again. The recipient puts it onto their copy (their
  changes to it are lost, the days logged follow), adds it as a new food, or declines. Meals have no updates.
- **The recipient is named by their login**; only people shared with before are suggested, so the server's users are not
  listed to each other. Own nutrients are not copied.

### Household

Recipes are given to each other as copies (see [Sharing between users](#sharing-between-users)). Not built: several users of one server share batches and cookware when they want to: one pot of risotto, each person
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

## Inventory, shopping and planned cooking

**All six phases are built** on the web, the API, the iPhone and Android: the inventory, receipts, a model that knows what is at home, cooking from the stock, the shopping list with planned recipes, and the cooking planner. What is at home, in packages and with dates; what to eat or cook from it; what to buy for the rest.
Its rule: **it must cost less than it gives.** An inventory dies when every pinch of salt has to be counted, so packages are counted,
not grams, staples need no amount, a correction is one tap, and the diary never depends on the stock being right.

### What the user sees

- **Inventory** (a section of the web, a tab of its own on the phones): the items by place or by date, *Udon, 2 packets + ½ open · Pantry ·
  best before 3 March*. Filters: expiring, opened, a place; a search. The stored recipes (batches) are listed among them, since
  leftovers are food at home too.
- **To put away**: a place every user has, where bought food waits. A receipt, scanned barcodes, photos and the ticked shopping list all
  land there, without dates, and further shopping trips add to it. It is in the stock at once: it can be eaten and the language model sees it.
- **Shopping mode** (phones), like the scan-as-you-go apps of shops: the camera stays open and each barcode adds a package to the trip with
  a buzz and its name; the same code again asks nothing and counts one more (**+/−** and undo on the row). Nothing else is asked in the shop.
  A code that neither the user's foods nor the databases have (asked of Open Food Facts online too, for products newer than the import) says so at
  once, with another buzz, and the same camera view offers its photos: **front**, **nutrition table**, **date**, a tap each, any of them
  skipped, and scanning goes on. The camera is never left for the system's one. The trip and its photos are
  **on the server** as they are made (resources linked to the item, sent in the background while scanning goes on), so they show on the web and
  on the user's other devices, and a lost or closed phone loses nothing; the phone keeps only what could not be sent yet. The server reads
  the photos by itself as they come, as [foods from label photos](#logging-from-photos), so that the drafts are ready to confirm at home
  (a setting; off: **Analyse** reads all the waiting ones in one go). Until then the item is in the stock by its code and photo, without nutrients, and cannot be logged. Loose goods are added from a list of the usual ones, their
  weight at home. The shop's own codes with a weight inside (EAN starting with 2) are read for the weight where the shop's format is known.
  Where the shop has no signal the codes are kept on the phone and looked up later (the outbox of [Phone apps](#phone-apps)). **Done** puts the trip into **To put
  away**; the trip stays open when the app is closed. With a shopping list the scan ticks its row, and what is not on the list is just added.
- **A receipt of a scanned trip** completes it instead of adding it again: it is matched to the trip (shop, day, items), fills in the prices
  and the loose goods' weights, and shows only the differences.
- **Putting away**, at home, one item after another: photograph the package (the model finds which waiting item it is and reads its
  date), scan its barcode, or type the date; then tap the shelf, the one that food was put on last being proposed. Food with no
  printed date (vegetables, meat from the counter) gets an estimate. Packets of one product with different dates split into lots. An
  item can be put away without a date, and one photo may show several packages. What needs the fridge or the freezer comes first, and is
  reminded of when it still waits after two hours.
- **Adding** straight to a shelf works too: scan, pick a food, or a photo, for a single thing.
- **Eating**: the diary's Add food offers portions of the package (**½ packet**, **1 packet**) and shows what is left. A food in stock is
  taken off it when it is logged, with a switch to not do so (eaten out).
- **Cooking**: a recipe has **Cooked**, which shows what it takes from the stock, changeable, before it does.
- **Expiring**: a card on the dashboard and a notification on the phone (local, set by the app from the list it last read).
- **Thrown away** closes an item and asks for nothing else. Statistics show what was thrown away, and its price when receipts gave one.

### Decisions

- **Packages first.** An amount is a number of packages of a size (`200 g`), else grams or pieces. Fractions are of a package. A
  multipack is its pieces (6 × 125 g). The size is the food's package portion (Open Food Facts gives it when the product has a weight),
  else typed once and kept on the food.
- **Lots.** Each purchase with its own date is a lot; the list adds them up per food. An opened package becomes its own lot, because its
  date changes: *use within 3 days of opening*. Taking goes to the opened lot first, then to the one whose date ends soonest.
- **Dates.** `USE_BY` (safety) and `BEST_BEFORE` (quality) are different things: only the first is ever called spoiled and is left out of
  suggestions; the second is said, never refused. A food without a date gets an estimate of the language model, as the recipes'
  **Gauge with AI**, marked as an estimate, remembered per food and place.
- **Staples** (salt, oil, spices, flour): *have it / running low / out*, no amount, no taking off.
- **A ledger, not a counter.** Every change is a move (bought, eaten, cooked, thrown away, moved, corrected) and what is left is their sum,
  so changing or deleting a diary entry puts the food back, and "where did it go" has an answer. **Planned** entries and recipes
  reserve and take nothing.
- **Never below zero, never in the way.** Logging more than there is empties the item and logs all of it. No stock, no question.
- **Raw is not cooked.** Cooked rice logged from the food database does not take dry rice off; the recipe that cooked it does.
- **The food in stock against the food in a recipe.** A recipe says *chicken breast, raw*, the fridge has a shop's brand. A
  **stands for** link says so (the user, or the language model with the user's yes) and is remembered. No link, no taking off.
- **The language model proposes, the user confirms**, as everywhere in nomd: items, dates, links, recipes and lists are drafts first.

### Decided while building phase 1

- **What is left is only a sum.** `SUM(moves)` of a lot, without those of a deleted entry; it is never stored, so there is nothing to repair. *Used up* follows from it (under
  0.004); only throwing the rest away closes a lot. It may be below zero inside, and shows as 0.
- **One hook for the diary**: `StockService.follow`, called where an entry is saved (`DiaryEntryServiceImpl`), so the web, the API, MCP, copies, groups and the phones' queue behave
  alike. An entry takes only from lots bought by its day, so filling in last week does not eat today's shopping. An import takes nothing but what its file says. A size not known: nothing is taken.
- **Ran out** empties all lots of a food as a correction, never as waste (a staple is *Out*), and can be undone as one. Foods with nothing left stay findable (*Used up*, the latest lot of
  each, `GET /inventory/used-up`): what the shopping list offers. Logging that takes the last of a food says so in passing (`lastOne` of the entry), never in a dialog.
- **Eating a recipe takes nothing** from its ingredients; cooking it does (phase 4).
- **Places**: *To put away* cannot be renamed or removed; Fridge, Freezer and Pantry are made at the first use. A removed place sends its food back to *To put away*.
- **Trips**: one open trip per user, shared by their devices. What is in the basket is not in the stock until **Done**; an empty trip is dropped then; a scan that arrives after Done goes to *To put away*.
  Every call of the shopping mode carries a key, so the phone sends it again until it is answered.
- **Shop's own codes** (13 digits from 2): the first seven are the goods, never asked online. Only `28` is read as grams (`28 IIIII WWWWW C`), **an assumption not checked in a shop**; other prefixes
  count a package. The user says once what the goods are.
- **Open Food Facts online** has its own switch (Admin → Food databases, on at first), apart from the photos': a scanned code says what somebody buys, a photo only what is looked at, so an administrator may want one without the other. One request per code, a code
  they do not have is not asked again for a day (in memory), the `User-Agent` names only the program.
- **Sending to Open Food Facts** (web only so far; the phone apps do not have it) goes to their **test server**: moving to the public database needs their API usage form filled in, an account there and another
  address. One account serves the installation, with a random id per user, so nobody needs an account of their own. Only values from the package may go (no estimate, no copy of a database: wrong, or not ours to share), what they
  have is replaced only when the user picks it, and the user confirms the licences each time.
- **Photos of unknown products** go with the models' task *Foods from labels*, the estimates with *Storage*. A draft is never a food: **Confirm** makes it, and a photo without a nutrition table
  gives a food without values.
- **Memory** (place, size, unit, days once opened, an estimate per kind of place) is read from the food's latest lots, not kept apart.
- **Freezing** drops the printed date and takes the estimate made for a freezer before. Only a use by that is past is called spoiled.
- **Staples** have a level only. Putting away a food that is kept as a staple sets the staple to *Have it*.
- **Reminders** are the phones' own, planned from the inventory last read, off until the user turns them on; it is offered once. Android's are inexact (up to an hour late), so no permission for exact alarms is asked for.
- **Counting in the camera**: a package counts once while it is in sight, then again after it was away. Android also wants two readings of a code, since a single one may be wrong.
- **The data file** has places, lots with their moves, and what each entry took; not the trips and photos (a basket is written as waiting).

### Decided while building phase 2

- **Two steps of the model, one conversation.** `fill_receipt` only transcribes; its answer lists what the server knows (remembered foods, what was scanned that day, candidates of the foods), and `match_lines` picks. So a
  remembered text costs the model nothing, and a food it names is always one that exists.
- **Who wins**: scanned that day, then remembered, then proposed. Everything bought that day counts as scanned, also what was added by hand.
- **The comparison is computed, never stored** (`ReceiptService.plan`), so a scan that arrives late changes the draft. A line gives a price, a weight, the missing rest, or a new lot; what is only scanned stays, since a receipt
  may be one of two of that day.
- **Another size is another product**: more than a quarter apart, unless a whole number of the small ones makes the big one (six cans scanned as one package). Loose goods without a weight, or with only the last time's, get the receipt's.
- **The same receipt** is one of the same day and total whose shop and time do not contradict; a draft counts too. Adding it again takes a word of its own (`again`; the API answers 409 without it).
- **Doubt is shown**: unreadable lines stay in the list, unticked, and the lines' sum is compared with the total (rounding of cash allowed). The day comes from the receipt's date and time as the user's day, never in the future.
- **What is remembered**: a confirmed food for the shop's text, with the package size; also when a lot added by its name gets its food later. Leaving a line out is not remembered. Nothing of it is shared between users.
- **Reading runs on the server**, one receipt after another per user, and goes on after a restart. The task of the models is *Receipts*. Long pictures keep their width and go to the model in overlapping pieces.
- **Phones** keep the files until the server has them, with a key, so a receipt photographed without signal is neither lost nor sent twice. The apps have no share target, so sharing a PDF to nomd from another app is **not built**.
- **Prices** are kept per package, 100 g or piece on the lot, with the currency; sums are per currency and never converted.
- **The data file** has confirmed receipts without their photos, and the remembered texts; drafts stay behind.

### Decided while building phase 3

- **A change is a proposal.** Each tool call in a chat adds one to a card under the answer; the user unticks what is wrong and confirms the rest, all or none. Proposed again later, a change takes the place of the waiting one. Within an answer,
  *ran out* and another taking of the same food exclude each other: the later counts, since a model corrects itself that way. Whether something was confirmed the model sees in `inventory`; the conversation is not rewritten.
  Over MCP a change is done at once, as the other writing tools there: the agent's app asks its user.
- **Prompt caching**: the stock is never in the chats' system prompt, only in the tool's answer. The two direct entries have it in theirs, since they are one question each.
- **Lots have numbers** (`#12`) for the model, looked up only among the user's own; the user is never shown them.
- **Nothing at home, no model.** An empty, unused or wholly spoiled inventory is answered by a computed state (`StockState`), so nothing can be made up. In the chats the tool says the same in a line.
- **What should I eat?** The model gives foods and amounts; the server refuses what is not at home, is past its use by on that day, or is more than there is, and computes the nutrients and what is left of the budget. Past best before is
  marked by the server, not left to the model. A past day is taken as today; for a day ahead a suggestion can only be planned.
- **What can I cook?** The list is computed first and shown without a model; the model only ranks and says what covers a gap: *the same kind* (its guess, shown as one) or *a replacement* (another food, or doing without). A cover never changes the
  counted match. The match is by the food, its versions and *stands for* links, never by the name, so a lot that is only a name covers nothing.
- **Counting a recipe**: water is skipped; a recipe in a recipe is its stored batch, else its ingredients; 95 % of an amount is enough; the order is the mean of the share of ingredients and of weight, a little more when something of it ends soon;
  of recipes with the same name the newest one counts.
- **One task of the models** (*What to eat and cook*) and a prompt of the user's own for each of the two.
- **Not tested with**: small local models, which may call the tools worse than the one it was tried with (Claude Sonnet).

### Decided while building phase 4

- **A cooking is an entity**, and its moves count while it is not deleted, as those of a diary entry. So **Undo** is a deletion and exact by itself: packages it opened are closed again, and what it stored is gone from the storage. The phone's key stays used after an undo.
- **What it takes** is a plan computed each time, never stored: the food's own lots first, then those that stand for it, the opened one, then what ends soonest; 95 % of an amount is enough. The user sees every lot as a field, also the spoiled
  ones (empty, so only taken when typed). What is missing is said in the row; there is no question.
- **A package of unknown size, and a staple, give nothing by themselves.** The first can be typed in packages.
- **Only the user's own recipes are cooked**, today or on a day before, never ahead: planning is phase 5.
- **The storage**: storing is off at first, then as the recipe's last cooking was. It adds to what is stored and keeps the older day, so the date errs to the safe side. A storage past its day is closed as thrown away, an empty one as eaten up; an undo opens it again.
- **No double counting**: a logged recipe takes from its storage only, as before, never from the ingredients. Cooking twice on purpose is two cookings.
- **Stands for** is remembered only when the user says so: ticked in **Cooked**, **It is at home** on the recipe, or **Remember it** at the model's guess. A lot that is only a name is not linked but becomes the food, so it matches everywhere.
- **Users without an inventory** do not see the section on the recipe.
- **The model**: `recipe_cooked` proposes in the chats and cooks at once over MCP. The same recipe proposed again takes the place of the first. Tried with Claude Sonnet.
- **The data file** has the cookings with what they took, and the *stands for* links. Storages are not in it, as before, so neither is what a cooking stored or took from one.
- **For phase 5**: `StockAdvisorService.missing` adds up what several recipes lack, each with its share.

### Decided while building phase 5

- **Planning to cook is not planning to eat.** A `PlannedRecipe` counts nothing in the diary; a planned entry does. The first reserves the ingredients and fills the shopping list, the second says what will be eaten. In the diary the plans of a
  day stand in their own strip above the meals, never among the entries.
- **Reservations are computed and only told.** Plans take one after another by day, those without a day last, each what the earlier ones leave; planned entries (60 days ahead) come before the cooking of their day. Nothing is refused because of
  them. Only planned recipes feed the list, not planned entries.
- **A plan whose day is over** reserves nothing and puts nothing on the list until it is moved; there is no question about it.
- **Cooked in one tap** cooks the plan's amount today and stores it as the last time. A cooking from the recipe's page or by the model fulfils the plan of that day, else one up to 7 days over, else one without a day; one for a later day stays. **Undo** opens the plan again.
- **The list follows the plans, the user's rows are theirs.** One row per food over all plans, in whole packages of the size known from the stock, else grams. What the user typed covers its amount first; a changed row is the user's; a removed one stays away for those plans.
- **Ran out and running low** are offers, never rows by themselves.
- **A tick by hand** puts loose goods as they stand on the list into the basket; *not food* is only ticked. A scan ticks the same food, its versions and what stands for it, or exactly the same words; another brand is said by hand and can be remembered.
- **Offline**: ticks are calls of the basket's queue, with keys, in order with the scans. A tick carries what the row said, so it works when the row is gone; one that arrives after *Done* goes to *To put away*; an untick that arrives first voids its tick. Other changes of the list need the server.
- **Food in the open trip's basket** is not at home yet, so a plan still lacks it, but its row is ticked.
- **The model** proposes with `shopping_add` and `plan_recipe` in the chats, and does it at once over MCP.
- **The data file** has the plans and the list. Imported into another account of the same server, ids that are taken there are given anew.
- **For phase 6**: `RecipePlanService.plan` and `ShoppingListService` (add, or let the plan fill it) are what the planner chat needs; `RecipePlanService.held` says what a plan gets and lacks after what others reserve.

### Decided while building phase 6

- **The planner is a conversation of its own** (`CookingPlannerService`, the task `PLANNER` with its own model and prompt), reached from the inventory, the shopping list and the recipes. It ends in a card per dish, the only thing that saves.
- **The source is enforced, not asked for.** `propose_dish` takes a page's address only when that page was read in the conversation, and an answer to tap only a page the search gave. A recipe with neither a page nor an own recipe
  has to say who wrote it: the user, or the model because it was asked to, which the card and the recipe's notes say. Without the web search the planner says so and asks for a recipe.
- **One tool for a whole dish** (`propose_dish`: the ingredients, steps, replacements), beside `find_ingredients` for all of them at once, `ask_user`, `food`, `drop_dish` and the inventory's reading tools. Few rounds, short answers. The server
  computes the nutrients, the day's budget and what is at home; the model only names foods.
- **Confirming is all or nothing and once**: the recipe, its new foods, what stands for what and the plan in one transaction; the shopping list follows the plan. Confirmed again it does nothing more. Planning and the list can be left out.
  A confirmed dish is changed on its recipe's page, not in the chat.
- **An own recipe cooked as it is** is only planned; a changed one becomes a copy.
- **An ingredient no database has** becomes the user's food without values, made only on confirming; the card names it. Salt and water count as known, since they have no calories to miss.
- **Replacements** for the country (`UserSetting.country`) are said on the card with what they change, and are in the recipe's notes with the steps and the origin; `sourceUrl` is the page. The country is proposed from the language of the interface, except English, which
  belongs to no one country, and is saved only when the user says so.
- **The card reckons with the stock less what others reserve**, for the day on it; a past day counts as today.
- **A turn runs on the server**, so it goes on when the page or the app is closed. Stopped or failed it leaves the message, which can be asked again.
- **The conversations** are `recipe_chats` with keys of their own (no migration); the 30 newest are kept. They are not in the data file; the recipes and plans confirmed in them are.
- **Prompt caching**: the system prompt has nothing that changes within a conversation. The day and the dishes on the screen follow the user's words and are kept with the message as they were sent.
- **Over MCP** an agent has its own chat and web, so only `save_recipe` was missing: the same checks, saved at once, planned with `plan_recipe`.
- **A rest of less than a gram** (bought in whole grams for a recipe that needs a part of one) is taken with the rest of the lot, when it is at most a tenth of it.
- **Left open**: photos in the planner (a page of a cookbook goes to the recipe assistant), one confirmation for several dishes, a shop's own offer or prices, and scaling a recipe's times.

### Whose it is (decided 2026-12-25)

**One user's**, like the foods and the diary: every entity is an `OwnedEntity` read with `findAllForUser`, and nobody else sees it. People
who share a fridge either keep it in one account or each keep their own; what one eats does not come off the other's. A household's
common inventory is not planned.

### Data

New tables (one migration per phase; phase 1 is `V10`, phase 2 `V11`, phase 4 `V12`, phase 5 `V13`). Columns only for what is searched or summed, the rest `@ExtendedAttribute`. Phases 3 and 6 needed no table.

| Entity | What it holds |
|---|---|
| `StockPlace` | the user's place: name, order, kind (the enum `StoragePlace`: fridge, freezer, room: how long food keeps depends on it), whether it is *To put away* |
| `StockItem` (a lot) | food, place, package size and kind of amount, date and its kind (use by, best before, estimated), opened on, bought on, price and currency, status (open, thrown away), the trip it was bought on, its barcode, photos and what was read from them |
| `StockMove` | item, kind, amount (signed), day, the diary entry or the cooking it comes from, the phone's key |
| `Cooking` | the recipe, how much of it, day, the storage it went into and the grams, what it took from other recipes' storages, the phone's key |
| `ShoppingTrip` | open or done, day, shop |
| `Receipt` | status (waiting, running, failed, draft, done), day, shop, time, total, currency, its lines, its photos or PDF, the trip it completed, the phone's key |
| `StockLink` | the food in stock that stands for another food; the shop's receipt text that means a food |
| `PlannedRecipe` | the recipe, how much of it, the day or none, whether it feeds the list, the cooking that fulfilled it, the phone's key |
| `ShoppingItem` | a row of the user's one list: food or words, amount, status (open, ticked, bought, dismissed), where it comes from, for which plans, what ticked it, the phone's key |

Batches stay as they are and are shown beside the items. The data file (export and import), the trash, cleanup and account deletion cover the new entities in the phase that adds them.

### Tools of the language model

- `inventory` (all, expiring, a place, words), `cookable_recipes`, `inventory_add`, `inventory_take`, `inventory_move`, `recipe_cooked`, `shopping_list`, `shopping_add`, `plan_recipe`: for the
  diary's chat, the recipe assistant and MCP (reading with the read scope, changes with write).
- **"What should I eat?"** joins what is at home with what the model can read already: what is left of today's budget and targets, the
  nutrient gaps, the recipes and how often they are eaten. What ends soonest and the leftovers come first. A suggestion can be put into the diary
  as planned.
- What is past its use by is given to the model as spoiled, so that it does not suggest it.

- `save_recipe`: over MCP only, a recipe with its source; in the planner `propose_dish` puts it on a card instead.

### Phases

Each is useful alone and ends with web, API, iPhone, Android, every language, manual and tests.

1. **Inventory** (built). Places, items in packages, staples, dates and their estimate, **To put away** and the putting away, the phones' shopping mode, adding by barcode, search and photo, taking
   off by logging, throwing away, the expiring card. *Done when* a week of shopping and eating needs no correction but the forgotten ones.
2. **Receipts** (built). A receipt (photo, PDF) becomes a list to confirm, which goes to **To put away**. The shop's short names ("RAJČ.CHERRY
   250G") are read by the model and remembered, so the same product is known the next time. What is not food is left out. The same receipt
   twice is noticed (shop, time, total), and a receipt of a scanned trip only completes it.
3. **The model knows what is at home** (built). The tools above, "what should I eat", "what can I cook" from the user's own recipes, MCP.
4. **Cooking takes from the stock** (built). **Cooked** on a recipe with its preview, stands-for links, what a recipe lacks.
5. **Shopping list and planned recipes** (built). The list (by hand, from what a recipe lacks, from staples running low), ticked in the shop, also
   offline; ticked items go to **To put away**. A recipe planned for a day reserves its ingredients.
6. **The cooking planner** (built). A chat: "I want to make Salisbury steaks". It asks what it needs to know (which meat, for how many), finds a real
   recipe with the web search and names its page, compares it with the stock, and proposes replacements that shops of the user's country have (the
   country is in Settings). The result is one card with the recipe, its source, what is at home and what is to buy. It does not invent a recipe; a replacement
   is marked as one. Nutrients come from the foods, never from the page or the model.

### Risks

- **Upkeep**: the stock drifts from what is really at home, and that is accepted: some logging is better than none, more than there is can always be logged, and an empty
  shelf is seen anyway. So nothing asks, warns or reconciles to keep it exact; *Ran out* puts a food right in one tap. The first phase is used for some weeks before the next ones are built on it.
- **Dates**: an estimate must not read as safety. It says it is one, and a printed use by is never lengthened, except by freezing, which the user
  says.
- **Two devices at once**, one of them offline: moves add up in any order, so nothing is overwritten; an item can end below zero then,
  and shows as empty.
- **Matching** foods wrongly takes the wrong item: the entry shows what it took, and one tap undoes it.

### Decided with the plan

- Logging takes from the stock by itself, shown on the entry, with undo.
- Prices are kept when a receipt gives them, never asked for.
- Any shop's receipt is read by the model; there is no list of supported shops.

## Lab results

Blood tests belong on the same timeline as intake: "the diary says iron is fine, but ferritin is low" is
the question micronutrient tracking exists to answer. Interpretation stays with a doctor; nomd shows the numbers next to
each other.

**Built** (the Bloodwork tab, `BloodworkPart`): a report per blood draw (`LabReport`: the day the blood was taken,
required, a column; the time, the lab, a note, the results as JSON and the uuids of its files: the lab's PDF and photos, resources linked to it), typed in or read by the language model from the
lab's PDF or photos (`BloodworkFilesDialog`, `labReportFromDocuments`, the tool `fill_report`). The model's report comes
back unsaved: the user checks it and saves it. A result keeps the marker's code, the printed name, the value (or a text
such as "<0.5"), the unit and the lab's range; the flag low/high is computed from that range. Markers are a catalog
(`LabMarker`, 63 common ones in 13 groups, translated) plus the user's own (`OwnLabMarker` in the user's settings: a
test the catalog lacks becomes one when its report is saved; renamed, given a unit and group, removed when unused). A
graph shows one marker over the reports with its range, in the unit of its latest result. Not built yet from the plan
below: remembering a lab's names without the model, LOINC codes, a canonical unit
across labs, the links to nutrition, and MCP and the data file for reports. The API (`LabApi`: the markers, reports with
their results and files, a marker's history, `POST /assistant/bloodwork` filling a report unsaved) serves the iPhone's
More → Bloodwork: the list, a report, a marker's history graphed with its range, entering or editing a report, and
reading one from photos or PDFs to check and save with them.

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

## Who wrote and who verified the code

Taken over from the sibling projects Joi and vtes. The point is cost: a cheaper model may write code, and the
strongest one reads it later, in batches, on the user's request. The longer the wait, the more later commits build on a
mistake, so the user verifies at the end of a feature. [verification.md](verification.md) at the root has three parts:
the list of unverified commits, a table of verifications (date, the model id that verified, the reasoning level it ran
at, the commits it checked, notes on how) and a table of who wrote each commit, each row written in that commit by its
author (who alone knows it) and keyed by the commit's parent, since a commit cannot contain its own hash. A commit with
no row (a person's, a forgotten row) is unverified, so a gap never passes for a verified commit; the commits made before
the log existed are unverified, and the first verification goes over the whole code. The verifier is
`claude-opus-5-5` or its successor `claude-opus-5-6`, at `medium` reasoning: **a commit it writes is verified as it is written**, its "Written by" row
saying so; only commits by other models wait on the Unverified list. A verification runs only when the user asks; it
reads the code around each diff, fixes what it finds, and its own fix commits are verified with it. A verification row
records that a model reviewed the commits, not that they are correct. Verified history is never rebased or squashed.
The rules are in `CLAUDE.md`. The model id is not written into commit messages, nor `Co-Authored-By`.

## Roadmap

1. **Import and matching harness**: load the food databases (done: USDA and ten national tables), nomd's data file
   (done: foods, diary, biometrics, exercise, targets), the Cronometer data converted to it (done privately), match (done privately), and report the validation
   numbers.
   Proves the hardest part before any UI exists.
2. **Server and web diary**: platform app skeleton (done), data model (done), body and daily energy settings (done), food database, diary, targets, day view,
   custom foods, recipes (diary done: table, groups, finished days, calendar, information panel; dashboard and
   statistics graphs done).
3. **Language logging**: text logging, label OCR (done: foods from label photos, logging from photos, the recipe assistant), the web search of the models (done), recipe import.
4. **API and MCP**: routes, `nomd-protocol` (done: the HTTP API and its schemas), the MCP endpoint (done: `NomdMcpTools` on the platform's endpoint, the authorization code grant for agents' apps), outgoing webhooks (done: signed events of the diary, retried, Settings → Webhooks).
5. **Kitchen** (done): cookware (the kitchenware section, reading a piece from photos, a recipe weighed in a container), the weighing calculator (web and the phone apps), stored recipes as batches with what is left, logging by weighing what is left, their expiry hidden from the diary's search, and the language model gauging how long they keep.
6. **Phone apps**: logging, scanner, calculator (done on iOS: every feature but the advanced settings), HealthKit (done: Apple Health read and nutrition written), Android (done: the same features, Health Connect, tablets); voice logging to do.
7. **Supplements and labs**: stacks with upper limits (done), blood tests (done: the Bloodwork tab, typed in or read from the lab's PDF or photos, markers graphed over time; on the API and the iPhone too; links to intake later).
8. **Analysis**: weight trend and energy estimate (done: Statistics on the web and iPhone, the API and MCP), nutrient gaps from the user's own food (done: the same places), labs next to intake,
   correlations with sleep, HRV and weight.
9. **AI evaluation of the day** (done): the diary's Evaluate sends the day to the language model with the user's
   prompt templates and tools to look into foods and recipes, and keeps its comment on the day; the diary's chat
   (done) asks the same model anything about the diary.
10. **Sharing** (done): foods, recipes and meals offered to other users of the server, see [Sharing between users](#sharing-between-users). **Later**: shared batches and cookware, export to Cronometer CSV, the manual in the interface's other languages (English done). (The interface in the platform's nine languages,
    web and iOS, is done: see [Translated names](#translated-names).)
11. **Translated names** (done): food and exercise names come in the databases' language (mostly English). An
    administrator translates a whole database into a language (Admin → Food databases, see
    [Translated names](#translated-names)) with a model chosen for it, so its foods are shown and found in that
    language; the original names stay stored and searchable.
12. **Inventory** (done: the food at home, putting away, the phones' shopping mode, receipts, what to eat and what to cook, cooking from the stock, the shopping list with planned recipes, the cooking planner): what is at home and until when, what to cook from it, what to buy, see
    [Inventory, shopping and planned cooking](#inventory-shopping-and-planned-cooking).

## Open decisions

- Monounsaturated fat comes out systematically higher from the open databases than from Cronometer's (NCCDB) for the
  same diary, across every database, while total fat agrees: find out whether it is a difference of definition (cis
  only, or counted from the fatty acids) before trusting either.
- How far to go with nutrients Cronometer had and USDA lacks for a matched food: leave unknown, or fill from a similar
  food with the source shown.
- Whether to keep the raw Garmin heart-rate series.
- Whether Foundation Foods' total folate (417) may stand in for folate DFE where the food is neither enriched nor
  fortified (it is equal then), and how an import would know that.
- Plate photos at all, given how poor portion estimates from photos are.
- Which shops' receipts to support first, and in what form (photo, PDF, the shop app's export).
- Whether a GDPR export from Cronometer (a data request under Articles 15 and 20) replaces the data read from its web
  app or only checks it.
