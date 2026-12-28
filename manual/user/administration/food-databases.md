---
label: Food databases
icon: database
order: 100
---

# Food databases

nomd ships **no food data**. The foods in the [Food database](../foods/food-database.md) section, which every user of the server
searches, are files that the administrator downloads from their publishers and uploads here. Your own foods and recipes work without any of them, but a
new server is empty until you import some.

!!!warning The licences are yours to check
Whether a database's licence allows using it on your server, and showing it to its other users, is the responsibility of the
administrator or the host, not of nomd. Every card below says what its licence asks for (often to name the source). The page says this too.
!!!

Open **Admin → Food databases**. At the top is the hint and the [translation of names](#translated-names). Under it come one **card per database**
nomd can import, and last the card for the [exercise activities](#exercise-activities).

![The Food databases tab](../../images/admin-food-databases.png)

## Importing a database

The list of databases is fixed: the ones below. Each card has the database's name and how many of its **foods are on this server**
(*1,246 foods on this server*), a description with the file to upload and its licence, a **Download** link to the publisher's page, and **Upload file**.

1. Press **Download** and get the file named on the card from the publisher's page. The server downloads nothing itself, so nomd works offline and **you** pick the release (the one exception is Open Food Facts when you turn on its [automatic update](#updating-open-food-facts-automatically)).
2. Press **Upload file** on **that database's card** and pick the file as it came: do not unpack a ZIP unless the card says so.
3. The import runs in the background; the card says *The import runs in the background and takes a few minutes; you may leave this page* and counts *12,300 foods read*.
   Only one import runs at a time (*A food database import is already running.*).
4. When it is done the card says *Imported 7,140 foods (0 used foods refreshed, 0 left out). 0 warnings.* and the food count is updated. The foods are searchable at once.

There is no guessing which database a file belongs to: you upload into a card, and a file of another database is refused before anything is written
(*This file is not BLS: it looks like a USDA FoodData Central download.*). The format is checked from the start of the file; the three USDA
databases share one format and are told apart by the first food's type.

**A newer release** of a database is uploaded into the same card. It replaces the database as a whole, and the foods of it that are already in use (logged,
in recipes) are refreshed from it: the diary entries and recipes that use them follow the corrections of the new release (the card says how many it refreshed). A food the new
release no longer has stays as it was. Each database is kept in a file of its own in the data folder (`reference`), apart from the main database, so even a database of millions of products does not
make the diary's backups bigger or its queries slower.

The upload accepts up to 2 GB. If it fails at a smaller size, a reverse proxy in front of nomd is probably limiting the size of uploads.

## The databases

A sensible start is **USDA SR Legacy** for the most complete nutrients of generic foods, **Open Food Facts** for products with barcodes, and the national table of
your own country. The files and licences are those of the cards.

| Database | What it is | File to upload | Licence and credit |
|---|---|---|---|
| **USDA FoodData Central: Foundation Foods** | US raw and lightly processed foods with new analyses (about 420 foods) | the Foundation Foods JSON ZIP | public domain (CC0) |
| **USDA FoodData Central: SR Legacy** | the classic US database, last release 2018 (about 7,800 foods, the most complete nutrients) | the SR Legacy JSON ZIP | public domain (CC0) |
| **USDA FoodData Central: FNDDS** | American dishes as eaten (about 5,400 foods) | the FNDDS (survey) JSON ZIP | public domain (CC0) |
| **USDA FoodData Central: Branded Foods** | US packaged products from their labels (about 450,000), with barcodes; label nutrients only | the Branded Foods JSON ZIP (about 200 MB) | public domain (CC0) |
| **Bundeslebensmittelschlüssel (BLS) 4.0** | the German national database, Central European foods (7,140 foods, 138 nutrients, no portions) | `BLS_4_0_Daten_2025_DE.xlsx` or the English `BLS_4_0_Data_2025_EN.xlsx` | CC BY 4.0, name the Max Rubner-Institut |
| **NutriDatabáze.cz** | the Czech database of ÚZEI (about 1,100 foods, basic nutrients only) | the data export CSV, after a free registration | the data may not be passed on; cite NutriDatabaze.cz, its version, ÚZEI, Praha |
| **Canadian Nutrient File 2015** | Canadian foods (about 5,700 foods, 150 nutrients, household measures), English and French names | the CSV ZIP of the entire database (`cnf-fcen-csv.zip`) | free; the values may not be changed; name Health Canada |
| **Swiss Food Composition Database (FSVO)** | Swiss foods as eaten (about 1,250 foods, about 45 nutrients), English names | `Swiss_food_composition_database.xlsx` | free, also commercially, with acknowledgement of the source |
| **Swedish Food Agency food database** | Swedish foods and dishes (about 2,600 foods, about 55 nutrients) | `LivsmedelsDB.xlsx`: on the search page switch to *In English*, then *Download the whole database*; the Swedish export is read too | CC BY 4.0; the values may not be changed; name the source and its version |
| **Standard Tables of Food Composition in Japan (MEXT)** | Japanese tables, 8th edition with the 2023 supplement (about 2,500 foods), names in Japanese only | the main table's Excel, *第2章（データ）* (`…_02.xlsx`) | may be used freely; state the source |
| **Ciqual (ANSES, France)** | French table: cheeses, charcuterie, pastries, dishes (about 3,200 foods, about 65 nutrients), English and French names | the table in **XML** format, the ZIP (`XML_2020_07_07.zip`), not the Excel | Licence Ouverte (Etalab); name Anses, Ciqual, with the year |
| **CoFID, McCance and Widdowson (UK)** | UK foods as eaten (about 2,850 foods, about 60 nutrients). Alcoholic drinks are per 100 ml and taken as per 100 g | the 2021 workbook, not the old foods file | Open Government Licence v3.0; name CoFID, Public Health England |
| **Fineli (THL, Finland)** | Finnish foods and dishes (about 4,200 foods), English names, household measures | the open data package with all components, the ZIP (`Fineli_Rel20.zip`) | CC BY 4.0; name Fineli, THL, with the release |
| **Open Food Facts (products)** | products from all over the world entered by volunteers (millions; those with a name and an energy are taken), with barcodes, the serving and the package | the CSV export (`en.openfoodfacts.org.products.csv.gz`, about 1.5 GB; the import takes a while) | Open Database License (ODbL); name Open Food Facts |

Open Food Facts takes every product with a name and an energy (kcal, or kJ). Values that cannot be (negative, more than 100 g in 100 g, more
than 950 kcal in 100 g) are left out of a product, and alcohol is taken from its percentage by volume.

## Updating Open Food Facts automatically

Open Food Facts changes every day, so its card can keep it current by itself. Under the upload, tick **Update automatically**, set
**Schedule (cron)** and press **Save Schedule**. The schedule is a cron expression, *minute hour day-of-month month day-of-week*, the same as for
[backups](index.md): `0 2 * * 1` (Mondays at 2:00) at first, `30 3 * * *` every day at 3:30, `@weekly`. While it is ticked, the line under the
fields lists the next three times (*Next updates: 14/12/2026 02:00, …*); a schedule that is not valid is marked and not saved.

![The Open Food Facts card with its automatic update ticked and the next times](../../images/admin-food-database-sync.png)

At each scheduled time the server asks Open Food Facts for its CSV export, only for an export newer than the one it imported last. When there
is a newer one it downloads it (about 1.5 GB, into the data folder, deleted after the import) and imports it like an uploaded file: the foods in
use are refreshed from it. When the export has not changed, nothing is downloaded. The card says how the last update went: *Last update
14/12/2026 02:00: 3,506,769 foods imported.*, *…: the export had not changed.*, or *… failed: …* with the reason (the database then stays as
it was). A time missed while the server was not running is made up about five minutes after it starts.

**Update now** runs an update at once and shows its progress on the card (*Downloading the export: 512 of 1,489 MB*, then the foods read).
Only one update or import runs at a time. The server needs to reach `static.openfoodfacts.org` (and the storage it redirects to) for this.

## Photos of products

Open Food Facts has photos of most products. The import brings only where they are; the server fetches a photo the first time somebody
sees the product, and keeps a copy in its data folder (`cache/off-photos.sqlite`, not in the backups):

- up to 500 MB of **thumbnails** for the lists, and up to 2 GB of **photos** for the opened foods;
- when a limit is reached, those used the longest ago are removed. One that is needed again is fetched again.

The line under **Photos of products** says how much is kept. Open Food Facts sees which products your server asks for, not which user asked.
Untick **Photos of products** to show none: the kept copies are removed and nothing is fetched. The server needs to reach
`images.openfoodfacts.org`. If no product shows a photo, press **Update now**: the
import brings where they are.

## Unknown barcodes

A barcode that none of the databases on the server has (a product newer than the last import, say) is asked of Open Food Facts online when a user
scans it. The product found is stored as a shared food, like an imported one that is used. The request has the barcode and nothing about the user, and a code they do
not have is not asked for again for a day. Untick **Ask Open Food Facts about unknown barcodes** on the Open Food Facts card to never ask. The server needs to
reach `world.openfoodfacts.org`.

## Sending products to Open Food Facts

Users can send a product they have entered, or photos of one, to Open Food Facts; see
[Sending a product to Open Food Facts](../foods/custom-foods.md#sending-a-product-to-open-food-facts). It needs an account there, one for the
whole server: type its **User name** and **Password** on the Open Food Facts card and press **Save**. The password is stored encrypted and never
shown again; an empty password keeps the saved one. Without a user name nobody can send anything, and the button is not shown.

Products go to Open Food Facts' **test server** (`world.openfoodfacts.net`), not to the public database. It has accounts of its own: make one there.
What is sent is made under your account. Beside it goes a random number for each user, so that Open Food Facts could block one user and not the whole
server; it says nothing about who the user is. The server needs to reach `world.openfoodfacts.net`.

## Translated names

The databases are in their own languages, mostly English. nomd's interface speaks English, German, French, Spanish, Italian, Czech, Slovak, Japanese and
Korean, and the administrator can have the **names** of the foods translated into those languages, so that your users see and find foods in
their own. It is done once per database and language, not on every search, so that the names are found before anybody opens them.

At the top of the tab:

| Field | Meaning |
|---|---|
| **Model** | the language model that translates. It is a model of yours from [Inference Providers](../language-models.md#adding-a-model). A small, cheap one does it well |
| **Language** | the language to translate into. English, the source, is not on the list |

Then press **Translate names** on the card of a database (or on the card of the activities).

- The names go to the model **a hundred at a time**, as many requests at once as the model's **Connections** allow (8 at most). Only names are sent, never values.
- While it runs the button becomes **Stop** and the card says *Translating: 2,300 of 7,800*. A stopped run keeps what it has translated.
- At the end: *Translated 7,790 names; 10 got no translation (tried again on the next run).* A name the model left out stays untranslated and is tried again next time.
- Each card shows how many names it has in the language: *Names in Slovak: 7,790 of 7,800*.
- The translations are kept with the database. A newer release keeps the translations of the foods whose source id and name did not change, so only new and renamed foods cost anything.
- The translations show in every list and view of the users of that language, and the original name still finds the food too. The branded databases (USDA Branded, Open Food Facts) are
  not translated: they have millions of product names.

A database costs cents to a few dollars. In a test, 10,000 names into Slovak with a small hosted model cost about 40 cents and took about five minutes. The translations read well, though
a few are too literal, which is why the original name stays searchable.

## Exercise activities

The card **Exercise activities** is for the *Compendium of Physical Activities (2024)*: over 1,100 activities with their energy as MET values, free to use. It is what the
diary's **Log exercise** picks activities from, and what its calories are computed from (together with your weight of the day). Without it, logging exercise says *There are no
exercise activities yet: an administrator imports the Compendium in Admin → Food databases.*

Press **Download** to go to the Compendium's page, download its PDF, and **Upload file** it as it is: it is small and is imported at once (*Imported 1,111 activities.*). The names of the activities can be
translated like those of a database, with **Translate names**.
