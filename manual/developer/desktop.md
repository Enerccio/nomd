---
label: Desktop
icon: desktop-download
order: 700
covers:
  - nomd-server/src/desktop
  - nomd-server/pom.xml
verified: d234179
---

# Desktop

The desktop distribution is nomd for one person on one computer, with no installed Java and no server to run. It is the same WAR as the
Docker image's (in Vaadin production mode), on the same Jetty, started in-process by a small launcher. It listens on `127.0.0.1` only.

```bash
cd nomd-server
mvn package -Pdesktop
```

The profile `desktop` of `nomd-server/pom.xml` adds a `maven-antrun-plugin` step after `package`, and downloads `jetty-home` (the
Jetty distribution; `desktop.jetty.version`) with `maven-dependency-plugin` before it. It writes, under `target/desktop/`:

| Output | What |
|---|---|
| `nomd-<version>/` | the portable folder: `bin/nomd` and `bin/nomd.bat`, `app/nomd-launcher.jar`, `server/` (`jetty-home/` and `nomd.war`), `runtime/` (a `jlink` runtime) |
| `package/` | the native app made by `jpackage --type app-image` (`nomd.app` on macOS, `nomd/` with an `.exe` on Windows, `nomd/bin/nomd` on Linux) |
| `nomd-<version>-<os>-<arch>.tar.gz` or `.zip` | an archive of the portable folder |
| `nomd-<version>-<os>-<arch>-app.tar.gz` or `.zip` | an archive of the native app |

`jlink` and `jpackage` come from the JDK that runs Maven and produce a runtime for the current OS and CPU only, so build on each target
platform. `jpackage` needs a numeric version (no `-SNAPSHOT`): override it with `-Ddesktop.appVersion`. The modules of the runtime are
`desktop.modules` (the app, Jetty, the ByteBuddy agent in `jdk.attach` and `java.instrument`, and `java.desktop` for the tray icon and the
browser); `desktop.javaOptions` are the JVM options (`-Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading
--enable-native-access=ALL-UNNAMED`, plus `-Dapple.awt.UIElement=true` in the app, so it has no Dock icon). Extra options for the
portable folder go in `NOMD_JAVA_OPTS`.

The app image is not signed or notarized: signing the Mac apps (Developer ID Application, notarizing the `.dmg`) is set up for the
sibling applications, not for nomd yet (see `CLAUDE.md`, Signing the Mac apps).

## The launcher

`nomd-server/src/desktop/java/.../desktop/DesktopLauncher.java` is the entry point. It depends on the **JDK only**, and is compiled by
the antrun step apart from the webapp, so it never gets into the WAR. It does not link against Jetty: it loads Jetty's `start.jar`
with a class loader and calls `org.eclipse.jetty.start.Main` by reflection.

What it does:

1. Parses the options (below) and sets the system properties: `user.home` from `--home`, `reinitialize-with-sql` and `nomd-autologin`
   (read by `NomdConfiguration` in the same JVM).
2. Data goes in `<home>/.nomd`; the launcher's own files (Jetty base, logs) in `<home>/.nomd/desktop`, so the installation itself can be
   read-only (inside a macOS app bundle). The server files are found in a `server/` directory next to the launcher JAR or above it:
   jpackage places app content differently on each OS.
3. Checks the port: when another nomd already answers on it, it opens the browser and exits; when another application has it, it takes a
   free port (or fails if `--port` was given explicitly).
4. Writes the Jetty base (the modules `server, http, ee11-deploy, ee11-webapp, ee11-annotations, ee11-websocket-jakarta, ee11-jsp`, and a
   `ROOT.xml` for the WAR with a persistent temp directory, so the webapp is extracted once and reused while the WAR does not change),
   starts Jetty, and waits (up to 3 minutes) until nomd answers.
5. Opens the browser and shows a tray icon with open and quit (`java.awt`), or a small window when there is no tray.

Options (`nomd --help`):

| Option | Meaning |
|---|---|
| `--port <port>` | default 8765, a free one is picked when it is taken |
| `--host <address>` | default `127.0.0.1`; another address exposes nomd to the network without HTTPS, and the launcher warns |
| `--home <dir>` | the directory that holds `.nomd` (default the user's home) |
| `--reinitialize-with-sql <file>` | **deletes all nomd data** (except the launcher's own files), creates the database again and runs the SQL file on it; give it for one start only |
| `--nomd-autologin <login>` | logs this user in without the login screen, only if they have no password |
| `--no-browser`, `--no-tray` | do not open the browser; no tray icon, stop with Ctrl+C |

## Differences from the server

The same WAR, but: one user at a time on `127.0.0.1`, the data folder `~/.nomd`, no update watcher (Admin → Update only shows the running
version), and extensions installed by hand into `~/.nomd/extensions` (`./install-extensions.sh` writes there by default, see
[Extensions](extensions.md)).
