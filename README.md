# nomd

A self-hosted nutrition tracker: a food diary with full micronutrients, recipes by weight, your cookware on the scale,
an HTTP API and an MCP server, and logging in plain language with an LLM of your choice ("two eggs and a slice of
bread with butter"). It is meant as a home for an existing Cronometer history, and as what Cronometer lacks: an API,
weight-based batch cooking and local (Czech) food.

The name is *nom* + *daemon*.

**Status:** early. The application skeleton boots and the data model (foods, recipes, diary, targets, cookware) is
built and tested; the UI, the food database imports and everything else in [DESIGN.md](DESIGN.md) are still to be
built.

## Modules

| Module | What it is |
|---|---|
| `llm-vaadin-commons` | the platform (git submodule): users, models, inference, extensions, HTTP API, generic UI |
| `nomd-protocol` | the public API: JSON Schemas and OpenAPI |
| `nomd-server` | the application (Vaadin web UI, Spring, Hibernate, SQLite) |
| `llm-vaadin-commons-extensions` | model providers and other platform extensions (git submodule) |

## Building

JDK 25+ and Maven 3.9, with the submodules checked out:

```sh
git submodule update --init
mvn install -DskipTests            # everything, from the root
docker compose up --build          # or run it in Docker; data in ./data
```

See [CLAUDE.md](CLAUDE.md) for the development commands.

## Updates

On a Docker server built from a Git checkout, `./rebuild.sh` (`rebuild.bat` on Windows) pulls the branch the checkout
is on, builds the extensions that come with nomd and the image while the old container keeps running, and restarts it
only once the build has succeeded. `--stop-first` stops nomd before the build (a server without the memory for both).

An administrator can start the same from **Admin → Update** once the **update watcher** runs on the server. nomd in
its container reaches neither the checkout nor Docker, so it only writes a request into `data/update`; the watcher
(`tools/update-watcher/watch.sh`, outside the container) runs `rebuild.sh --force` and writes the branch, the newest
commit and the log back for the tab. On Linux with systemd, in the checkout:

```sh
sudo tools/update-watcher/install.sh    # units nomd-update.service, .path (the request) and .timer (every 15 minutes)
```

Options: `--name NAME` (two checkouts on one computer), `--user USER` (instead of root; must be able to use Docker and
write `data/update` and `data/extensions`), `--uninstall`. Without systemd run `watch.sh` from cron every minute. The
watcher reads `NOMD_DATA_DIR` (when the data folder is not `data` in the checkout), `NOMD_REBUILD_ARGS` (default
`--force`) and `NOMD_CHECK_MINUTES` (default 15). It runs whatever the branch contains, so follow only a repository you
trust. Without the watcher (the desktop app, Docker Desktop) the tab only shows the running version.

## License

See [LICENSE](LICENSE).
