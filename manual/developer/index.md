---
label: Developer guide
icon: code
order: 800
expanded: true
covers:
  - DESIGN.md
verified: d234179
---

# Developer guide

For people who build nomd from source, change it, import food databases, write an extension, or call its API. The pages are
written against the code and carry the commit they were last checked against (`tools/check_dev_docs.py` lists the pages whose
code changed since).

`DESIGN.md` at the root of the repository is the design and the source of truth for decisions (what is decided, what the
Cronometer data looks like, the roadmap, the open questions); these pages describe what the code does. Where a feature is
only designed, the page says "not built yet".

## The modules

| Module | What it is |
|---|---|
| `nomd-protocol` | the public API: JSON Schemas and `openapi.yaml` in `src/main/resources/nomd-protocol` (the source of truth), the constants of `NomdProtocol`, and the `SwiftGenerator` and `KotlinGenerator` of the apps' clients. Plain Java and Gson |
| `nomd-server` | the application, a WAR: the Vaadin Flow web UI, Spring XML wiring, Hibernate on SQLite with Flyway, the food databases, the diary, the language-model features and the HTTP API. Also the desktop distribution (`src/desktop`, behind the profile `desktop`) |
| `nomd-ios` | the iOS app (SwiftUI, iOS 17+): XcodeGen project and three Swift packages. In the reactor only with the profile `ios` |
| `nomd-android` | the Android app (Compose, Android 11+, phones and tablets): three Gradle modules. In the reactor only with the profile `android` |
| `llm-vaadin-commons/` | a git submodule: the platform (users, permissions, settings, models and inference, prompt templates, resources, backups, OSGi extensions, localization, the HTTP API, the generic UI), plus its `protocol/` module |
| `llm-vaadin-commons-extensions/` | a git submodule: the platform's extensions (model providers, the prompt history, ...), OSGi bundles |
| `manual/`, `screenshots/` | this manual and the scripted environment that takes the pictures of the user guide |

## Where to start

| You want to | Read |
|---|---|
| build and run it, or build the Docker image | [Building](building.md) |
| find your way around the repository | [Project structure](project-structure.md) |
| understand how the application is wired | [Architecture](architecture.md) |
| change an entity, the schema or the nutrient catalog | [Data model](data-model.md) |
| import a food database, or add one | [Food databases](food-databases.md) |
| call the HTTP API, or change it | [HTTP API](api.md) |
| work on the logging, the evaluation, the photo features | [Language model](language-model.md) |
| change the web interface, add a text | [User interface](ui.md) |
| work on the iPhone app | [iOS app](ios-app.md) |
| write or run tests | [Testing](testing.md) |
| build the desktop app | [Desktop](desktop.md) |
| install or write an extension | [Extensions](extensions.md) |
| take screenshots and build the manual | [Screenshots and the manual](screenshots-and-manual.md) |

## Who wrote and who verified

`verification.md` at the root logs which model verified which commits and which model wrote each commit (a row per commit,
keyed by the commit's parent). The rules are in `CLAUDE.md`, the reason is in `DESIGN.md` (Who wrote and who verified the
code). A commit with no row is unverified.

## The platform is a separate project

nomd is an application of the platform **llm-vaadin-commons**, which other applications share. Its own manual (developer
documentation of the platform) is at <https://enerccio.github.io/llm-vaadin-commons/>. These pages describe the platform
only as far as nomd uses it; a bug in a platform class is fixed in the platform, not worked around in nomd (see
[Building](building.md), Submodules).
