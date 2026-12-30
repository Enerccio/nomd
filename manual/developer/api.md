---
label: HTTP API
icon: plug
order: 740
covers:
  - nomd-protocol/src/main/resources/nomd-protocol
  - nomd-protocol/src/main/java
  - nomd-server/src/main/java/com/github/enerccio/nomd/api
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/transfer
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/DataTransferService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/HealthSyncService.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/api
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/webhook
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/collections/WebhookEvent.java
  - nomd-server/src/main/java/migration
verified: d234179
---

# HTTP API

nomd's HTTP API is what the phone apps use, and what a script or another program can use. It covers everything a phone user does
without the web. An agent uses a part of it through the MCP endpoint (see the end of this page).

## The source of truth: nomd-protocol

`nomd-protocol` holds the wire format, in `src/main/resources/nomd-protocol`:

- `openapi.yaml`: the routes (OpenAPI 3.1), one entry per route of the `api` package;
- `schemas/*.schema.json`: one JSON Schema (2020-12) per message, with `$id` `https://enerccio.github.io/nomd/protocol/<Name>.schema.json`.

The schemas are the source of truth. The clients' records are **generated** from them: Swift (`SwiftGenerator`, see [iOS app](ios-app.md)) and
Kotlin (`KotlinGenerator`, see [Android app](android-app.md)). `NomdProtocol` (Java) carries the constants: `VERSION` (`0.1`, the same as
`info.version` of `openapi.yaml`), `API` (`/api/v1`), `PAIR_SCHEME` (`nomd`) and `RESOURCE_ROOT`. The Java records that follow the
schemas are not written yet.

Versioning is `major.minor`: a minor version only adds fields and calls, and clients ignore what they do not know. A new major
version gets a new path.

**Changing the API** means, in this order: the schema (new or changed), `openapi.yaml`, the route in the `api` package, then
`mvn -Pswift,kotlin process-test-classes -pl nomd-protocol` to regenerate the apps' records, and a test in `NomdApiTest`.
`SchemaFilesTest` fails on an invalid schema or one whose `$id` does not match its file; `SwiftGeneratorTest` and
`KotlinGeneratorTest` fail when the generated code is stale.

## Routes

All paths are under `/api/v1` (the platform's `ApiServlet`). `ApiDispatcher` of the platform authenticates the call, runs it as the
key's user, checks the scope and maps exceptions: `IllegalArgumentException` is 400, `IllegalStateException` is 409 (not possible
now: no model set up, a model that cannot see photos), and so on. The body of an error is `ApiError` (`{"error": "..."}`).
401 is no valid key, 403 not the user's (a shared food cannot be changed), 404 not found.

The areas, each a bean that gives its routes (`NomdApi.Area`), registered with the dispatcher by `NomdApi` when the application
starts:

