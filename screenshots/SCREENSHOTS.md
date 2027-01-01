# Screenshots of the manual

This folder is a **scripted environment that takes every picture of the manual** (`manual/images/`) from the same made-up
dataset: its own nomd server with its own data folder, a fake inference server instead of a language model (no API key, no
network), and headless Google Chrome driven by Playwright. It follows Joi's environment (`../joi/screenshots`), which follows
Marginalia's. Nothing here touches `~/.nomd`.

The text is written for an agent (or a person) who has to retake pictures: what exists, how to start it, how to get back to
an earlier state, and what each script does. Read [Rules](#rules) before you change a script.

```
screenshots/
  SCREENSHOTS.md      this file
  package.json        playwright-core (the browser is the installed Google Chrome, nothing is downloaded)
  bin/                env.sh, start-app.sh, stop-app.sh, start-llm.sh, stop-llm.sh, snapshot.sh, restore.sh,
                      rebuild.sh (+ chain.txt), shoot-all.sh, shoot-some.sh, publish.sh, list-images.py, listening-pids.sh
  flows/              NN-name.mjs / .sh = a step of the setup chain, shoot-*.mjs = only pictures
  lib/                shot.mjs (browser, login, dialogs, snap helpers), api.mjs (the HTTP API with a password-grant token)
  llm/                mock-llm.mjs (fake OpenAI-compatible server) and rules.mjs (what it answers)
  dataset/            alex.mjs (the made-up account's foods, recipes and 60 days of diary, as a nomd data file),
                      pictures.mjs (draws the made-up photos into assets/)
  assets/             the drawn photos the flows upload            (not in Git: made again by dataset/pictures.mjs)
  steps/              <name>.tar.gz of the data folder after each step   (not in Git)
  .data/nomd/         the server's data folder (NOMD_DATA)          (not in Git)
  .run/               pid files, logs, the dataset file, the fake model's request log   (not in Git)
  out/                the pictures that were taken, before bin/publish.sh copies them   (not in Git)
```

## Requirements

* The server builds from this checkout: `bin/start-app.sh` runs `mvn -DskipTests jetty:run` in `nomd-server` with
  `-Dnomd.data=.data/nomd` (JDK 25+, set in `bin/env.sh`, `NOMD_JAVA_HOME` overrides it). Install the platform and the
  protocol first when they changed (CLAUDE.md, Commands). The first start builds the frontend and takes minutes.
* Node.js 20+ (`npm install` in this folder, once) and Google Chrome.
* The step `05-reference` copies the public reference databases (USDA SR Legacy and Foundation Foods, BLS, Ciqual, the
  Compendium's `activities.json`) from `~/.nomd/reference` (`NOMD_REFERENCE` overrides it). Only those public files are
  copied, never anything else of `~/.nomd`.
* For the iPhone pictures: Xcode, the app built for the Simulator (CLAUDE.md), a Simulator device.

Ports: the server runs on **8189**, the fake model on **8188** (`bin/env.sh`), so the development server on 8080 is not in
the way. The URL is `http://127.0.0.1:8189`, not `localhost`: cookies ignore ports, two `localhost` servers log each other out.

## Accounts and the dataset

| What | Value |
|---|---|
| Account | `alex` / `nomd-demo`, *Alex Novak*, the administrator (made by the first start) |
| Other users | `sam` (*Sam Weber*) and `kim` (*Kim Lee*), made in `06-users` for the Users tab |
| Language model | *Local model*: OpenAI compatible, `http://127.0.0.1:8188/v1`, key `demo-key`, model `nomd-demo-vision`, multimodal; Alex's default |
| Diary | 60 days up to today (`dataset/alex.mjs`, seed fixed): the last 12 days finished, today a full day (breakfast, lunch as the group of foods *Chicken bowl*, dinner, snacks with a planned yogurt at 21:00) |
| Body | 34, male, 178 cm, weight from 78.2 to 76.4 kg (today 07:15), body fat 19.5 %, target 72 kg, automatic limit with a 400 kcal deficit |
| Foods | own foods (*Oat flakes* by *Mill & Co*, *Greek yogurt 2 %*, *Banana*, *Chicken breast*, ...), supplements (*Whey protein*, *Vitamin D3 2000 IU*, *Magnesium 200 mg*, *Fish oil*) |
| Recipes | *Vegetable chili* (1,430 g cooked, *1 plate* = 1/5, *Large bowl* 450 g), *Banana pancakes*, *Lentil soup*, *Chicken and rice* |
| Stacks | *Morning* (08:00, every day) and *Training days* (17:30, Mon Wed Fri) |
| Kitchenware | *Blue pot* (1,120 g, lid 330 g), *Frying pan*, *Lunch box*, *Glass bowl* |
| Inventory | yogurt, chicken, oats (one pack opened), bananas and olive oil (a staple) in the fridge, freezer and pantry; a yogurt and a chicken still to be put away |
| Trash | the food *Almond drink*, the stack *Old stack*, the cookware *Baking tray* |
| API keys | *Home Assistant* (read) and *Script* (write, 30 days) |

All of it is made up. **Never put real data (a diary, weights, products of a real person) into the dataset or a picture.**

The chain (`bin/chain.txt`, each line a flow and the snapshot taken after it):

| Step | Flow | What it does |
|---|---|---|
| `01-admin` | `00-first-start.mjs` | the first start: the administrator account (pictures `first-start`, `login`) |
| `02-dataset` | `01-dataset.mjs` | the light theme; imports `.run/alex.nomd.json` (made by `dataset/alex.mjs`) through Diary → Your data → Import data |
| `03-model` | `02-model.mjs` | the language model *Local model* (pictures `models-dialog`, `models-list`) |
| `04-seed` | `03-seed.mjs` | through the HTTP API: the profile, the stacks, the kitchenware and the deleted things in the trash |
| `05-reference` | `04-reference.sh` | copies the reference databases into the data folder |
| `06-users` | `05-users.mjs` | the users `sam` and `kim`, the API keys, Alex's instructions to the assistant (Settings → Diary) |

### The fake model

`llm/mock-llm.mjs` (no dependencies) answers `GET /v1/models` (`nomd-demo-chat`, `nomd-demo-vision`) and
`POST /v1/chat/completions` (streaming or not, with tool calls). **What** it answers comes from `llm/rules.mjs`: the first
rule whose `when(ctx)` is true. nomd's features run a tool loop, so a rule plays it by stage: what it calls next depends on
which tools have answered so far (`toolResults(ctx)`), and it reads the ids of foods from the results (`[food <id>]`). The
rules know the prompts by their words (*food logging assistant*, *recipe assistant of nomd*, *kitchen assistant of nomd*,
*nutrition assistant of nomd*, *Evaluate my day*, *You read the receipts of shops*). It never looks at a photo: what it says about one is written in the rule,
for the drawn pictures of `dataset/pictures.mjs` (a plate of chicken, rice and broccoli; two packages with a nutrition label;
a pot on a kitchen scale; the receipt of a shop that does not exist, with the day it is drawn on).

Control endpoints: `POST /_queue {"reply": "...", "toolCalls": [...]}` (a one-shot answer that wins over the rules),
`GET /_log` (the last requests, all of them in `.run/llm-requests.jsonl`), `POST /_reset`. When a new kind of request shows up,
look at the log, then add a rule.

## Commands

```sh
cd screenshots && npm install                     # once
bin/rebuild.sh                                    # the whole setup chain from an empty data folder
bin/rebuild.sh 03-model                           # restore that step and run the rest of the chain
bin/shoot-all.sh                                  # all pictures that the chain does not take itself
bin/publish.sh --dry ; bin/publish.sh             # compare / copy out/*.png to manual/images/
bin/shoot-some.sh 06-users shoot-foods.mjs        # restore a state and run only those flows
bin/restore.sh 06-users                           # go back to a step (stops the app, replaces the data folder, starts the app)
bin/snapshot.sh <name>                            # save the current data folder as steps/<name>.tar.gz
bin/start-app.sh | bin/stop-app.sh | bin/start-llm.sh | bin/stop-llm.sh
node flows/shoot-diary.mjs                        # one flow, on the running server
node dataset/pictures.mjs                         # draw the photos into assets/ again
python3 bin/list-images.py                        # the table of all pictures below
```

`bin/snapshot.sh` and `bin/restore.sh` stop the server first, because SQLite keeps a write-ahead log: a copy of the folder of
a running server is not consistent. `restore.sh 00-empty` gives an empty data folder.

Every flow starts a fresh browser (1920x932, light), logs in and works through the real UI. Pictures are written to
`out/<name>.png`; names starting with `_` are scratch files (`_fail-<name>.png` is the page at a failure). The text of the
build under the login button, tooltips and toasts are hidden. `shoot-llm` changes data (it keeps an evaluation and creates
foods), so `shoot-all.sh` runs it on a fresh copy of `06-users`, and `shoot-receipts` (a trip and a draft) and `shoot-cooking` (it picks a food, cooks nothing) and `shoot-shopping` (plans and a list) and `shoot-planner` (a conversation) on others; a second run on the same state shows *No food created*.

## The iPhone app

The five `ios-*` pictures are taken by hand in the iOS Simulator (a 6.3-inch iPhone, light appearance, English), from the app
built for the Simulator (CLAUDE.md), against the screenshot server on step `06-users`:

1. `xcrun simctl status_bar <udid> override --time 9:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3`,
   `xcrun simctl ui <udid> appearance light`; erase the app's data (uninstall and install it again) for the login screen.
2. `ios-login`: the server field `192.168.1.20:8080` (an address of a home network, made up), Login `alex`, the keyboard hidden.
3. Change the server to `127.0.0.1:8189` (the Simulator reaches the Mac at localhost), the password `nomd-demo`, Log in.
4. `ios-diary` (today), `ios-foods` (Foods tab), `ios-more` (More tab), `ios-apple-health` (More → Apple Health, sync off,
   cropped to its top 1100 px).

Save each with `xcrun simctl io <udid> screenshot out/<name>.png`. The Simulator sometimes drops typed text when a tap and
typing come together: type a field, look at a screenshot, then go on.

The printed guide to the iPhone app (a PDF in English and Slovak) has its own data and a UI test that takes its pictures: see
[guide/README.md](guide/README.md).

## The Android app

The `android-*` pictures are taken by hand in the Android Emulator (a phone and a 10 to 11-inch tablet held sideways, light theme, English),
from the debug APK (CLAUDE.md), against the same server on step `06-users`; the emulator reaches it at `10.0.2.2:8189`:

1. The status bar: `adb shell settings put global sysui_demo_allowed 1`, then the broadcasts of `com.android.systemui.demo`
   (`clock -e hhmm 1700`, `notifications -e visible false`, `battery -e level 100 -e plugged false`).
2. Log in as `alex`. On the phone `android-diary` (today); on the tablet `android-tablet-diary` (today) and
   `android-tablet-recipe` (Foods → Recipes → *Vegetable chili* → **Change the ingredients**) and `android-tablet-inventory` (Inventory, a food open).
   `android-shopping` (Inventory → Shopping) needs an emulator started with a drawn package as its camera
   (`-camera-back imagefile:<picture.png>`), never a photo of a real product.
3. `adb exec-out screencap -p`, scaled to 900 px wide (phone) or 1600 px (tablet).

The app's today is the server's: before **Day starts at** (at night) it is the day before, so take them in the daytime.

## Rules

* One state per picture: a flow says which step it needs; after a flow fails, restore the step before running it again.
* Never use real data. The photos are drawn, the foods, brands and people made up.
* Coordinates are for 1920x932; a control's text or label beats a coordinate (`lib/shot.mjs` has `rowControl` for the
  buttons in the diary's group rows).
* Look at the pictures with your own eyes before publishing; `bin/publish.sh --dry` shows what changed.
* Run one heavy thing at a time: the server, Chrome and a Maven build together are a lot for the machine.

## Pictures

(Generated by `python3 bin/list-images.py`.)

| Picture | Flow | State | Used in |
|---|---|---|---|
| `admin-api-access.png` | `shoot-settings` | 06-users | user/administration/index.md |
| `admin-backups.png` | `shoot-settings` | 06-users | user/administration/index.md |
| `admin-extensions.png` | `shoot-settings` | 06-users | user/administration/index.md |
| `admin-food-database-sync.png` | `shoot-settings` | 06-users | user/administration/food-databases.md |
| `admin-food-databases.png` | `shoot-settings` | 06-users | user/administration/food-databases.md |
| `admin-users.png` | `shoot-settings` | 06-users | user/administration/index.md |
| `android-diary.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/android.md |
| `android-shopping.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/android.md |
| `android-tablet-diary.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/android.md |
| `android-tablet-inventory.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/android.md |
| `android-tablet-recipe.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/android.md |
| `dashboard.png` | `shoot-diary` | 06-users | user/dashboard.md |
| `diary-add-food.png` | `shoot-diary` | 06-users | user/diary/index.md |
| `diary-biometric-dialog.png` | `shoot-diary` | 06-users | user/diary/biometrics.md |
| `diary-chat.png` | `shoot-llm` | a fresh 06-users, the fake model | user/diary/chat.md |
| `diary-day.png` | `shoot-diary` | 06-users | user/diary/index.md |
| `diary-exercise-dialog.png` | `shoot-diary` | 06-users | user/diary/exercise.md |
| `diary-finished-day.png` | `shoot-diary` | 06-users | user/diary/index.md |
| `diary-info-panel.png` | `shoot-llm` | a fresh 06-users, the fake model | user/diary/index.md |
| `diary-photo-dialog-proposal.png` | `shoot-llm` | a fresh 06-users, the fake model | user/diary/photos.md |
| `diary-photo-dialog-request.png` | `shoot-llm` | a fresh 06-users, the fake model | user/diary/photos.md |
| `diary-selection-label.png` | `shoot-diary` | 06-users | user/diary/index.md |
| `diary-your-data.png` | `shoot-diary` | 06-users | user/diary/import-export.md |
| `first-start.png` | `00-first-start` | 00-empty | user/getting-started/first-start.md |
| `foods-custom-food.png` | `shoot-foods` | 06-users | user/foods/custom-foods.md |
| `foods-custom-list.png` | `shoot-foods` | 06-users | user/foods/custom-foods.md |
| `foods-database-food.png` | `shoot-foods` | 06-users | user/foods/food-database.md |
| `foods-database-search.png` | `shoot-foods` | 06-users | user/foods/food-database.md |
| `foods-dock.png` | `shoot-foods` | 06-users | user/foods/index.md |
| `foods-from-photos.png` | `shoot-llm` | a fresh 06-users, the fake model | user/foods/custom-foods.md |
| `inventory.png` | `shoot-inventory` | 06-users | user/inventory.md |
| `inventory-cook.png` | `shoot-suggestions` | a fresh 06-users, the fake model | user/inventory.md |
| `inventory-eat.png` | `shoot-suggestions` | a fresh 06-users, the fake model | user/inventory.md |
| `inventory-receipt.png` | `shoot-receipts` | a fresh 06-users, the fake model | user/inventory.md |
| `ios-apple-health.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/apple-health.md |
| `ios-diary.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/ios.md |
| `ios-foods.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/ios.md |
| `ios-login.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/ios.md |
| `ios-more.png` | `by hand` | the iOS Simulator on step 06-users | user/phone/ios.md |
| `kitchenware-from-photos.png` | `shoot-llm` | a fresh 06-users, the fake model | user/kitchenware.md |
| `kitchenware-list.png` | `shoot-foods` | 06-users | user/kitchenware.md |
| `login.png` | `00-first-start` | 00-empty | user/getting-started/first-start.md |
| `models-dialog.png` | `02-model` | 02-dataset | user/language-models.md |
| `models-list.png` | `02-model` | 02-dataset | user/language-models.md |
| `phone-web-diary.png` | `shoot-phone` | 06-users | user/phone/index.md |
| `phone-web-drawer.png` | `shoot-phone` | 06-users | user/phone/index.md |
| `recipe-assistant.png` | `shoot-llm` | a fresh 06-users, the fake model | user/foods/recipes.md |
| `recipe-at-home.png` | `shoot-cooking` | a fresh 06-users | user/inventory.md |
| `recipe-cooked.png` | `shoot-cooking` | a fresh 06-users | user/inventory.md |
| `plan-cooking.png` | `shoot-shopping` | a fresh 06-users | user/inventory.md |
| `planner-dish.png` | `shoot-planner` | a fresh 06-users, the fake model | user/inventory.md |
| `planner-questions.png` | `shoot-planner` | a fresh 06-users, the fake model | user/inventory.md |
| `recipe-planned.png` | `shoot-shopping` | a fresh 06-users | user/inventory.md |
| `shopping-list.png` | `shoot-shopping` | a fresh 06-users | user/inventory.md |
| `diary-to-cook.png` | `shoot-shopping` | a fresh 06-users | user/diary/index.md |
| `recipe-editor.png` | `shoot-foods` | 06-users | user/foods/recipes.md |
| `settings-api-keys.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-diary.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-diary-assistant.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-energy.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-general.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-labels.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-pair-device.png` | `shoot-settings` | 06-users | user/settings.md |
| `settings-targets.png` | `shoot-settings` | 06-users | user/settings.md |
| `statistics-energy.png` | `shoot-diary` | 06-users | user/statistics.md |
| `statistics-general.png` | `shoot-diary` | 06-users | user/statistics.md |
| `statistics-reviews.png` | `shoot-llm` | a fresh 06-users, the fake model | - |
| `supplements-food.png` | `shoot-foods` | 06-users | user/supplements.md |
| `supplements-stack-editor.png` | `shoot-foods` | 06-users | user/supplements.md |
| `trash.png` | `shoot-settings` | 06-users | user/trash.md |
| `workspace.png` | `shoot-diary` | 06-users | user/getting-started/first-start.md |
