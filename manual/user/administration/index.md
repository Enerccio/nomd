---
label: Administration
icon: shield
order: 700
expanded: true
---

# Administration

Administrators have the button **Admin** under the navigation on the left. It opens a page with these tabs. The page is in the desktop workspace: the web workspace of a
phone has none, so use a wider window.

| Tab | What it holds |
|---|---|
| **Users** | the accounts, [below](#users) |
| **Database Backups** | backups of the database, [below](#database-backups) |
| **Cleanup** | permanently removes deleted objects, [below](#cleanup) |
| **Food databases** | the national tables, USDA and Open Food Facts, and the translation of their names: [Food databases](food-databases.md) |
| **Resource Files** | the files of the data folder that nothing uses, [below](#resource-files) |
| **Jobs** | the log of what the server ran, [below](#jobs) |
| **GPUs** | GPU locks, [below](#gpus) |
| **Update** | updates a Docker server from its Git checkout, [below](#update) |
| **API access** | who may use the API and how, [below](#api-access) |
| **Web search** | where the language models search the web and how they read pages, [below](#web-search) |
| **Extensions** | the model providers and features loaded from the extensions folder, [below](#extensions) |

![The Administration page](../../images/admin-users.png)

## Users

**Add User** makes an account: a **Username**, a **Full Name** and a **Password** (typed twice), and whether the user is an
**Administrator**. Editing an existing account also offers to clear its password, to unlock a locked account, to clear its saved logins and to log
the user out everywhere. The table lists the accounts with their **Username**, **Full Name** and whether they are an **Administrator**; each row has three buttons:

- the pencil edits the account;
- the key opens the **Permissions** of the user, what they may do. The one that matters to most is *Create own models*: without it a user
  cannot add [language models](../language-models.md) of their own and uses the ones you share. *API access* lets them use keys and the device login;
  *Web search* lets their models look things up on the web ([below](#web-search));
- the bin deletes the account.

You cannot delete your own account, and the last administrator cannot be deleted.

Every user has their own foods, recipes, diary, measurements and settings. Nobody sees another's diary. The foods of the
[food databases](food-databases.md) are shared by all.

## Database backups

![The Database Backups tab](../../images/admin-backups.png)

The tab shows the size of the database and its backups, each with its **Name**, its **Type** (**Manual** or **Scheduled**), when it was **Created**
and its **Size**, and buttons to download and to delete it.

- **Create Backup** makes one now. **Upload Backup** adds a backup file made elsewhere.
- **Restore on restart** schedules a restore of a backup: after the confirmation the database is replaced by the backup at the next start of
  nomd, and the database you had is kept in the backup folder. *Database restore is scheduled. Restart the application to apply it.* **Cancel Restore** takes
  it back.
- **Scheduled Backups**: tick **Create backups automatically**, give a **Schedule (cron)** such as `0 3 * * *` (every day at 3:00) and how many to keep in
  **Keep scheduled backups** (0 keeps all; manual backups are never deleted), and press **Save Schedule**.

A backup is the database: your diary, foods and settings. The imported [food databases](food-databases.md) are files of their own in the data folder
(`reference`), and your photos are resource files: back up the data folder as well when you want the whole server.

## Cleanup

Deleting only moves an object to the [trash](../trash.md). **Cleanup** removes for good the deleted objects that are no longer used anywhere,
with the data that belongs only to them. Deleted objects that are still referenced are kept. **Analyze** shows what would go (what is purgeable,
what is blocked and by what), **Run Cleanup** does it after asking. After it the trash can no longer restore those objects.

## Resource files

Photos (of foods, kitchenware, body measurements) are files in the data folder. A file of a deleted object or of a replaced picture stays
on the disk until you remove it. **Scan files** lists the files that no resource, not even a deleted one in the trash, points to; **Delete selected** removes the
ones you checked, and **Download as ZIP** saves them first if you are unsure.

## Jobs

The log of what the server ran: which job, for whom, when it began and ended, and every call it made to a language model. What runs right now is
on the page `/jobs` of the server. Use it to see what a slow evaluation or translation is doing.

## GPUs

For a language model on a GPU that other things also use. A GPU holds one model at a time; a **lock** says how to load a model
(its acquire steps) and how to free the GPU for another (its release steps), and models pick a lock in their **GPU lock** field. Leave this
alone when your models run on a server of their own or in the cloud.

## Update

On a Docker server built from a Git checkout, **Update and restart** pulls the newest version of its branch, builds it and restarts, without logging in to the
server. It needs the **update watcher**, a small program set up once on the server (see the README of nomd: `tools/update-watcher/install.sh`). Without it
the tab only shows the running version and says *The update watcher does not run on the server*. That is also the case for the
[desktop app](../getting-started/desktop-app.md): it is updated by installing the new version.

The tab shows the running version and commit, the branch the checkout follows and its newest commit, and whether a new version is available;
**Refresh** reads it again, **Log** shows what the last update wrote. The build runs while nomd keeps running, and nomd stops for a minute or two when it is done,
interrupting everybody who is working; the confirmation says how many jobs are running at that moment. If the build fails nothing is stopped. Take a
[backup](#database-backups) first.

## API access

![The API access tab](../../images/admin-api-access.png)

How programs and devices may log in to the HTTP API:

- **API keys**: whether users can make keys (*New API key* in their [settings](../settings.md#api-keys-and-pairing-a-device)).
- **Device login (OAuth)**: whether devices such as the [iPhone app](../phone/ios.md) can log in, with a code, a QR code or a password. On by default.
  Turning a way off stops its keys and devices at once; turning it on brings them back.
- **Every user may use the API**: otherwise only the users who have the *API access* permission.
- **Access token lifetime (minutes)** and **Refresh token lifetime (days)**: how long a device's login lasts before it asks for a new one. A device renews its
  token by itself while it is used.

A client on the server's own machine always works. **Save** stores the settings.

## Web search

With a search source set up here, the language models of administrators and of the users who have the *Web search*
[permission](#users) can look things up on the web when the diary's foods and their own knowledge do not answer: a product's label
values from its maker, a supplement's forms, a restaurant's menu, a study. The model asks a question and waits while a model for the
web (each user chooses it in [Settings → Language models](../settings.md#language-models)) searches, reads the pages and PDFs and answers with
the addresses it used. Users without the permission get no web tools.

**Search sources** are tried in the order of the table (the arrows move one); a source that gives nothing passes the search to the
next. **Add a source** opens a source:

- **Type**: *DuckDuckGo* (no key), *SearXNG* (your own instance, its **URL** needed; its `json` format must be on), *Google
  Programmable Search* (an **API key** and the **Search engine ID**), *Brave Search*, *Tavily* or *Perplexity* (an **API key**).
- **URL**: replaces the provider's own address for the others (a mirror, a proxy).
- **Only these sites**: one domain per line limits the source to them; empty is the whole web.
- **On**: a source that is off is never used.
- **Test** searches with the source as it is typed, before it is saved.

**Searching** limits each question: **Searches per question** and **Pages per question** (a model that keeps going is told it
has reached them and answers with what it has), **Results per search**, the **Language of the results**, the timeout, **Safe search**, and a
proxy with its login.

**Reading pages** is done by the server itself (HTML and PDFs), or by a
[crawl4ai](https://github.com/unclecode/crawl4ai) server (its address and token), which also reads pages built by JavaScript when it
renders them. A PDF is always read by the server, and so is a page crawl4ai gives no text for. A long page or document comes to the
model in parts of **Most characters of a page**: it reads the next part, or asks for the passages with a product's name. Read by the server itself, a page cannot lead it to
localhost or your local network unless **Pages on the server's own network** is on. **Test** reads the page at the address typed.

Keys, tokens and proxy logins are stored encrypted and never shown again: a saved one says *Saved; type to replace it.* **Save**
stores the whole tab.

## Extensions

![The Extensions tab](../../images/admin-extensions.png)

Extensions add model providers (Anthropic, Google, xAI) and other features. They are JAR files in the extensions folder of the data folder
(`~/.nomd/extensions`, or `data/extensions` in Docker), loaded when the server starts. **Load Extension (.jar)** uploads one without a restart, **Refresh** reads the
list again, and the table shows each extension's **ID**, **Extension Name**, **Version**, **State** and a **Valid** or **Invalid** report that says whether it fits this version of nomd.
Start and stop a loaded one, or **Unload** it (its JAR is deleted from the folder, after asking). What an extension lets you set is in
[Settings → Extension Settings](../settings.md).