| Class | What it covers |
|---|---|
| `DiaryApi` | a day (entries, exercise, measurements, supplement ticks, the budget, the water: drunk, in the food and estimated for foods without a value (`WaterEstimateService.inFood`), finishing, the note, the evaluation, the user's message to the evaluator (`opinion`, also in `PUT /days/{day}`), the meals skipped or planned to be: `skippedMeals`, changed with `skipMeal` of `PUT /days/{day}`, the calories saved around the day: `saving`, changed with `saveEnergy`, whether it is a holiday and what that adds: `holiday`, set with `holiday`), the calendar, entries (`planned` on adding and changing, `POST /entries/{entry}/eaten` for a planned one, edit, copy, `POST /entries/replace` (`EntryReplace`: another food for entries, each keeping its weight, `DiaryEntryService.replaceFood`), `GET /diary/search` (entries by words, days, meal and a nutrient's amount, back or forward from a day, `DiaryEntryService.search`), arrange: `POST /days/{day}/arrange` puts entries into a group in an order (with `bundle` and `join`, the entries of `join` join that group of foods), the day's entries come in each group's order; groups of foods: `bundle` and `bundleName` on entries, `POST /days/{day}/bundles`, `PUT` and `DELETE /days/{day}/bundles/{bundle}`, `POST /days/{day}/unbundle`, each answered with the day), biometrics, exercises |
| `FoodsApi` | a recipe's deep frying (a food's `frying` and `RecipeInput.frying`: the oil row stays out of `ingredients`), food search, barcode lookup, `GET /foods/find` (the user's own foods by words of the name, brand, category, aliases or notes, kinds, category, days made, a nutrient per 100 g and notes, back or forward, `FoodService.searchOwn`; a summary carries the food's `notes`), own foods with their photos (a food's `photos`, the main one first: `GET /foods/{food}/photos/{photo}`, `POST /foods/{food}/photos` adds one, `DELETE` takes one off; `PUT /foods/{food}/photo` replaces only the main one; a product without one has Open Food Facts' photo there, see [Food databases](food-databases.md#the-photos-of-open-food-facts)) (`carbsWithoutFiber`: carbs sent as a European label prints them, stored as the total by `Carbs`), duplicating, recipes with a preview |
| `SupplementsApi` | supplement stacks, kitchenware (cookware): a piece's `photos` are ids, the main one first (`GET /cookware/{piece}/photos/{photo}`, the main one also `GET /cookware/{piece}/photo`); a `CookwareInput` adds `photo`/`photos` and takes off `removePhotos` |
| `StorageApi` | stored recipes (`BatchService`): `GET /storage` (the open ones), `POST /foods/{food}/storage` (store it, `StoreInput`), `PUT /foods/{food}/storage` (`StorageInput` replaces it: a cookware or keep-for days left out is none; place and made-on stay when left out), `POST /foods/{food}/storage/weigh` (`StorageWeigh`: the scale, with the lid, optionally moved into another piece), `POST /foods/{food}/storage/close` (`finished` or `discarded`), `PUT /foods/{food}/eaten` (`EatenInput`: marks the recipe eaten up or not, stored or never stored, `BatchService.setEatenUp`; answers with the food, whose `eatenUp` tells it), `POST /assistant/storage` (the storage assistant: `StorageRequest` with the conversation, answered with the text and the storage). A summary of the user's recipe carries its open `storage`; the search's `hideExpired=true` leaves out recipes past their use-by day or thrown away; an entry with `remaining: true` (and `withLid`) is logged by what is left: its amount is the scale, the server logs the difference |
| `InventoryApi` | the [inventory](data-model.md#the-inventory): `GET /inventory` (places, lots, the open trip, settings), places, lots (`/inventory/items/{item}` and its actions `open`, `close`, `take`, `discard`, `ranout`, `restore` (undoes either), `move`, `put`, `estimate`, `lookup`, `photos/{photo}`, `read`, `confirm`, `drop`), `GET /inventory/used-up`, `/inventory/barcode/{barcode}`, the shopping (`/shopping/trips...`, `/shopping/scans/{scan}/count` and `/photos/{photo}`; `{trip}` may be `current`), `POST /inventory/dates` (dates read from photos, nothing changed) and `GET /statistics/wasted`. A phone's scans carry a `key`: the same key again gets the same answer. `GET /inventory/cookable` is the recipes against the stock (`RecipeMatches`, no model) and `POST /inventory/proposals` applies the changes a model proposed and the user confirmed (`StockProposals`, all or none). `GET /foods/{food}/cooking` is the plan of cooking so much of a recipe (`amount`, `portion`), `POST` there cooks it (`CookingInput` with a `key`), `/cookings/{cooking}` reads and undoes (`DELETE`) one, and `/inventory/stand-ins` has the foods that stand for others. An entry of the diary has `stock` (what it took); `fromStock: false` in an `EntryInput` keeps it off |
| `ShoppingApi` | [planned recipes and the shopping list](data-model.md#planned-recipes-and-the-shopping-list): `GET`/`POST /plans` (`PlannedRecipeInput` with a `key`), `PUT` (`someDay` takes the day away) and `DELETE /plans/{plan}`, `POST /plans/{plan}/cooked` (`key`; answers the `Cooking`); `GET`/`POST /shopping/list`, `PUT`/`DELETE /shopping/list/{item}` and `POST .../tick` (`ShoppingTick`: a `key`, `ticked: false` takes it back, `of` names the tick, with what the row said, `scan` the scanned goods it is) answer the whole `ShoppingList`. `ScanAnswer.ticked` is the row a scan ticked, `DiaryDay.cooking` the plans of the day, `DiaryCalendar.cooking` the days with one, `CookingInput.plan` the plan a cooking fulfils |
| `ReceiptsApi` | [receipts](data-model.md#receipts): `GET`/`POST /receipts` (`ReceiptInput`: the files in base64 and a `key`; answered at once, read in the background: ask `GET /receipts/{receipt}` until its `status` is `draft` or `failed`), `PUT /receipts/{receipt}` (shop, day, time, total), `PUT /receipts/{receipt}/lines/{line}`, `POST .../read` (again), `POST .../confirm` (409 when it repeats one, unless `again`), `GET .../files/{file}`, `DELETE .../files`, `DELETE /receipts/{receipt}`, `GET /receipts/links` and `DELETE /receipts/links/{link}` (the remembered texts). `GET /inventory` has the open ones in `receipts` |
| `ProfileApi` | the profile (body and daily energy), targets (read only), statistics (`/statistics/trend`: the weight trend and the energy spent, `WeightTrend`; `/statistics/gaps`: the nutrient gaps of the finished days with the user's foods that would close them, `NutrientGaps`; `/statistics/sources`: the foods that gave a nutrient, `NutrientSource`), the catalog of nutrients (the user's own ones last, with `own` and their targets; `units` where a nutrient can be shown in more than one, from `InputUnit`), metrics and activities |
| `AssistantApi` | logging and foods from words, photos and PDFs (a message's `documents`), the recipe assistant (and its kept conversation, `GET`/`DELETE /assistant/recipe/chat/{recipe}`), kitchenware from photos, the diary chat (its answer's `changes` are proposals for the inventory, as the recipe assistant's), `POST /assistant/eat` and `/assistant/cook` (suggestions from the food at home, with `state` when there is none; `POST /assistant/log/accept` with `planned` and `time` puts one into the diary), the cooking planner (`GET`/`POST /assistant/planner`, `GET`/`POST`/`DELETE /assistant/planner/{chat}`, `POST .../stop`, `PUT`/`DELETE .../dishes/{dish}`, `POST .../dishes/{dish}/confirm`: the answer is made in the background, ask while `working`; confirming again changes nothing), the frying estimate (`POST /assistant/frying`: the recipe's draft, its `frying` and the user's message with photos; it answers the `crumbs`, the `loss` and the `reason`, nothing saved, `DiaryAssistantService.estimateFrying`), the food finder (`POST /assistant/find`: `kinds` and the conversation; the answer's `foods` are those the model shows, `DiaryAssistantService.findFoods`) |
| `ReviewsApi` | the reviews of a period: `GET /reviews`, `POST /reviews` (`ReviewRequest`: a week or a month by any day of it, or days from and to; waits for the model, as the evaluation does), `GET`/`DELETE /reviews/{review}` |
| `SharesApi` | foods, recipes and meals offered between users (`FoodShareService`): `GET /shares` (received, sent and the people shared with), `POST /shares` (`ShareInput`: the login, a `food` or `entries`; the same food to the same person again is an update), `GET /shares/{share}` (`ShareLook`: what accepting would do, which parts the user has), `POST /shares/{share}/accept` (`ShareAccept`: `update` onto the user's copy, or a meal's `day`, `mealGroup`, `planned`), `POST /shares/{share}/decline`, `DELETE /shares/{share}` (the sender's) |
| `HealthApi` | `POST /health/sync` from the phone's health store |
| `LabApi` | bloodwork (`LabReportService`): `GET /lab/markers` (the catalog's and the user's own, with `measured`), `GET`/`POST /lab/reports`, `GET`/`PUT`/`DELETE /lab/reports/{report}` (`LabReportInput`: results given replace the report's, files given (a PDF kept as it is, an image through `Photos`) are added, fields left out stay), `GET`/`DELETE /lab/reports/{report}/files/{file}`, `GET /lab/history/{marker}` (the marker's results, the earliest first), `POST /assistant/bloodwork` (`BloodworkRequest`: the model fills a report from photos and PDFs, `labReportFromDocuments`, answered unsaved in `BloodworkAnswer`). A result names its marker by code; a result with a name and no marker becomes one of the user's own markers |

**A turn sent again.** iOS cuts the connection of an app in the background while the server still works on a turn of the
language model. So every `POST` goes through `ApiTurns` (in `Routes`): one with `?turn=<key>` keeps its answer for 15
minutes under the user, path, key and the body's hash, and the same request again gets that answer, or waits (up to 10
minutes) for the turn still running; a failed turn (an exception, a status of 400 or more) is not kept. The iPhone's
client sends every turn of the assistant with a new UUID and sends it again with the same one when the connection was
lost (up to five times), not when it ran out of time.

Not in the API: prompt templates, nutrition labels, meal groups and other advanced settings, administration. Those stay in the web.

An area is written with the small DSL `Routes`:

```java
return new Routes("Diary")
        .get("/days/{day}", "A day", this::day)
        .post("/days/{day}/entries", "Logs a food", this::addEntry)
        .list();
```

`GET` needs the scope `read`, every other method `write`. `Routes` derives the path parameters from `{name}`. A handler takes an
`ApiCall` and returns an `ApiResponse`; `ApiJson` has the helpers (`body`, `string`, `requiredString`, `number`, `objects`, `ok`,
`done`, `array`), and `ApiViews` builds the JSON of the objects (a food as a summary or whole, an entry, an exercise, a
measurement) in the shapes of the schemas. `ApiViews.foodId` is a food's uuid, or `source:sourceId` for a database food that is not
cached yet; the API takes either. Names are given in the user's language (`UserLanguage`; translated names of foods and the names
of nutrients and metrics). A photo that arrives goes through `Photos`: refused when it is not an image, else turned upright and scaled to a JPEG of at most `PhotoLogDialog.MAX_SIDE` px on the longest side, as the web's photo dialogs do.

To add a route: add it to the area's `Routes`, add it to `openapi.yaml` and its messages to `schemas/`, add a bean for a new area in
`services-config.xml`. `NomdApiTest` calls the routes through the dispatcher (no HTTP) and validates each answer against its schema.

The server also describes itself: `GET /api/v1` lists the routes it has (the `Routes` tag and summary are used there).

## Authentication

The platform's, used unchanged (its manual has the details):

- **API keys**: a key made in Settings → API keys, sent as `Authorization: Bearer <key>`.
- **OAuth for devices** (`OAuthServlet`): the platform's endpoints `/.well-known/oauth-authorization-server`,
  `/oauth/device_authorization`, `/oauth/token`.
  - the **password grant** (`grant_type=password`, login and password): what the iOS app's login form uses;
  - the **device grant** (RFC 8628): the app shows a code, the user approves it in the web;
  - **pairing**: Settings → API keys → Pair a device shows a QR code of `nomd://pair?server=...&offer=...`; the phone's camera
    opens it in the app, which sends the `offer` back as `pairing_offer`, and the screen that showed the code approves the device by
    itself.

  - the **authorization code grant with PKCE** (`/oauth/authorize`, `/oauth/register`): what an MCP client (an agent's app) uses.
    It finds the server from the `401` of `/api/v1/mcp` (`WWW-Authenticate: Bearer resource_metadata=...`,
    `/.well-known/oauth-protected-resource`), registers itself, and sends the browser to `/?authorize=<request>`, where `Main`
    opens the platform's `AuthorizationDialog` after the login. The bean is `AuthorizationCodeServiceImpl` in
    `services-config.xml`.

  An access token is short-lived and is renewed with the refresh token (`NomdClient` does that, one refresh at a time).
- Both the OAuth login and the API for every user are **on by default in nomd** (`ApiAccessServiceImpl` in `services-config.xml`:
  `defaultOauth`, `defaultEveryone`); an administrator changes that in Admin → API access. The address devices are sent to is
  `nomd.api.public-url` when a proxy hides it.

## nomd's data file

Not part of the HTTP API: the Diary part's export and import (`DataTransferService`, `exportData`, `importData`; an `Upload` and a
download in `DiaryPart`). The format is `NomdFile.schema.json` (format `nomd`, version 1), the records are `domain.transfer.NomdFile`.
A converter from another program writes the same file.

- Sections, all optional: `foods` (own foods, recipes, supplements), `diary` (days with their entries, the completed flag and the
  note), `biometrics`, `exercise`, `targets`. An import changes only what the file has.
- Every food has an `id` unique in the file. Ingredients and diary entries refer to a food of the file (`ref`) or to a food on the
  server by `source` and `sourceId`. An export writes own foods by their uuid and shared ones by source and id, so a file moves an
  account to another server that has the same databases.
- An import finds a food again by `source` + `sourceId`, else by `id` as the uuid of an own food, else creates it, so importing again
  updates. A diary day of the file **replaces that day's entries**; exercise is replaced by day; a biometric is updated when the
  same metric, time and origin is there; a target replaces the nutrient's target. The same file imported twice changes nothing.
- Unknown nutrient codes, foods not on the server and amounts that cannot be resolved are warnings (`Result.warnings`), not errors.
- A recipe is computed from its ingredients unless `valuesAsGiven` keeps the file's values.

## The health sync

`POST /health/sync` (`HealthApi`, `HealthSyncService`): the app sends the measurements and workouts of a **window** (`from`, `to`,
`metrics`, `samples`, `workouts`, `source`), and the server makes its rows of that origin in the window the same: it adds, changes
and removes. Rows of other origins (typed by the user, imported) are never touched; a finished day's workouts are left as they are.
Measurements are keyed by metric and time (origin `apple_health`), workouts by the health store's id (`apple_health:<id>`). See
[iOS app](ios-app.md).

## Webhooks

nomd tells other programs about a user's diary as it happens: the user's webhooks (Settings → Webhooks, the platform's
`WebhooksView`) get a `POST` of each event. The webhooks are the platform's (llm-vaadin-commons, its manual's page *Webhooks*:
storing, signing, sending, retrying, the settings' tab); nomd gives the events: `WebhookEvent` (a `WebhookEventType`) and
`WebhookEvents` (the `WebhookEventSource` bean, which makes their data and the scheduled ones). The format is in `nomd-protocol`: the `webhooks` section of `openapi.yaml` (one entry per event) and the
schemas `WebhookEvent` (the envelope), `WebhookActor`, `WebhookEventType` and `WebhookData` (the fields of every event, with which event has which).

```json
{"id": "6f1c…", "type": "diary.entry.added", "version": 1, "createdAt": "2026-12-05T08:31:02.114Z", "user": "alex",
 "day": "2026-12-05",
 "data": {"entryId": "…", "mealGroup": {"key": "breakfast", "name": "Breakfast"}, "food": {"id": "…", "name": "Rye bread"},
          "grams": 80, "portion": {"name": "1 slice", "count": 2}, "time": "08:30",
          "energy": 200, "protein": 6.4, "carbs": 38, "fat": 1.2}}
```

- **Headers:** `Content-Type: application/json`, `X-Nomd-Event` (the type), `X-Nomd-Delivery` (the event's `id`),
  `X-Nomd-Timestamp` (unix seconds), `X-Nomd-Signature: sha256=<hex HMAC-SHA256(secret, timestamp + "." + raw body)>`; the key is
  the UTF-8 bytes of the secret as shown. A receiver checks the signature over the raw body, refuses an old timestamp, ignores an
  `id` it has seen (a retry after a lost answer) and a type it does not know.
- **Actor** (`WebhookActor`, the schema `WebhookActor`): an event of a change made by a call of this API or of the MCP server has
  `actor` (`key`, `name`, `kind`: the credential that made it), so a receiver that changes things itself, with its own key, can
  tell its own changes from the others' and not hear of them: it reads its key's uuid once from `GET /me` (`key.uuid`) and ignores
  the events with that `actor.key` (Joi's nomd extension does). The platform's `ApiDispatcher` sets the actor for the time of a call (an API route or an MCP
  tool) on the thread that runs it and `WebhookServiceImpl` writes it into the envelope, on the request's thread, before the delivery is stored. A change in the web app, by a schedule or by nomd itself has no
  `actor`. A device's access token is a new credential every time it is refreshed (`kind` `oauth`, `local` for a client on the
  server's machine), so only a key the user made (`kind` `key`) is a stable identity: give such a receiver a key of its own.
- **Events** (`WebhookEvent` enum, `WebhookEvents` makes their data): `diary.entry.added` / `changed` / `deleted`,
  `diary.day.finished`, `diary.evaluation.ready` (a finished day) and `diary.evaluation.unfinished` (a day not finished yet), `budget.exceeded` (today only, once a day), `targets.short` (macronutrients and water; the water drunk and in the food
  together, as the diary's water bar) and
  `diary.nothing_logged` (at the webhook's hours of the user's day: 20 and 14 unless the user sets others, kept in the
  webhook's `hours` by event code), `biometric.recorded` (manual measurements and a phone's weight
  and body measurements; never a private body photo or a picture), `summary.weekly` (once the week of the user's language has
  started, about the week before, with its `cheatMeals`), `diary.cheat.changed` (a day's cheat meal set or taken back, or a
  repayment of one changed), and the platform's `ping` (Send test). The entries of a cheat meal's day carry `cheatMeal`, and
  `diary.day.finished` and `budget.exceeded` the `cheat` that concerns the day (the API's `DayCheat`). They are made in the services (`DiaryEntryServiceImpl`,
  `DiaryDayServiceImpl`, `BiometricServiceImpl`, `HealthSyncServiceImpl`), so the web, the API, MCP and the phone all fire them; an
  import of the data file does not.
- **Delivery:** `WebhookService.publish` stores a `WebhookDelivery` per webhook in the transaction of the change; after it commits
  the platform's `WebhookWorker` (one daemon thread) sends it with `WebhookSender`. A 2xx answer delivers it; otherwise it is tried again with the
  same id after 1, 5 and 30 minutes, 2 and 12 hours (`RETRY_MINUTES`), then marked failed. The thread also looks every 20 seconds
  (retries, deliveries a restart left), makes the scheduled events every minute as each user (`ApiRequestAttributes`; it calls `WebhookEvents.runScheduled`), and deletes
  deliveries older than 30 days. The HTTP call is never inside a transaction.
- **Who and where:** only an administrator or a user with the platform's permission `NOTIFICATIONS` has webhooks; the address is
  checked with the platform's `OutboundAddressGuard` (public addresses only, connected to the address that was checked) unless the
  permission's `notificationsAllowLocal` allows local ones. The permission is checked again at every attempt. The secret is stored
  encrypted (`EncryptedStringConverter`); redirects are not followed; the URL is never logged.
- **Tests:** `WebhookTest` (a receiver on the loopback: signature, retries, the guard, every event, the actor of an API call, each body against the schema).

## MCP

`POST /api/v1/mcp` is the platform's MCP endpoint (`McpServer`, JSON-RPC over Streamable HTTP without sessions; its manual has
the protocol). nomd gives its tools with the bean `NomdMcpTools` (an `McpToolProvider` in the `api` package), with
`instructions` for the agent:

- **The diary model's tools** (`DiaryTools`, text answers): `search_foods`, `food`, `day`, `week`, `days`, `biometrics`,
  `top_foods`, `search_diary`, through `McpTool.functions` on `DiaryAssistantService.diaryTools()` (bound with no selection; `selected_items`
  is left out, as the web's selection means nothing to an agent).
- **The inventory** (`InventoryTools`, `InventoryChangeTools`, text answers): `inventory`, `cookable_recipes` and `shopping_list` read; `inventory_add`,
  `inventory_take`, `inventory_move`, `recipe_cooked`, `shopping_add`, `plan_recipe` and `save_recipe` (`RecipeSaveTools`: a recipe with its steps and source) change it at once (`WRITE`), where the chats only propose (see [Language model](language-model.md)).
- **Routes of the API** (`McpTool.route`, JSON answers), so a tool and its route can't drift apart: reading `day_entries`
  (`GET /days/{day}`, the ids to change entries), `calendar`, `find_barcode`, `targets`, `weight_trend` (`GET /statistics/trend`), `nutrient_gaps` (`GET /statistics/gaps`), `nutrient_sources` (`GET /statistics/sources`), `catalog`, `find_activity`; logging
  `log_food` and `change_entry` (both take `planned`), `mark_eaten`, `remove_entry`, `log_exercise`, `record_measurement`, `take_supplements`, `log_water`, `finish_day`. A key
  with `READ` sees the reading ones, `WRITE` all.

The tools name foods by a number (`DiaryAssistantService.foodId`) and the API by a uuid; `ApiViews.food` takes both, and
`source:id` of a database. A portion is named by its key or its name (`DiaryApi.portionKey`).

There is **no tool that gives a food nutrient values** (`save_recipe` may make an ingredient no database has, without any): the model never invents nutrient values (DESIGN.md, Principles). A
missing food is added in nomd, from its label by the photo assistant, whose values are read from the label and not made up.
A new tool goes into `NomdMcpTools` (a route with its arguments' schema, or a function of `DiaryTools` or `InventoryTools`) and into
`NomdMcpToolsTest`; the user page `manual/user/agents.md` lists what an agent can do.
