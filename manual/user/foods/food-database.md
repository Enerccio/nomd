---
label: Food database
icon: database
order: 300
---

# Food database

The **Food database** section is a search of the shared foods: the national tables, USDA and Open Food Facts that the
administrator of your server imported. All users of the server see the same foods, and nobody can change them here. To
correct one for yourself, use [Edit for me](#edit-for-me); to make a new food from one, [Duplicate](#duplicate).

If the section stays empty whatever you type, no database has been imported yet: ask the administrator, who does it in
[Admin → Food databases](../administration/food-databases.md).

## Searching

The list starts empty, with the hint *Type a name to search the shared food databases.* Type in **Filter**: the list shows
the best matches of all the databases at once, at most 200.

![Searching the food database](../../images/foods-database-search.png)

| Column | What it shows |
|---|---|
| (the first one) | a small photo of the product, when Open Food Facts has one |
| **Name** | the food's name. In the language of your interface when the administrator translated the names (see below), else as the database has it |
| **Source** | which database the food is from, by its short name (`usda-sr-legacy`, `bls`, `off` for Open Food Facts...) |
| **Brand** | the brand, for packaged products |
| **Category** | the database's own category |
| **kcal / 100 g** | the energy |

The best matches come first. A click on a column's header sorts the list by it instead, and the table keeps that sort until you
change it.

Accents and case do not matter, and neither does an English plural: "pancakes" finds *Pancake mix*, "strawberries"
*Strawberry*. The search reads the name and what goes with it (brand, other names). Several words must all be found. The more precise the words, the shorter and better the list: "milk" matches tens of thousands of products, "milk
semi-skimmed 1.5" far fewer.

A typing mistake is corrected when a word finds nothing: "emma protien pancaek" shows *protein pancake mix* by Emma,
with the line *Showing results for "emma protein pancake"* above the list. A word is corrected to the closest word the
databases have (one wrong, missing, extra or swapped letter, two in a word of 8 letters or more), the one the most foods
have when several are as close. The first two letters have to be right, or only swapped; words of 3 letters or less and
words with digits are taken as typed. A word some products have only rarely (the databases have typos of their own) is
corrected too when a close word is far more common.

When no food has every word you typed, the list shows the foods with all of them but one, the most specific first: a word
the product's name does not have ("emma high protein pancake" for a mix named only *protein pancake mix* by Emma) does not
leave the list empty. When not even that finds anything, it shows the foods with any of the words, the best first.

Type a barcode (the 8 to 14 digits under the stripes) to find the product with it.

### Photos of products

A product of Open Food Facts shows the photo of its package: small in this list and in every search for a food, larger when you pick it
to log it, and on its own page. There a click shows it large, with the photo of the **nutrition table** beside it when there is one, so you can
compare the values with the package. They are the volunteers' photos (*Photos: Open Food Facts, CC BY-SA*), so some are blurred or
of an older package.

Your own version of a product and a duplicate of it show them too, until you add a photo of your own. The administrator can turn the
photos off.

### Translated names

The databases are in their own languages, mostly English. An administrator can have a language model translate the names into
the languages of the interface (see [Food databases](../administration/food-databases.md#translated-names)). Once that is
done for your language you see the translated names in every list and view, and you find a food by its translated name **and**
by its original one. The branded databases (USDA Branded, Open Food Facts) are not translated.

## A food of the database

Click a row to open the food. It is shown as every food is (see [Custom foods](custom-foods.md#a-foods-view) for each part), but
read only:

- the title, and under it where the food is from: the source, the brand and the category, separated by dots;
- the **photo** and the **barcodes**, drawn (*No barcode* when it has none);
- the **Portions** table (**Name**, **Grams**) and the **Default portion**, which you cannot change;
- two rings: the share of the energy that carbohydrates, fat and protein (and alcohol) give, and the share of your daily
  limit that the portion is;
- the **Nutrition label**, as you picked its template (Europe, USA or one of your own), per 100 g or per a portion: click a
  row of **Portions** to see the label per that portion;
- the **Description for the AI**, the one field you can change: your own description of the food for the language model
  (see [Custom foods](custom-foods.md#description-for-the-ai)), saved as soon as you leave the field. A food of a database you
  have not used yet (only seen in a search) has none until you log it or use it;
- the **Note**, and the **Other nutrients** under it: a fold that lists the nutrients the label does not show and that the
  database has a value for.

![A food of the database, read only](../../images/foods-database-food.png)

Values the database does not have are simply not there. A branded database (USDA Branded, Open Food Facts) has only what is
on the label, so such a product shows the label's nutrients and no vitamins or amino acids.

## Edit for me

A database food can be wrong or incomplete: a product of Open Food Facts often has only the label's energy and
macronutrients, no vitamins or minerals, and a portion can be missing or weigh wrong. **Edit for me** on the food's page
makes your own version of it and opens it ready to edit: add the values it lacks, correct the wrong ones, fix a portion's
weight or add a portion. Your version has the same name, and for you it takes the place of the original everywhere: the
search, the barcode scanner, the assistant, the [iPhone app](../phone/ios.md) and your stacks find it instead, and logging the
original logs it. Your diary entries of the food and the recipes that use it move to it at once, so what you change counts
on the days you already logged too (an entry in a portion whose weight you change gets the new weight). Other users still see
the original.

When you already have a version, the original's page has **My version**, which opens it. Your version's page has **Back to
the original**: your entries and recipes go back to the database's food, and the version goes to the [trash](../trash.md).

## Duplicate

**Duplicate** makes a copy of the food in your [Custom foods](custom-foods.md), named *name [copy]*, and opens it ready to
edit: a new food of its own, beside the original, for example to keep the food as it is today when a newer release of the
database would change it. The copy is yours: later releases of the database do not touch it.

## When a database food is used

Searching reads the database's own file. The first time you **use** a food, by logging it, putting it in a recipe or
duplicating it, nomd copies it into the server as a shared food, so that the diary and the recipes that point at it never wait
for the file. When the administrator uploads a newer release of the database, the copies in use are refreshed from it: the diary
entries and recipes that use them follow the corrections of the new release. A food that the new release no longer has stays as
it was.
