---
label: Building
icon: tools
order: 780
covers:
  - pom.xml
  - nomd-server/pom.xml
  - nomd-protocol/pom.xml
  - nomd-ios/pom.xml
  - nomd-android/pom.xml
  - CLAUDE.md
  - Dockerfile
  - docker-compose.yml
  - docker-compose.extensions.yml
  - docker-entrypoint.sh
  - rebuild.sh
  - tools/retype_build.sh
  - .github/workflows/manual.yml
  - .github/workflows/build.yml
  - verification.md
verified: d234179
---

# Building

JDK 25 or newer and Maven 3.9. Run `mvn -v` to see which JDK Maven uses; on an older one, set `JAVA_HOME` to a 25+ JDK. Maven
downloads the dependencies on the first build, and the first build of `nomd-server` is slow: Vaadin downloads Node.js and the
npm packages of the frontend. Some platform dependencies come from repositories listed in `~/.m2/settings.xml`, so do not move
`user.home` for a development run; point the data folder elsewhere with `-Dnomd.data=<folder>` instead.

## Submodules

The platform and the extensions are git submodules and must be checked out:

```bash
git clone --recurse-submodules <url>
git submodule update --init          # when cloned without them
```

Rules for changing a submodule (they are in `CLAUDE.md` too, because other applications share the libraries):

- A bug in a platform or extensions class is fixed in the library (commit and push inside the submodule, then move nomd's
  pointer), not worked around in nomd.
- Before editing a submodule, `git -C <submodule> fetch` and `git -C <submodule> status -sb`; if it is behind its remote branch,
  pull first.
- Do not move a submodule pointer for a task that does not change or need the library. After pushing a library change, say which
  other applications are now behind it.
- Check the submodule's remote (`git remote -v`): it must be GitHub, not a sibling folder, or the pointer names a commit GitHub
  does not have.

## The reactor

