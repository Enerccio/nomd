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
verified: d234179
---

# HTTP API

nomd's HTTP API is what the phone apps use, and what a script or another program can use. It covers everything a phone user does
without the web. An agent uses a part of it through the MCP endpoint (see the end of this page).

## The source of truth: nomd-protocol

`nomd-protocol` holds the wire format, in `src/main/resources/nomd-protocol`:

- `openapi.yaml`: the routes (OpenAPI 3.1), one entry per route of the `api` package;
- `schemas/*.schema.json`: one JSON Schema (2020-12) per message, with `$id` `https://enerccio.github.io/nomd/protocol/<Name>.schema.json`.

The schemas are the source of truth. The Swift client is **generated** from them (`SwiftGenerator`, see [iOS app](ios-app.md)); the
Kotlin client of the Android app will be. `NomdProtocol` (Java) carries the constants: `VERSION` (`0.1`, the same as
`info.version` of `openapi.yaml`), `API` (`/api/v1`), `PAIR_SCHEME` (`nomd`) and `RESOURCE_ROOT`. The Java records that follow the
schemas are not written yet.

Versioning is `major.minor`: a minor version only adds fields and calls, and clients ignore what they do not know. A new major
version gets a new path.

**Changing the API** means, in this order: the schema (new or changed), `openapi.yaml`, the route in the `api` package, then
`mvn -Pswift process-test-classes -pl nomd-protocol` to regenerate the Swift package, and a test in `NomdApiTest`.
`SchemaFilesTest` fails on an invalid schema or one whose `$id` does not match its file; `SwiftGeneratorTest` fails when the
generated Swift is stale.

## Routes

All paths are under `/api/v1` (the platform's `ApiServlet`). `ApiDispatcher` of the platform authenticates the call, runs it as the
key's user, checks the scope and maps exceptions: `IllegalArgumentException` is 400, `IllegalStateException` is 409 (not possible
now: no model set up, a model that cannot see photos), and so on. The body of an error is `ApiError` (`{"error": "..."}`).
401 is no valid key, 403 not the user's (a shared food cannot be changed), 404 not found.

The areas, each a bean that gives its routes (`NomdApi.Area`), registered with the dispatcher by `NomdApi` when the application
starts:

| Class | What it covers |
|---|---|
| `DiaryApi` | a day (entries, exercise, measurements, supplement ticks, the budget, finishing, the note, the evaluation), the calendar, entries (edit, copy), biometrics, exercises |
| `FoodsApi` | food search, barcode lookup, own foods with their photos, duplicating, recipes with a preview |
| `SupplementsApi` | supplement stacks, kitchenware (cookware) |
| `ProfileApi` | the profile (body and daily energy), targets (read only), statistics, the catalog of nutrients, metrics and activities |
| `AssistantApi` | logging and foods from words and photos, the recipe assistant, kitchenware from photos, the diary chat |
| `HealthApi` | `POST /health/sync` from the phone's health store |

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

## MCP

`POST /api/v1/mcp` is the platform's MCP endpoint (`McpServer`, JSON-RPC over Streamable HTTP without sessions; its manual has
the protocol). nomd gives its tools with the bean `NomdMcpTools` (an `McpToolProvider` in the `api` package), with
`instructions` for the agent:

- **The diary model's tools** (`DiaryTools`, text answers): `search_foods`, `food`, `day`, `week`, `days`, `biometrics`,
  `top_foods`, through `McpTool.functions` on `DiaryAssistantService.diaryTools()` (bound with no selection; `selected_items`
  is left out, as the web's selection means nothing to an agent).
- **Routes of the API** (`McpTool.route`, JSON answers), so a tool and its route can't drift apart: reading `day_entries`
  (`GET /days/{day}`, the ids to change entries), `calendar`, `find_barcode`, `targets`, `catalog`, `find_activity`; logging
  `log_food`, `change_entry`, `remove_entry`, `log_exercise`, `record_measurement`, `take_supplements`, `finish_day`. A key
  with `READ` sees the reading ones, `WRITE` all.

The tools name foods by a number (`DiaryAssistantService.foodId`) and the API by a uuid; `ApiViews.food` takes both, and
`source:id` of a database. A portion is named by its key or its name (`DiaryApi.portionKey`).

There is **no tool that creates or changes a food**: the model never invents nutrient values (DESIGN.md, Principles). A
missing food is added in nomd, from its label by the photo assistant, whose values are read from the label and not made up.
A new tool goes into `NomdMcpTools` (a route with its arguments' schema, or a function of `DiaryTools`) and into
`NomdMcpToolsTest`; the user page `manual/user/agents.md` lists what an agent can do.
