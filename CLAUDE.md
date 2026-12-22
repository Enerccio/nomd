# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

nomd: a self-hosted nutrition tracker in the spirit of Cronometer, with full micronutrients, recipes by weight, an
HTTP API and MCP server, and logging by language through OpenAI-compatible LLMs. `DESIGN.md` is the design: what is
decided, the data model, the Cronometer import, the roadmap and the open decisions. Read it before designing anything.

Status: `nomd-server` boots on the platform (login, then a workspace with the diary, the food sections and the
platform's parts); the entities, schema and services of foods, recipes, the diary, targets, biometrics, exercise,
cookware and batches exist and are tested. The diary, foods and recipes have a UI; the HTTP API (`api` package, `/api/v1`) covers what the phone apps do, and the iOS app (`nomd-ios`) uses it. The MCP server is the platform's `/api/v1/mcp` with nomd's tools in `NomdMcpTools` (no tool creates foods).

nomd is an application of the platform **llm-vaadin-commons** (git submodule `llm-vaadin-commons/`, package
`com.github.enerccio.llm.commons`, its own `CLAUDE.md` and manual): users, permissions, settings, AIs and limits,
inference, prompt templates, resources, trash and cleanup, backups, OSGi extensions, localization, the HTTP API with
keys (`/api/v1`, `ApiRoute`), the generic UI. The skeleton was ported from the sibling LingoLLM (`../lingollm`), which
is the reference for how an application of the platform is wired; Joi (`../joi`) is the reference for a protocol module
and phone apps. Don't copy platform classes into nomd: use them, and change the platform (a separate repository) only
when asked. The second submodule `llm-vaadin-commons-extensions/` holds the extensions that need only the platform.

## Modules

- `pom.xml`: the parent (`nomd-parent`), the one place with the version; aggregates the platform submodule,
  `nomd-protocol`, `nomd-server` and the extensions submodule.
- `nomd-protocol/`: the public API, JSON Schemas and `openapi.yaml` in `src/main/resources/nomd-protocol` (the source of
  truth; `openapi.yaml` lists the routes of the `api` package), Java records later. The phone apps' Swift and Kotlin clients will be generated from the schemas, as in Joi.
  `SchemaFilesTest` checks every schema.
- `nomd-server/`: the application, a WAR (Vaadin Flow UI, Spring XML without Spring Boot, Hibernate + SQLite + Flyway).
  Runs in Docker (Jetty) or as a desktop app (`src/desktop`, `DesktopLauncher`, JDK-only, never in the WAR).
- `nomd-ios/`: the iOS app (SwiftUI, iOS 17+), in the reactor only with the profile `ios` (as in Joi). `project.yml`
  (XcodeGen; `nomd.xcodeproj` and `App/Info.plist` are generated, not in git) around three packages in `Packages/`:
  `NomdProtocol` (generated from the schemas by `SwiftGenerator` in nomd-protocol's tests: never edit it, regenerate
  with `mvn -Pswift process-test-classes -pl nomd-protocol`; `SwiftGeneratorTest` fails when it is stale), `NomdClient`
  (the HTTP client, `swift test`) and `NomdApp` (the screens, iOS only). Needs Xcode and `brew install xcodegen`.
  The app's texts are English literals in SwiftUI (`Text("…")`, `LocalizedStringKey` titles of the helpers, else
  `String(localized:)`), translated in `App/Localizable.xcstrings` and `App/InfoPlist.xcstrings` (String Catalogs, the
  languages of the web); a new text needs its translations there (build with `SWIFT_EMIT_LOC_STRINGS=YES`, then
  `xcrun xcstringstool sync App/Localizable.xcstrings --stringsdata <NomdApp's .stringsdata>` adds its key).
- `nomd-android` does not exist yet.

## Environment

- JDK 25+ and Maven 3.9. Check which JDK `mvn -v` runs on; if it is older, point `JAVA_HOME` at a JDK 25+.
- The submodules must be checked out (`git submodule update --init`).
- `git-commit-id-plugin` needs a commit: until the first commit add `-Dmaven.gitcommitid.skip=true` (the WAR can't be
  packaged then, it needs `git.properties`).
- Some platform dependencies come from repositories in `~/.m2/settings.xml`, so don't move `user.home` for a dev run;
  point the data folder elsewhere with `-Dnomd.data=<folder>` instead.

## Commands

