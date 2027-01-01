---
label: Custom foods
icon: pencil
order: 290
---

# Custom foods

**Custom foods** holds the foods and supplements you made yourself: the cereal from the shop round the corner, your
protein powder, a dish from a restaurant. They are yours alone. Foods you duplicated from the
[Food database](food-database.md) are here too.

## The list

![The Custom foods list](../../images/foods-custom-list.png)

Above the list:

| Control | What it does |
|---|---|
| **Filter** | narrows the list to the foods whose name or brand has the words you type |
| **All kinds** | a choice: **All kinds**, **Food** or **Supplement** |
| **Advanced search** | the magnifying glass with a plus: a search by words (the note too), type, category, days made, a macronutrient's amount and notes, see [Searching your foods](index.md#searching-your-foods) |
| **Find with AI** | describe the food you are looking for and the language model finds it, see [Searching your foods](index.md#searching-your-foods) |
| **New food** | starts an empty food |
| **New supplement** | starts an empty supplement, whose values are per unit (a tablet, a capsule), see [Supplements](../supplements.md) |
| **Foods from photos** | makes foods from photos of packages and labels, see [below](#foods-from-photos) |

The columns are **Name**, **Brand**, **Category**, **kcal / 100 g** (for a supplement the energy of one unit, such as *12 /
capsule*), **Created** and **Last Modified**. Click a column's header to sort by it, again to reverse it, a
third time for no sort; names sort by the rules of your language, so *Č* comes with *C*. Each table (Custom foods, Recipes, Food
database) keeps the sort you left it in, also the next time you log in. A click on a row opens the food.

## A food's view

A food opens in place of the list. At the top are the arrow **Back**, the food's name, **Duplicate** (a copy named *name
[copy]*, opened at once), **Save**, which is dimmed until you change something, and [Merge into… and Delete](#merging-and-deleting).

![A custom food open: portions, rings and label](../../images/foods-custom-food.png)

### Name, brand, category

Three fields: **Name**, **Brand** and **Category**. The category and the brand are lists of the ones you used before, and you
can type a new one. The category is what the diary's *Energy by food category* ring groups by. A supplement has a fourth
field, **Unit**: what one is called (*tablet*, *capsule*, *scoop*).

**Add photos** adds pictures of the food from files (JPEG, PNG, GIF or WebP images; they are made smaller), or a picture pasted with
Ctrl+V (Cmd+V) on the page: the package, its nutrition label, the list of ingredients. The first is the food's photo, shown in lists
and in the diary; all of them are in the strip under it, and a click shows them large. The cross on one takes it off. The photos
are kept when you save. The [language models](../language-models.md) can look at all of a food's photos when they need to, such
as the list of ingredients when they look for [vitamins and minerals from similar foods](../diary/index.md#vitamins-and-minerals-from-similar-foods).

### Barcode

Type the barcode into **Barcode**: digits only. Several codes are separated by a space. Each code is drawn under the field: EAN-13,
UPC-A and EAN-8 as bars, any other code as text. The barcode is what the barcode scanner of the
[iPhone app](../phone/ios.md) finds the food by.

### Portions

**Portions** is a small table of the ways you measure the food: **Name** and **Grams**, for example *1 cup* and *80 g*, *1
slice* and *30 g*. The **+** above it adds a portion, you type its name and weight in the row, and the bin at the end of a row
removes it.

Clicking a row **selects** the portion. The selected portion is what "per portion" means in the rest of the view: the label, the
rings and the entry fields show their numbers for it, instead of for 100 g.

**Default portion** is what the diary and the recipes offer first for this food: **Default** (the unit you chose in
[Settings → General](../settings.md#general), grams or the first portion), **Grams**, or one of the portions. Set it for a food you
always eat the same way, such as *1 egg*.

### The rings

Two rings sum the food up for the selected portion (or for 100 g):

- the **macronutrient ring** shows how the energy splits between carbohydrates, fat, protein and alcohol, with the weight
  of the portion in the hole;
- the **daily limit ring** shows how much of your daily calorie limit the portion is, with its calories in the hole. It says *no
  daily limit* while [Settings](../settings.md#body-and-daily-energy) has no limit for you.

### The nutrition label

**Nutrition label** picks the template the food is drawn and entered by: **Europe**, **USA** or a label of your own, see
[Nutrition labels](../settings.md#nutrition-labels). The choice is remembered.

Two choices above the label say what it is **per**: *per 100 g* (for a supplement *per tablet*, or whatever the unit is) or *per*
the selected portion with its weight in grams (*per 1 cup (80 g)*). The label is only a view: the values are stored per 100 g
either way.

### Entering the values

For a food of yours, next to the label are the fields **Enter values**: one for each line of the label, in the same order and
indentation. Write what the package says. **Enter** moves to the next line (on the European label from kJ to the fat),
with its value selected, so a label is typed top to bottom without the mouse.

- Choose first what the numbers on the package are **per**: **per 100 g**, or per the selected portion. It is
  remembered. European packages give per 100 g, American ones per serving: pick the portion that is the serving, with its weight
  in grams, and type the numbers as they stand. nomd converts them to per 100 g.
- On the European label, **kJ** and **kcal** are linked: type one and the other is filled in.
- **Carbohydrates.** nomd counts the total carbohydrates, fiber included, as the American label and the food databases do.
  A European label prints them *without* fiber, with fiber on its own line. So on the European label the carbohydrates
  are shown and typed as the package prints them, and nomd stores them with the fiber added. If the package has no
  fiber, they are stored as printed and the hint *The carbohydrates are a European label's, without fiber…* stays until
  the fiber is known. Type it, or let the AI estimate it (see [Estimating missing values](../diary/index.md#estimating-missing-values)),
  and it is added to them.
- Leave a field empty when the package does not say. An empty field means *not known*, which is not the same as 0.
- The label's lines come from the template: a template without *Fiber*, say, has no field for it. **Other nutrients** (below)
  has all the rest.

### Hints

Under the label nomd warns when the numbers do not make sense. They are only hints: you can save anyway.

- *The energy (320 kcal) is well below (or above) what the macronutrients give (about 395 kcal).* A digit was probably mistyped,
  or the energy is per portion and the rest per 100 g.
- *The macronutrients weigh 112 g in 100 g.*
- *Sugars is more than Carbs*, and the like: a part of a nutrient larger than its whole.
- *The carbohydrates are a European label's, without fiber, and the fiber is unknown…*: see Carbohydrates above.

### Description for the AI

**Description for the AI** says what the food is when its name does not: `dried onion flakes` for a food named *Onion*, `the
bakery's rye bread with seeds`, `protein bar with nuts, no added sugar`. The language model is given it with the food's name
wherever the food comes up (the day it reads in the [chat and the evaluation](../diary/chat.md), reviews, the foods it looks
up, the [estimates of missing values](../diary/index.md#estimating-missing-values)) and goes by it rather than by the name.
It is yours only: another user does not see it, and each user may describe a food of a database for themselves. A copy of a
food keeps it. At most 500 characters.

### Note

**Note** is free text of yours. A food made from a label photo has a note there asking you to check it against the package.

### Other nutrients

The fold **Other nutrients (N entered)** has the nutrients the label does not show. Closed, it lists the ones with a value; open,
all the nutrients nomd knows, each with a field to fill in for a food of yours. This is where you put the vitamins and minerals
when you have them from another source, so that they count in the diary's totals and against your
[targets](../settings.md#nutrient-targets). The nutrients you added yourself in [My nutrients](../settings.md#my-nutrients)
come last.

A nutrient that can be measured in more than one unit has its unit beside the value as a small menu (the unit with an arrow):
it opens the nutrient's units, and the one you pick is how that nutrient's values are shown and typed from then on, on every
food and in the diary. Masses go between g, mg and µg; vitamin D between IU, µg and mg (40 IU are 1 µg); vitamin E also in IU
of the natural form (1 IU is 0.67 mg) or of the synthetic one (0.45 mg). Vitamin A can be typed in IU too (1 IU is 0.3 µg, the
factor of retinol, for a label that prints IU), but it is always shown in µg RAE: it counts the carotenes of plants as well,
which the IU would turn into far too little. Retinol alone keeps its IU. nomd keeps the values in the nutrient's own unit,
so switching changes only how they are shown.

## Saving

**Save** writes the food. A food without a name is refused (*The food needs a name.*).

Saving a food that is already used changes the past too, and nomd tells you before it does:

- When the values changed and the food is in diary entries, you are asked first: *This food is in N diary entries: the new
  values change those days too.* The days that are finished change as well.
- When you changed the weight of a portion, or removed it, the diary entries that were logged **in that portion** keep their
  number of portions and get the new grams (those in a removed portion keep their grams and are from then on logged in
  grams). The question says how many entries that is. Entries logged in grams stay as they are.
- Your recipes that use the food are computed again, and the recipes that use those recipes in turn.

Confirm with **Save the food?** or go back to editing. A change of only the name or the category changes nothing in the diary.
After saving you are told *Food saved.*, and how many diary entries follow the new portion weights.

## Merging and deleting

**Merge into…** is for a food you have twice, for example a supplement the assistant made again under a slightly different
name. Pick the food to keep (yours, or a database's, of the same kind: a supplement goes into a supplement) and press
**Merge**: your diary entries, the recipes and the supplement stacks with this food move to it, the barcodes it lacked are
added to it, and this one goes to the [trash](../trash.md). An entry logged in a portion the kept food does not have keeps
its grams; a supplement's entries keep the values they were logged with.

**Delete** sends the food to the [trash](../trash.md) after you confirm. The days it is logged on still count it, and your
recipes keep it as an ingredient; to move those to another food, merge it instead.

## Sharing

**Share…** at the top offers the food to another user of the server, who gets a copy of their own; see [Sharing](../sharing.md).

## Foods from photos

**Foods from photos** (in the list) makes the foods of packages you have at hand by looking at them, or of the items a
restaurant lists in a PDF. Photos need a [language model](../language-models.md) that is marked **Multimodal**.

1. Press **Add photos or PDF** and pick the photos (or paste copied pictures with Ctrl+V / Cmd+V): the front of the package, its nutrition table, the barcode. Several products can
   be on the photos. A PDF goes there too, see [Foods from a PDF](#foods-from-a-pdf).
2. Write in **Description** what helps: *the label is on the second photo*.
3. Press **Find the foods**. The model finds each product among your foods and the databases, by its name, brand or barcode,
   and makes the missing ones from the label it reads. A product it finds whose values the label shows wrong or missing (a
   database entry without protein, say) is corrected, see [Correcting a food from its label](../diary/photos.md#correcting-a-food-from-its-label).

![The Foods from photos dialog](../../images/foods-from-photos.png)

When it finds the product, it compares your photos with the food's (Open Food Facts' when the food has none of its own) and **keeps
yours when they show more** of the package, such as the list of ingredients. A database's food becomes your own version of it then.

The list **Foods created or corrected** shows what was made or changed: the food, its brand and its energy. Click one to open it. Write to the model
in the field under the photos to have it fix something (*the second one is per 100 ml*), or **Start over**.

The model reads numbers, it does not guess them. It copies the label's values per 100 g (or per the serving it reads, converted),
its energy in kcal or kJ, the barcode when its check digit fits, and the package as a portion. A food needs at least energy, fat,
carbohydrates and protein to be made (a value you state counts as printed), and the model is asked to check its reading when they
do not add up. Whatever else the label prints is read too: the kinds of fat, sugars, fiber, salt, and the vitamins and
minerals, each with the unit the label prints beside it; nomd converts it into the nutrient's own unit (a vitamin D in µg
becomes IU, a beta-carotene in mg becomes µg) and refuses a unit that does not fit the nutrient, and
[your own nutrients](../settings.md#my-nutrients) when the label prints one of them. A supplement's label (tablets, capsules) makes a supplement with its values per piece, without energy and
macronutrients, which is normal for one. A label rarely prints the vitamins and minerals of a plain food (meat, beans);
copy them from the same food measured in the databases with
[Vitamins and minerals from similar foods](../diary/index.md#vitamins-and-minerals-from-similar-foods). An ingredient that is a nutrient (glucomannan, inulin, psyllium as fiber) counts as that nutrient. The food's source is
*Label photo* and its note says to check it. A product that already exists (the same barcode, the same name, or a food of the same brand or
with a word of the name in common and the same energy, fat, carbohydrates and protein, when it has some energy) is not made
twice: the model names the food that matches. When you ask for a new food anyway, it is made. The best photo of the product becomes the food's
photo, and the model keeps the label's and the ingredients' photos with it.

The foods stay when you close the dialog. **Check them against the packages**: a reading of a label by a model is never as safe as
typing it yourself.

### Foods from a PDF

Fast-food chains and restaurants often publish one PDF with the nutrition of everything they sell. Add it with **Add photos
or PDF** like a photo, and say in **Description** which items you want (*the Big Burger and the small fries*; *all the
salads*). nomd reads the PDF's text and the model gets it as text, so any language model will do, not only a multimodal
one. A PDF that is a scan (pictures of pages, no text) is sent as pictures of its first 8 pages instead, and that needs a
multimodal model; its chip under the button says so.

The model takes an item's row as the table prints it. When the table gives values per serving, the food is made from the
serving's weight in the table, and the serving becomes a portion; an item whose table gives no weight is not made (the model
says so). A long PDF is cut off after 80,000 characters of text.

## Sending a product to Open Food Facts

**Send to Open Food Facts…** at the top of a food offers its product to [Open Food Facts](https://world.openfoodfacts.org), the free database that volunteers fill. The
button is there when an administrator has [set an account](../administration/food-databases.md#sending-products-to-open-food-facts), and the
food is your own or a product of Open Food Facts, with the barcode of a product (a shop's own code, starting with 2, is none). Products go to their
**test server**: nothing appears in the public database.

The dialog first asks what they have of the product, then shows it beside yours:

- **Language of the package**: the language the name and the photos are in.
- **Name**, **Brand**, **Package size**: filled in when they have none. An empty field is not sent; type into it to replace what they have.
- **Values per 100 g**: the ones they lack are ticked. Tick one that differs to replace theirs. Only values from the package are there: one that was
  estimated, copied from another food or imported is never sent. When their values are per serving, yours are not offered.
- **Photos**: the food's own and any you add. Each stays here until you say what it shows (**Front**, **Nutrition table**, **Ingredients**); one
  smaller than 640 × 160 pixels is left out. The place and time a phone writes into a photo are removed.

**Send** works once you confirm that it is all from the package, that the photos are yours, and that it may be public. Your notes, portions and diary
are never sent. At the end there is a link to the product's page, and the photos they did not take are named with the reason.
