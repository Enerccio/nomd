---
label: Server (Docker)
icon: container
order: 990
---

# Server (Docker)

The usual way to run nomd for real: a container with the server, its data in a folder of the host, and, if you reach it from
outside your home, a reverse proxy in front that terminates HTTPS.

!!!warning Before the first release
nomd's database is not frozen yet: an update that changes its structure can refuse to start on a database made by an older
version. Do not keep data you cannot recreate on a server until the first release says otherwise. Export your data now and then
([Your data](../diary/import-export.md)).
!!!

## Requirements

- [Docker](https://docs.docker.com/get-docker/) with Docker Compose.
- Git, to fetch the source and its two submodules.
- About 1 GB of memory for the server, and more while the image is built (the build compiles the application and downloads the
  web frontend's tooling).
- For access from outside your home network: a domain and a reverse proxy with HTTPS (see [below](#https-and-reverse-proxy)).

## Install

```sh
git clone --recurse-submodules https://github.com/Enerccio/nomd.git
cd nomd
docker compose up -d --build
```

The first build takes several minutes: it builds the platform nomd stands on and the application, and Vaadin downloads Node.js
and the web packages. The server then listens on port **8080** of the host. Open `http://localhost:8080` and make the
administrator account (see [First start](first-start.md)).

If you cloned without `--recurse-submodules`, fetch them before building:

```sh
git submodule update --init
```

## What the repository holds

| File | What it is |
|---|---|
| `Dockerfile` | builds the server. Stage `builder` compiles the platform (the submodule `llm-vaadin-commons`) and the application into a WAR; `extensions-build` and `extensions` build the model provider extensions; `runtime` (the default, last stage) is Jetty 12 on Java 25 with the WAR as the web root. A health check opens the login page every 30 seconds |
| `docker-compose.yml` | the service `nomd`: the image, the port, the data folder and the Java options |
| `docker-compose.extensions.yml` | builds the extensions that come with nomd in a container and writes their JARs to `./build/extensions` |
| `docker-entrypoint.sh` | starts as root only to make the data folder owned by the user the server runs as (`jetty`), then runs Jetty as that user |
| `rebuild.sh` (`rebuild.bat`) | updates a Docker server from its Git checkout, see [Updating](#updating) |
| `install-extensions.sh` | builds extensions and installs them for a server that is not in Docker, see [Extensions](#extensions) |
| `README.md` | a short overview with the same commands and the update watcher |

## Configuration

Everything is set in `docker-compose.yml`:

```yaml
services:
  nomd:
    build:
      context: .
      dockerfile: Dockerfile
    container_name: nomd-app
    restart: unless-stopped
    ports:
      - "8080:8080"
    volumes:
      - ./data:/var/nomd/.nomd
    environment:
      - JAVA_TOOL_OPTIONS=-Duser.home=/var/nomd -Xms256m -Xmx512m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/nomd/.nomd/heapdump.hprof
```

| Setting | What it does |
|---|---|
| `ports` | `"8080:8080"` publishes the server on port 8080 of every address of the host. Use `"127.0.0.1:8080:8080"` to reach it only from the host itself, for a reverse proxy on the same machine. Never put plain HTTP on the internet, see below |
| `volumes` | `./data` holds everything the server keeps: the database, the reference food databases, your uploads and photos, the extensions and the backups. It is created on the first start; on start the container makes it owned by the user the server runs as (`jetty`), so its files belong to that user's ID on the host. Keep it, and back it up (see [Backups](#backups)) |
| `-Duser.home=/var/nomd` | nomd keeps its data in `.nomd` in the home folder; this makes it `/var/nomd/.nomd`, the folder the volume is mounted on |
| `-Xmx512m` | Maximum memory. Raise it (for example `-Xmx1g`) when importing the large food databases or when many people use the server |

After changing the file, apply it with `docker compose up -d`.

### Environment variables

More settings are environment variables of the service, next to `JAVA_TOOL_OPTIONS`. Each can also be given as a Java option
(`-Dnomd.trusted-proxies=...`), which takes precedence.

| Variable | Default | What it does |
|---|---|---|
| `NOMD_DATA` | `/var/nomd/.nomd` in the image | The data folder. Change it only with a matching volume; the container fixes the owner of this folder on start |
| `NOMD_TRUSTED_PROXIES` | empty | The reverse proxies whose `X-Forwarded-For` header is believed, see [below](#https-and-reverse-proxy) |
| `NOMD_API_PUBLIC_URL` | the address of the call | The address the server is reached at from outside (`https://nomd.example.com`). The links of the phone app's device login and the pairing QR code are made from it. Set it behind a proxy |
| `NOMD_ALLOW_PERSISTENT_LOGIN` | `true` | `false` hides **Save login** on the login page |
| `NOMD_PERSISTENT_LOGIN_TTL` | `2592000` | How long a saved login lasts, in seconds (30 days) |
| `NOMD_COOKIE_NAMESPACE` | `nomd` | Starts the names of the saved-login cookies. Cookies are kept per host, not per port, so two servers on one host would read each other's saved logins with the same names: give each its own |
| `NOMD_SESSION_COOKIE` | the container's `JSESSIONID` | The name of the session cookie, for the same reason. Set it only to run a second server on the host |

## HTTPS and reverse proxy

!!!danger Don't use plain HTTP over the internet
Passwords, login cookies and the keys of your phone are sent with every request. Over plain HTTP anyone on the way can read
them. Put the server behind a reverse proxy with HTTPS.
!!!

The web pages update over **WebSocket** connections and answers of the language model arrive as they are made, so the proxy must
forward WebSocket upgrades, not buffer the answers and let long requests live. Uploads of the food databases can be large
(Open Food Facts is about 1.5 GB): allow that size. Examples for `nomd.example.com`:

+++ Caddy
Caddy gets the certificate and forwards WebSockets and streams automatically.

```
nomd.example.com {
    request_body {
        max_size 2GB
    }
    reverse_proxy localhost:8080
}
```
+++ nginx
```nginx
server {
    listen 443 ssl;
    server_name nomd.example.com;

    ssl_certificate     /etc/letsencrypt/live/nomd.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/nomd.example.com/privkey.pem;

    client_max_body_size 2g;   # uploads of food databases, backups

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_buffering off;     # answers of a model are streams
        proxy_read_timeout 1h;
    }
}
```
+++

Then add to the service's environment in `docker-compose.yml`:

```yaml
      - NOMD_API_PUBLIC_URL=https://nomd.example.com
      - NOMD_TRUSTED_PROXIES=172.16.0.0/12
```

and give the phone app that address. Failed logins are throttled per user and per client address. The server believes the
`X-Forwarded-For` header only of a proxy you name: without it, everybody appears to come from the proxy's address. A proxy on
the Docker host reaches the container from the Docker network, normally `172.16.0.0/12` (the value above); several entries are
separated by commas.

## Models on the same machine

Inside the container, `localhost` is the container itself, not the server. To use a model server on the Docker host (llama.cpp,
Ollama, LM Studio...), use the address `http://host.docker.internal:<port>` when you add the model in the
[Inference Providers tab](../language-models.md). On Linux, add this to the service in `docker-compose.yml`:

```yaml
    extra_hosts:
      - "host.docker.internal:host-gateway"
```

The model server must also listen on an address the container can reach, not only on `127.0.0.1`.

## Backups

Everything is in the data folder. Back up the whole folder.

- **The database:** the Admin page, **Database Backups**, makes copies by hand or on a schedule. They are kept in the data
  folder, so they are not a backup of the machine: copy `data` off it.
- **The whole folder:** stop the server (`docker compose stop`), copy `data` (the files of the database are only consistent while
  it is stopped), start it again.
- **Your own copy of your diary:** each user can export their data from the diary, see [Your data](../diary/import-export.md).
  That is not a backup of the server (it has no settings, supplements or photos), but it moves an account to another server.
- **Try a restore** before you need one: copy a backup of `data` to another machine, start a server on it with the same
  `docker-compose.yml`, and check that you can log in and that your diary is there.

The food databases are big files that you can upload again, so you may leave `data/reference` out of a backup. See
[Administration](../administration/index.md).

## Updating

```sh
git pull --recurse-submodules
docker compose up -d --build
```

The database is upgraded automatically when the new version starts. Make a [backup](#backups) first.

### Automatic updates

`rebuild.sh` (Linux, macOS) and `rebuild.bat` (Windows) in the repository root do the update for you; run them by hand or from a
cron job or a scheduled task. They fetch the remote of the branch the checkout is on and do nothing when there is nothing new.
Otherwise they `git pull`, update the submodules, build the [extensions](#extensions) and the image **while nomd keeps running**,
then stop the container, copy the extension JARs into `data/extensions` (replacing the installed ones) and start the new version.
If a step fails, the script stops with a message; when it is the pull or a build, the old version is still running, and the next
run builds again.

```sh
./rebuild.sh [--force] [--stop-first]
```

| Option | What it does |
|---|---|
| `--force` | rebuilds and restarts even when there are no new commits, for example after changing `docker-compose.yml` |
| `--stop-first` | stops the container before the build, for a server that does not have the memory for the application and the build together. nomd is then down for the whole build |

An administrator can also start the same update from **Admin → Update**, after the **update watcher** was set up once on the
server:

```sh
sudo tools/update-watcher/install.sh
```

nomd in its container reaches neither the checkout nor Docker, so the page only writes a request into `data/update`; the watcher,
which runs outside the container, runs `rebuild.sh --force` and writes the branch, the newest commit and the log back for the
page. The installer makes systemd units that check every 15 minutes; `--name NAME` (two checkouts on one computer) and `--user
USER` (instead of root; the user must be able to use Docker and write `data/update` and `data/extensions`) change that, and
`--uninstall` removes them. Without systemd run `tools/update-watcher/watch.sh` from cron every minute. The watcher runs whatever
the branch contains, so follow only a repository you trust. Without the watcher (the desktop app, Docker Desktop) the Update tab
only shows the running version.

## Health

The image has a Docker health check: `docker ps` shows `(health: starting)` while the server starts (up to two minutes), then
`(healthy)`. It is `unhealthy` when the server stops answering with a page. The address `/health` needs no login, so a monitoring
tool can use it too.

## Extensions

The model providers Anthropic Claude, Google Gemini and xAI Grok, and the prompt history, are extensions (OSGi bundles) and
are not in the server's image: they are loaded from the `extensions` folder of the data folder. Any OpenAI compatible server
works without them. `rebuild.sh` builds them and copies them into `data/extensions` for you. To do it by hand:

```sh
docker compose -f docker-compose.extensions.yml build
docker compose -f docker-compose.extensions.yml run --rm extensions
cp build/extensions/*.jar data/extensions/
docker compose restart nomd
```

For a server that is not in Docker (a development server, the desktop app), `./install-extensions.sh` builds the extensions with
Maven and installs them into `~/.nomd/extensions`; give names to build others (`./install-extensions.sh anthropic grok`) or
`--all` for every extension of the submodule, and set `NOMD_EXTENSIONS` for another folder. Restart the server afterwards. An
administrator can also load a JAR in **Admin → Extensions**. Build the extensions from the same checkout as the server: an
extension is built for one version.

## Logs

```sh
docker compose logs -f nomd
```
