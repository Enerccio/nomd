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

## License

See [LICENSE](LICENSE).
