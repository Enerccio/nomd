---
label: Your data
icon: arrow-switch
order: 860
---

# Your data

Your diary is yours, and you can take it out of nomd and put it back. nomd has one file format for that, the **nomd data file**: a
JSON file with your foods, recipes, diary, measurements, exercise and nutrient targets. You use it to keep a copy of your own
data, to move your account to another server, and to bring in a history from another program.

It is at the bottom of the [diary](index.md), in a folded section called **Your data**. Unfold it.

![Your data: Export data and Import data](../../images/diary-your-data.png)

The section says what the two buttons do, and has:

- **Export data**: downloads your data as `nomd-<date>.json`.
- **Import data**: uploads a `.json` file (up to 64 MB) and imports it.

## Exporting

**Export data** writes everything of yours that can move:

| In the file | Details |
|---|---|
| your **foods** | your own foods, **supplements** and **recipes**: values per 100 g (per unit for a supplement), portions, default portion, barcodes, brand, category, notes, aliases and where the values came from. A recipe has its ingredients, final weight and portions. Foods you deleted are left out, unless a recipe or an entry still uses them |
| your **diary** | every day with entries: the food, the amount, the portion and unit as you logged it, the time and the meal group. And for the day: whether it is finished, and its note |
| **biometrics** | weight and the other measurements, with their time and where they came from |
| **exercise** | activity, minutes, energy |
| **targets** | your minimum, maximum and upper limit of nutrients |
| **inventory** | your places and the [food at home](../inventory.md), with its dates, what the diary and your cooking took from it, and what stands for what. What is in the basket of a shopping trip is written as waiting to be put away; photos of unknown products are left out. With it go the [receipts](../inventory.md#receipts) you confirmed, without their photos, what the shops' texts mean, the [recipes planned to cook](../inventory.md#recipes-planned-to-cook) and the [shopping list](../inventory.md#shopping-list) |

A food from a food database is not copied into the file: an entry or an ingredient refers to it by the database and its id. That
keeps the file small, and it means **the server that imports the file must have the same databases**.

Not in the file: supplement stacks, kitchenware, your settings (groups, profile, labels, prompts), the photos of foods, kitchenware
and your body, language models and other users. A file is not a backup of the server: for that see **Database Backups** in
[Administration](../administration/index.md) and [Server (Docker)](../getting-started/docker-server.md#backups).

## Importing

**Import data** takes a data file and changes **only what the file has**. nomd says what it did:

> Imported 4 new and 2 updated foods, 31 diary days (118 entries), 40 biometrics, 12 exercises and 0 targets. 3 warnings.

and lists the warnings under the buttons. A file that is not a data file (or a version of the format this nomd does not read) is
refused with `Not a nomd data file: ...`.

How the parts of the file meet what you already have:

- **Foods** are found again by their database and id, else by the id they had in the file, which for a file from nomd is the
  food's own id. A food that is found is **updated**, one that is not is **created**. Importing the same file again therefore
  updates and creates nothing twice.
- **A diary day** of the file **replaces that day** in your diary: its entries, whether it is finished, and its note. Days the file
  does not have stay as they are. Entries you added to a day since the export are replaced by the file's.
- **Exercise** is replaced by day in the same way.
- A **measurement** is updated when one of the same kind, time and origin is already there, else added.
- A **target** replaces the target of its nutrient.
- The **inventory** is found again by its id and updated. Importing a diary takes nothing off the food at home besides what the file says it took.

So the same file imported twice changes nothing the second time. **Export first** if you are unsure: the day replacement is the
one change you may want to undo.

### Warnings

An import does not stop at what it cannot read: it leaves that out and tells you. The usual warnings are:

- a food of a database that is **not on this server** (`...: the food usda-sr-legacy 170000 is not on this server; left out`): the
  administrator uploads the database first, see [Food databases](../administration/food-databases.md), and you import again;
- a nutrient that nomd does not have in its catalog;
- an amount in a portion the food does not have (the grams of the file are used), or an entry with no amount;
- a date or time nomd cannot read.

## Moving to another server

1. On the old server, **Export data**.
2. On the new server, make sure the same food databases are uploaded (see above), then log in and **Import data**.
3. Set up what the file does not carry: your profile and settings, supplement stacks, kitchenware and language models.

The photos of your foods do not travel: they stay on the old server.

## Coming from Cronometer

nomd has **no Cronometer importer**: it cannot read Cronometer's files itself. What it has is its data file, which is a documented
format that a converter can write.

What Cronometer gives you is the problem a converter has to solve: its export of the diary lists foods **by name only**, with
amounts in a unit as you logged them and no nutrients; its custom foods and recipes are not in that export at all, and its
generic foods have to be matched to those of the open databases nomd uses. A converter writes the foods it can resolve as your own
foods and database references, and the rest as warnings. The format and its limits are in the
[developer guide](../../developer/index.md).

If you do not have such a converter, you can start your diary here from today and make the foods you eat as
[custom foods](../foods/custom-foods.md) or [from labels](photos.md#foods-made-from-labels). There is no export to a Cronometer-style
CSV yet.

## Your data and the language model

Exporting and importing involve no model. A model sees only what you ask it about, see [Chat and evaluation](chat.md).