```sh
mvn install -DskipTests -pl llm-vaadin-commons/protocol,llm-vaadin-commons,nomd-protocol   # platform (its protocol, its test-jar) and nomd's protocol into ~/.m2
mvn -N install                                                  # the parent POM (needed to build nomd-server alone)
cd nomd-server
mvn test -Dvaadin.skip=true                    # tests without preparing the frontend
mvn test -Dtest=LocalizationTest               # one class
MAVEN_OPTS="-Dnomd.data=/tmp/nomd-dev" mvn -DskipTests jetty:run   # dev mode at http://localhost:8080/
mvn package                                    # WAR in target/nomd-server-<version>.war
mvn package -Pdesktop                          # desktop distribution (jlink + jpackage)
docker compose up --build                      # from the root; data in ./data
./rebuild.sh                                   # Docker server: pull, build the extensions and the image, restart
./install-extensions.sh                        # from the root: provider extensions into ~/.nomd/extensions
mvn -Pswift,ios verify -pl nomd-ios -am        # from the root: Swift protocol, swift tests, the app for the Simulator
```

The iOS app by hand: `cd nomd-ios && xcodegen`, then `xcodebuild -project nomd.xcodeproj -scheme nomd -destination
'platform=iOS Simulator,id=<udid>' -derivedDataPath target/DerivedData CODE_SIGN_IDENTITY=- build`; the app is in
`target/DerivedData/Build/Products/Debug-iphonesimulator/nomd.app`. It reaches a dev server on the Mac at localhost.
TestFlight: `nomd-ios/testflight.sh` archives, signs for the App Store (team `UN7458WJ4G`, automatic signing with the
Apple ID in Xcode → Settings → Accounts; the Apple Distribution certificate is in the login keychain) and uploads;
`--no-upload` only makes `target/export/nomd.ipa`. The build number is the commit count, so commit before each upload.
The team's notarization API key cannot sign (no cloud-managed certificates); it may upload only.

First build is slow (Vaadin downloads Node.js and npm packages).

## Architecture (as inherited from the platform and LingoLLM)

- **No separate frontend.** Vaadin components live server-side and call Spring services directly. UI under `ui.*`,
  services in `domain.service(.impl)`, repositories in `domain.repository`, entities in `domain.model`, all in
  `com.github.enerccio.nomd`. The app names itself in `META-INF/build-info/build-info.properties`
  (`application-id=nomd`: data folder `~/.nomd`, cookies, setting keys).
- **Spring wiring is explicit XML** (`src/main/resources/META-INF/spring/*.xml`, `webapp/config/`). A new
  service/repository needs a bean in `services-config.xml` (no component scan of service impls). A new entity must be
  added to `webapp/config/persistence.xml` and to the migration.
- **UI classes are created with `new`**, annotated `@Configurable`, and get `@Autowired` fields through compile-time
  AspectJ weaving. Plain javac compiles but leaves injected fields `null`. Keep `-parameters` and `preserveAllLocals`.
  `@Extendable` classes are woven at build time (`BuildTimeWeaver`, `process-classes`). Always test with `clean` after
  weaving-relevant changes.
- **`@PublicAPI(from = ...)`** on every instrumented method of an `@Extendable` class. `PublicAPISignatureTest` fails
  when one is missing or differs and prints the annotation to paste; `from` is nomd's version (0.1.0 now). Never edit
  an annotation only to silence the test.
- **Transactions** come from Spring proxies (`@CommonTx`, `@CommonTxReadOnly`, `@NoTx`); self-calls are not
  transactional.
- **Ownership:** every user entity is an `OwnedEntity`; use `findAllForUser()` / `findForUser(uuid)`, never trust raw
  ids. Deletes are soft; Cleanup purges following `@CleanupReference`.
- **Schema:** Flyway migrations in `src/main/resources/migration`: `V1__initial.sql` has the platform's tables first
  (copied from the platform), then nomd's. Hibernate only validates, so an entity change without the SQL breaks startup.
  **V1 is frozen** (a server is deployed: it ends as in `a77a4f8`): never edit an applied migration (its checksum
  stops the server); every schema change is a new `V<n>__<what>.sql`. Prefer `@ExtendedAttribute` fields (JSON in `extendedContent`) over columns,
  except where SQL must query, sort, sum or join (nutrient values and diary entries are columns: day totals are sums).
- **Domain:** the nutrient catalog is the enum `domain.collections.Nutrient` (its codes are stored and in the API:
  never rename one). A food without an owner is shared (admins only change it, `FoodService.saveShared`). Days are ISO
  strings (`DayKeys`). Values are per 100 g, per unit for supplements; `DiaryEntry.factor` multiplies them.
  Entity tests use the platform's `ExtendableCrudContract` (`src/test/.../crud`).
