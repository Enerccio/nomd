---
label: Extensions
icon: plug
order: 720
covers:
  - install-extensions.sh
  - docker-compose.extensions.yml
  - Dockerfile
  - rebuild.sh
  - llm-vaadin-commons-extensions/pom.xml
  - llm-vaadin-commons-extensions/README.md
  - nomd-server/src/main/resources/META-INF/spring/extensions-config.xml
  - nomd-server/src/main/resources/META-INF/spring/services-config.xml
verified: d234179
---

# Extensions

nomd can be extended at run time by **OSGi bundles** (Apache Felix) in the `extensions` folder of its data folder (`~/.nomd/extensions`,
`./data/extensions` in Docker). The mechanism is the platform's (`OsgiServiceImpl`, started from `extensions-config.xml`, not in the
profile `test`); nomd only provides the places. The platform's manual has the full description of writing one: a Maven project with `bundle`
packaging, everything the application has as `provided`, an activator that registers an `ApplicationExtension`.

An extension reaches nomd in two ways:

- **registrations**: it registers objects with the platform's services: a model provider (an AI type), tools for the model, commands,
  notification sources, CSS, languages. nomd's `services-config.xml` has the two UI containers they use: `UserExtensionContainer` (panels
  in the user's settings, Extensions) and `InferenceScopeActions` (buttons beside a run of inference, which the prompt history uses);
- **decorators**: code that runs before and after a method of an `@Extendable` class, reading and changing its arguments, locals, fields
  and result. nomd's `@Extendable` classes are its UI classes, each instrumented method declared with `@PublicAPI(from = "0.1.0", ...)`:
  that annotation is what an extension may rely on. See [Architecture](architecture.md) and `PublicAPISignatureTest` in
  [Testing](testing.md).

Extensions are installed by an administrator in Admin → Extensions (upload a JAR), through the HTTP API
(`PUT /api/v1/admin/extensions/<jar>`), or by copying the JAR into the extensions folder and restarting. An extension replaces an installed
one with the same symbolic name; a flag file `<jar>.STOPPED` marks a stopped one.

## llm-vaadin-commons-extensions

The submodule `llm-vaadin-commons-extensions` holds the extensions that need only the platform, never an application's classes, so one JAR
works in every application on the same version of the platform. Its own parent POM and version; its README lists them:

| Extension | What it does |
|---|---|
| `anthropic` | Anthropic Claude as an inference provider |
| `google-genai` | Google Gemini as an inference provider |
| `grok` | xAI Grok as an inference provider |
| `gemma4toolsfix` | sends tool results to Gemma 4 models with the role their chat template understands |
| `name-generator`, `name-provider`, `place-provider` | names and places for the model, agents and the command bar |
| `prompt-history` | the last requests sent to the models in a session, with the answers and the reasoning |
| `chinese-localization` | Simplified Chinese for the platform's texts (not nomd's own) |

Models need no extension to work: the OpenAI-compatible inference provider is in the platform and is registered in nomd's
`services-config.xml` (`InferenceServicesImpl`); the extensions above add other providers.

nomd has **no extensions of its own** yet (the Dockerfile's `EXTENSIONS` argument is where they would be added). A bug in one of the above is
fixed in the submodule (see [Building](building.md), Submodules).

## Building and installing

```bash
./install-extensions.sh                   # the model providers: anthropic, google-genai, grok
./install-extensions.sh --all             # every extension of the submodule
./install-extensions.sh gemma4toolsfix    # named ones (the folder names)
```

`install-extensions.sh` needs JDK 25+ for Maven. It installs the platform of the submodule into `~/.m2` (the extensions compile against it),
builds the selected extensions **clean** (a class left by a plain `javac` build is not woven, so every `@Autowired` field of the extension
would be null), checks that every JAR exists before touching anything, deletes the older JARs of the same extensions in the destination
and copies the new ones. The destination is `$NOMD_EXTENSIONS`, else `$HOME/.nomd/extensions` (for a dev server started with
`-Duser.home=<dev-home>` set `NOMD_EXTENSIONS=<dev-home>/.nomd/extensions`). The server loads extensions when it starts: restart it.

For a Docker server `rebuild.sh` does this in containers: `docker-compose.extensions.yml` builds the stage `extensions` of the Dockerfile
(`anthropic google-genai grok prompt-history`) into `./build/extensions`, and the script copies the JARs into `data/extensions` before it
starts the new container, replacing only the older versions of the ones it built, so extensions installed by hand stay. See
[Building](building.md).

Build the extensions against the version of the platform the application runs (`llm-vaadin-commons.version` in the submodule's POM).
