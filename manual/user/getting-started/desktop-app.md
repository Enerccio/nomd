---
label: Desktop app
icon: desktop-download
order: 985
---

# Desktop app

The simplest way to run nomd on one computer: one installation with the server in it, no Java to install, no database to set up.
It is the same server as the Docker one, started by a small launcher that opens it in your browser.

- **nomd** runs in the background with an icon in the tray (the menu bar on a Mac). Its web page is where you make your account
  and keep your diary.
- It listens on `127.0.0.1`, which means on this computer only. Nothing on your network can reach it. The web page is still behind
  its login, like a server's.

!!!info Built from source
The desktop distribution is made by the Maven profile `desktop` (`mvn package -Pdesktop` in `nomd-server`, on JDK 25 or newer).
It builds a portable folder and, with `jpackage`, a native app for the system it was built on: a `nomd.app` on macOS, an
`nomd` folder with an `.exe` on Windows, `bin/nomd` on Linux. The repository does not publish ready-made installers yet, and
the app is not signed with a developer certificate, so macOS and Windows warn on the first start: on a Mac, open it with a right
click and **Open**, or allow it in System Settings → Privacy & Security.
!!!

## What the launcher does

The launcher (`DesktopLauncher`) needs nothing but the Java runtime that comes with the app. When you start it:

1. It writes the server's working files into `.nomd/desktop` in your home folder (the Jetty configuration, the unpacked web
   application) and starts the bundled Jetty web server on the address and port given (by default `127.0.0.1` and **8765**).
2. It opens the page in your browser when the server answers. The first start takes a while: the web application unpacks itself.
   The tray icon's tooltip says `Starting nomd...` and then `nomd is running at <address>`.
3. It keeps a log: everything the application prints goes to `.nomd/desktop/logs/nomd.log` (the previous run is kept as
   `nomd.log.1`).

If **port 8765 is already taken**:

- by another nomd, the launcher says so and just opens it in the browser;
- by another program, it picks a free port and tells you in the log, unless you gave `--port` yourself: then it stops with
  `Port <n> is used by another application`.

## The tray icon

| Item | What it does |
|---|---|
| **Open nomd** | opens the web page in your browser (a click on the icon does the same) |
| **Quit nomd** | stops the server |

On a desktop with no system tray, a small window with the buttons **Open in browser** and **Quit** takes its place.

## Starting it

| System | How |
|---|---|
| macOS | start `nomd.app`. It has no Dock icon: look for the tray icon in the menu bar |
| Windows, Linux | start the program of the native app, or `bin/nomd` (`bin\nomd.bat` on Windows) of the portable folder |

Extra Java options (for example `-Xmx2g` for a large food database) go in `NOMD_JAVA_OPTS` for the portable scripts.

## Options

`nomd --help` lists them:

| Option | Meaning |
|---|---|
| `--port <port>` | the port of the web page (default 8765; a free one is picked when it is taken, unless you gave it) |
| `--host <address>` | the address it listens on (default `127.0.0.1`; anything else shows nomd to your network **without HTTPS**, and the log warns about it) |
| `--home <folder>` | the folder that holds `.nomd` (default: your home folder), so the data is in `<folder>/.nomd` |
| `--no-browser` | do not open the browser |
| `--no-tray` | no tray icon or window; stop it with Ctrl+C |
| `--help` | show the options |

Two more options are development aids and are not for everyday use: `--reinitialize-with-sql <file>` **deletes all nomd data** and
creates the database again from a script, and `--nomd-autologin <login>` logs a user in without the login page, only when that
user has no password. Leave both out.

## Where things are

- **The data folder** is `.nomd` in your home folder (`~/.nomd`). It holds the database, the reference food databases the
  administrator uploads, your photos and the extensions. The launcher adds `desktop/` to it (the log, the unpacked web
  application). Back the folder up as a whole while nomd is stopped.
- Everything under [Server (Docker)](docker-server.md) about backups and extensions applies to the folder in the same way;
  `install-extensions.sh` installs extensions into `~/.nomd/extensions`.

## First start

1. Start nomd. The browser opens at `http://127.0.0.1:8765` (or the port in the tooltip).
2. Make the first account, the administrator: see [First start](first-start.md).

## Reaching it from your phone

The desktop app listens only on this computer, so the phone app cannot reach it. `--host` with another address would show it to
your network, but without HTTPS, which is not something to do for a diary with a login. To use the phone app, run the
[Docker server](docker-server.md) on a machine your phone can reach.

## Updating and removing

Install the new version over the old one. The data folder is kept, and the server upgrades its database when it starts. Before
the first release, make a backup first (see the warning under [Server (Docker)](docker-server.md)). To remove nomd, delete the app
and, if you want everything gone, delete `~/.nomd`.

## If it does not start

- Look at `~/.nomd/desktop/logs/nomd.log`.
- *Port 8765 is used by another application*: you gave `--port`; leave it out, or pick another.
- *nomd server files not found*: the installation is incomplete; the launcher looks for a `server` folder with `jetty-home` and
  `nomd.war` next to its own files.
- The tray icon is missing on Linux: some desktops hide tray icons without an extension; the window or `--no-tray` still works.
- The browser does not open: open the address in the tooltip or the log yourself.