The root POM is `nomd-parent`, the one place with the version (`0.1.0`). Its modules, in order: `llm-vaadin-commons/protocol`
(the platform's wire format of the login of clients), `llm-vaadin-commons` (the platform), `nomd-protocol`, `nomd-server`,
`llm-vaadin-commons-extensions`. The profile `ios` adds `nomd-ios`, `android` adds `nomd-android`.

```bash
# the platform (its protocol and its test-jar) and nomd's protocol into ~/.m2, after each submodule bump
mvn install -DskipTests -pl llm-vaadin-commons/protocol,llm-vaadin-commons,nomd-protocol
mvn -N install                              # the parent POM; needed to build nomd-server alone
cd nomd-server
mvn test -Dvaadin.skip=true                 # the tests without preparing the frontend
mvn test -Dtest=LocalizationTest            # one class
mvn package                                 # the WAR: target/nomd-server-<version>.war
```

`git-commit-id-plugin` writes `git.properties` from the repository; until the first commit add `-Dmaven.gitcommitid.skip=true`
(the WAR cannot be packaged then, it needs `git.properties`).

Always test with `clean` after a change that touches weaving (a new `@Configurable` class, an `@Extendable` method, a
`@PublicAPI` annotation): classes left by a plain `javac` build are not woven and their `@Autowired` fields stay `null`. See
[Architecture](architecture.md).

## Development run

```bash
cd nomd-server
MAVEN_OPTS="-Dnomd.data=/tmp/nomd-dev" mvn -DskipTests jetty:run     # http://localhost:8080/
```

`nomd.data` is the data folder (`NOMD_DATA` as an environment variable works too); without it the folder is `~/.nomd` and a
development run shares the database with a desktop app. Every setting of `META-INF/spring/container-config.xml` can be given as
an environment variable or a `-D` property: `nomd.default-language`, `nomd.allow-persistent-login`,
`nomd.persistent-login-ttl`, `nomd.trusted-proxies`, `nomd.cookie-namespace`, `nomd.api.public-url` (the address phones are
sent to when a proxy hides it); `NOMD_SESSION_COOKIE` renames the session cookie when two applications share a host.

Two development aids exist until the first release (`NomdConfiguration`):

- `-Dreinitialize-with-sql=<file>` wipes the data folder on start, migrates a new database and runs the SQL file on it. It
  destroys all data, so remove the argument after the start. `ReinitializeWithSqlTest` covers it.
- `-Dnomd-autologin=<login>` logs a user in without the login screen, only when that user has no password.

Because the schema is still edited in `V1__initial.sql` (see [Data model](data-model.md)), an entity change breaks the startup of
an old database: patch the live database with `ALTER`, or reinitialize.

## Extensions for a development server

```bash
./install-extensions.sh              # builds anthropic, google-genai and grok and installs them into ~/.nomd/extensions
./install-extensions.sh --all        # every extension of the submodule
./install-extensions.sh grok         # named ones
```

See [Extensions](extensions.md).

## Docker

```bash
docker compose up --build            # the image, port 8080, data in ./data
./rebuild.sh                         # a Docker server from its checkout: pull, build the extensions and the image, restart
./rebuild.sh --force --stop-first    # rebuild even without new commits / stop the container before the build
```

The `Dockerfile` has five stages. `poms` keeps only the POMs of the reactor (the parent, both submodules, `nomd-protocol`,
`nomd-server`) in their folders. `builder` first runs `mvn dependency:go-offline` over them, before it copies any source: that
layer stays in Docker's cache until a POM changes, so a change of the sources downloads no libraries again (only what a Maven
plugin loads while it runs and Vaadin's Node.js and npm packages are fetched by the build). Then it builds the platform from the
submodule and the WAR in one run of the reactor (`mvn clean install -DskipTests -pl nomd-server -am`) and deletes what the later
stages do not need. `extensions-build` and `extensions` build the JARs of the extensions named in `ARG EXTENSIONS` (`anthropic
google-genai grok prompt-history`) in one run of Maven, without compiling their tests and not in parallel (`-T` saves no time and
runs out of heap with AspectJ weaving), and copy them into a mounted folder;
`docker-compose.extensions.yml` drives that. `runtime` (the default target, so it must stay last) is the Jetty 12 image with the
WAR as `ROOT.war`. The extensions are not in the image: `rebuild.sh` copies them into `data/extensions`, where the server loads them
at start, replacing the older versions of the ones it built and leaving the ones installed by hand.

`docker-entrypoint.sh` starts as root only to make the data folder (`NOMD_DATA`, default `/var/nomd/.nomd`) writable for the
`jetty` user, then runs Jetty as `jetty`. The image has a health check on port 8080.

Admin → Update works with the **update watcher** of `tools/update-watcher` (`install.sh`, `watch.sh`): the container reaches
neither the checkout nor Docker, so the application only writes a request into `data/update`, and the watcher, running outside
the container, runs `rebuild.sh --force` and writes the result back. See the README's Updates section.

## The desktop distribution

`mvn package -Pdesktop` in `nomd-server` builds the portable folder and the native app. See [Desktop](desktop.md).

## The iOS app

```bash
mvn -Pswift,ios verify -pl nomd-ios -am      # the Swift protocol, its tests, `swift test` of the client, the app for the Simulator
```

Needs Xcode and `brew install xcodegen`, macOS only. See [iOS app](ios-app.md).

## The Android app

```bash
mvn -Pkotlin,android verify -pl nomd-android -am      # the Kotlin protocol, the tests on the JVM, the APK
```

Needs the Android SDK and a JDK 21 for Gradle. See [Android app](android-app.md).

## Continuous integration

The workflow `.github/workflows/build.yml` runs on pushes to `master`, on `v*` tags, on pull requests and by hand. It checks
the repository out with its submodules, installs the platform without its tests (`mvn -DskipTests install -pl
llm-vaadin-commons/protocol,llm-vaadin-commons`) and runs `mvn verify -pl nomd-protocol,nomd-server`: the tests of the protocol
and the server, and the WAR with the production frontend. The test reports are uploaded when a test fails. The phone apps are
not built there.

## The manual

`tools/retype_build.sh` builds the manual with Retype (`retype build`, the site goes to `docs/`, ignored by git) and puts the
version and the commit into the label and the footer. The workflow `.github/workflows/manual.yml` builds and publishes it to
GitHub Pages on `master`. `python3 tools/check_dev_docs.py` lists the developer pages whose covered code changed since their
`verified` commit; see [Screenshots and the manual](screenshots-and-manual.md).

## Who wrote and who verified

Every commit adds one row to the "Written by" table of `verification.md`: the parent commit (`git rev-parse --short HEAD` before
committing), the model that wrote it, and whether it is verified (`yes (auto)` only for the verifier model at its reasoning
level, else `no` and the commit goes on the Unverified list). The model id never goes into the commit message. A verification
runs only when the user asks; see `CLAUDE.md`, Other.
