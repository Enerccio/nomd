---
label: User guide
icon: person
order: 900
expanded: true
---

# User guide

This part of the manual is for people who run nomd and keep their food diary in it: installing the server, logging what you
eat, building your own foods and recipes, and connecting a language model and the phone app. It explains every screen and
setting.

## How nomd fits together

nomd has four parts.

- **The server** keeps everything: your diary, foods, recipes, measurements and settings, in a database in its data folder. You
  use it in a browser. It runs in Docker on a machine of yours, or as a [desktop app](getting-started/desktop-app.md) on the
  computer you sit at.
- **The phone app** is the second way in. It does everything the web does except administration and a few advanced settings, and
  it is where logging is quick: the barcode scanner, the camera, the weighing calculator. There is an
  [iPhone app](phone/ios.md) that also reads your measurements, sleep and workouts from [Apple Health](phone/apple-health.md),
  and an [Android app](phone/android.md) for phones and tablets that reads them from Health Connect.
- **Language models** are optional. You give nomd access to one (a local server such as llama.cpp, Ollama or LM Studio, or a
  hosted service), and it can then evaluate your day, answer questions about your diary, and log food from words and photos. nomd
  never takes a nutrient value from a model: the model finds foods in the databases and estimates an amount, and every number
  comes from the food. Everything a model proposes waits for your confirmation. See [Language models](language-models.md).
- **Food databases** are where generic and branded foods come from. nomd ships with none: the administrator of the server
  uploads the files of the national tables, USDA and Open Food Facts that they want. Your own foods and recipes do not need any
  of them. See [Food databases](administration/food-databases.md).

```
   your browser  ───►  server  ◄───  phone app
                         │   ▲
   language models ◄─────┘   └──── food databases (files the administrator uploads)
```

## What you can do

| You want to | Go to |
|---|---|
| Log what you eat, move and copy entries, finish a day | [The diary](diary/index.md) |
| Record weight and other measurements | [Measurements](diary/biometrics.md) |
| Log a workout and its calories | [Exercise](diary/exercise.md) |
| Ask about your diary, or have your day evaluated | [Chat and evaluation](diary/chat.md) |
| Log a meal or a label from a photo or a description | [Logging from photos](diary/photos.md) |
| Back up your diary, move it to another server | [Your data](diary/import-export.md) |
| See today at a glance | [Dashboard](dashboard.md) |
| See how your weeks and months went | [Statistics](statistics.md) |
| Know what food is at home and until when | [Inventory](inventory.md) |
| Plan a dish, buy for it, cook it and log it | [From a wish to the plate](from-wish-to-plate.md) |
| Give a recipe, a food or a meal to another user | [Sharing](sharing.md) |

## Where to start

1. [Getting started](getting-started/index.md): install the server, make your account, find your way around.
2. [The diary](diary/index.md): where you spend your time.
3. [Foods](foods/index.md): searching the [food database](foods/food-database.md), making your own
   [custom foods](foods/custom-foods.md), cooking by weight with [recipes](foods/recipes.md).
4. [Settings](settings.md): your body and daily calorie limit, the diary's groups and warnings, nutrient targets.
5. [Language models](language-models.md): connecting one, if you want it.
6. [The phone app](phone/index.md).

If you run the server for others, or you are the only one and just set it up: [Administration](administration/index.md) and
[Food databases](administration/food-databases.md) are the pages for you. The first thing to do on a new server is upload a
food database.

## All pages

| Page | What it covers |
|---|---|
| [Getting started](getting-started/index.md) | Installing and first start |
| [The diary](diary/index.md) | The day, the calendar, groups, entries, finishing days |
| [Foods](foods/index.md) | The food sections of the workspace |
| [Supplements](supplements.md) | Supplement stacks and their upper limits |
| [Inventory](inventory.md) | The food at home, receipts, the shopping list, cooking and its planner |
| [Kitchenware](kitchenware.md) | Your pots, pans and boxes with their weights |
| [Bloodwork](bloodwork.md) | Your blood tests, their markers over time |
| [Dashboard](dashboard.md) | Today at a glance |
| [Statistics](statistics.md) | Graphs over time |
| [Sharing](sharing.md) | Foods, recipes and meals users offer each other |
| [Settings](settings.md) | Your profile, diary, labels and targets |
| [Language models](language-models.md) | Connecting and choosing models |
| [Trash](trash.md) | Restoring what you deleted |
| [Administration](administration/index.md) | Users, backups, updates and more, for administrators |
| [The phone app](phone/index.md) | The iPhone and Android apps, Apple Health and Health Connect |

!!!info The diary stays yours
Nothing leaves your server unless you set up a language model that runs elsewhere, and then only what you ask it about: the day
shown, the foods it looks up, your photos. A model that runs on your own machine keeps even that at home.
!!!