- **Localization:** the platform's keys are `L`; nomd's are `NM_L` (`loc/NM_L.java`) with texts in
  `NomdLocalizationBundleEN` and its translation in every other `NomdLocalizationBundle*` (de, fr, es, it, cs, sk, ja,
  ko; `LocalizationTest` checks keys and placeholders). Reuse an `L` key with the same English text first. Keys are grouped by prefix (`LABEL_`,
  `ENUM_`, `ERROR_`, `MSG_`, ...); a new key goes at the end of its group in the enum and the bundle. A key no code
  uses is removed.
- **Styling:** CSS classes, not inline styles. `src/main/frontend/styles/shared-styles.css` imports the platform's
  styles; a new rule gets a constant of the same name in `ui/NomdCssStyles`.
- **Client-side JavaScript** goes through the platform's `ui.JavascriptLibrary`, never `executeJs` from UI classes.

## Data and privacy

- **Only code goes into git, never personal data.** `private/` holds the user's own data (Cronometer exports, foods
  and recipes read from Cronometer, letters); it is in `.gitignore` and `.dockerignore`. Never commit it, and never
  copy anything from it (or from the user's lab results, weight, diary, products) into code, tests, fixtures, docs or
  `DESIGN.md`; examples are made up or generic. The repository is public.
- The language model never invents nutrient values (DESIGN.md, Principles).

## Other

- When creating new files, add them to git.
- **Who wrote and who verified:** `verification.md` logs who wrote each commit and who verified it (see `DESIGN.md` →
  Who wrote and who verified the code; the same scheme as Joi and vtes). The verifier is `claude-opus-5-5` or its
  successor `claude-opus-5-6`, at `medium`
  reasoning (named in `verification.md`): **a commit it writes is verified as it is written** (auto-verified), its
  "Written by" row records that. A commit written by any other model (or by the verifier at a lower reasoning level) is
  unverified until a verification reviews it, and goes on the "Unverified" list in `verification.md` with its row; a
  commit with no row is unverified too.
  - **Written by, in the commit itself, keyed by its parent.** A commit cannot contain its own hash, so before each
    commit add one row to "Written by": **Parent commit** = the current `HEAD` (`git rev-parse --short HEAD`, the new
    commit's parent), **Written by** = your model id as the environment reports it, **Verified** = `yes (auto)` only if
    you are the verifier at its reasoning level, else `no` and put "child of `<parent>`" on the Unverified list. Commit
    that file with the rest. Leave **Commit** blank (anyone may fill in hashes later; it changes nothing). Write a row
    only for the commit you are making, never for another commit: you can't know who wrote it. Skip the row for a
    commit that only touches `verification.md`. Do not put the model id or `Co-Authored-By` into commit messages.
  - **Verify only when the user asks:** review every commit on the Unverified list, reading the code around each diff,
    not only the diff; fix what you find, add a row to Verifications (date, your model id, your reasoning level as the
    environment reports it (`CLAUDE_EFFORT`, e.g. `medium`; say so if it is not reported), the commits checked, notes:
    what you read, whether you ran the tests, what you fixed) and take them off the list. The commits you make during
    the verification (fixes, docs) are verified with it. A verification also covers every commit with no row (`git log`
    against the Parent commit column). Never mark a commit as verified without really reviewing it or having written it
    as the verifier. Never rebase or squash verified history.
- Keep `DESIGN.md` current when a decision changes or a feature is built (its Status line, the roadmap).
- **The manual** (Retype, English only): `manual/user` and `manual/developer`, pictures in `manual/images`;
  `tools/retype_build.sh` builds it into `docs/` (not in Git), the `Manual` workflow publishes it to GitHub Pages. The
  developer pages carry `covers` and `verified`: `python3 tools/check_dev_docs.py` lists the pages whose code changed.
  When you build a feature or change a screen, update its pages (and the screenshot flows). There is no CHANGELOG yet;
  when the first release approaches, follow LingoLLM's `CHANGELOG.MD`.
- **The pictures** come from `screenshots/` (see `screenshots/SCREENSHOTS.md`): its own server on 8189 with a made-up
  dataset (*Alex Novak*, `alex` / `nomd-demo`), a fake model on 8188, Playwright with Chrome; `bin/rebuild.sh`,
  `bin/shoot-all.sh`, `bin/publish.sh`. The iPhone pictures are taken by hand in the Simulator. Never real data.
- Logging: logback. `src/main/resources/logback.xml` (DEBUG, dev) is replaced by `resources-release/logback.xml`
  (INFO) in the WAR, so no diary content is logged in production.
