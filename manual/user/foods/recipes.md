---
label: Recipes
icon: list-ordered
order: 280
---

# Recipes

A **recipe** in nomd is a food made of other foods, and it works **by weight**. A pot of risotto is not eaten in five equal
servings: it is eaten as 412 g today and 380 g on Thursday. So a recipe is the ingredients with their weights, plus **what
the finished dish weighs**, and the nutrients of every gram follow from those two.

## The list

**Recipes** lists your recipes with **Name**, **Brand**, **Category**, **kcal / 100 g** (of the cooked dish), **Created** and
**Last Modified**, as [Custom foods](custom-foods.md#the-list) does. **Filter** narrows the list and **New recipe** starts an
empty one. **Advanced search** and **Find with AI** find a recipe by its words and note, days made, values, or a
description, see [Searching your foods](index.md#searching-your-foods). A click on a row opens the recipe.

**Mass changes** changes many recipes at once. **Eaten up…** opens the fields of Advanced search: search, and the list
shows the recipes found with whether each is **Eaten up** (*Yes*, *No*, or *Not stored* for a recipe never stored). Check
it, then **Mark all eaten up** or **Mark all not eaten up**, and confirm. It works as the checkbox
[Eaten up](#eaten-up) on a recipe's page does.

## A recipe's view

![A recipe: ingredients, final weight and what of it is at home](../../images/recipe-editor.png)

The top is the same as a food's: **Back**, the title, **Duplicate**, **Save**, and the fields **Name**, **Brand** and **Category**,
the **Photo** and the **Barcode**. A recipe also has the button **Assistant**, see [below](#the-recipe-assistant). Under them are
the **Ingredients**, the **Final weight**, the **Portions**, and the label with the rest, as for a food, except that the
**values cannot be typed in**: they are computed from the ingredients while you edit, and shown at once.

**Duplicate** copies the whole recipe, ingredients, final weight and portions, as *name [copy]*. It is the way to start "the same
as last time": cook the copy, change what was different, weigh it, and the old recipe and the diary entries that use it stay as
they were.

**Share…** offers the recipe to another user of the server, see [Sharing](../sharing.md).

### Ingredients

The ingredients are a table, in the order you want them:

| Column | What it holds |
|---|---|
| **Name** | the ingredient. A recipe used as an ingredient has an arrow to open it into its own ingredients |
| **Amount** | a number and a unit: grams (*g*), or one of the food's portions (*1.5 × cup*) |
| **Weight** | what the amount weighs, in grams |
| **Energy** | the calories of that amount |

The three buttons at the end of a row move the ingredient up or down and remove it.

To add an ingredient, click the field **Add an ingredient** above the table and type: it searches your recipes, your custom foods and
the food databases together, and each answer says which of them it is. Picking one adds it at the end, as one portion of what the
food is offered in (its default portion, see [Custom foods](custom-foods.md#portions)), else 100 g. Change the number and the
unit in its row. Switching the unit keeps the weight: *100 g* becomes *1.25 × cup* when the cup is 80 g.

A food you need may not exist yet. Open **Custom foods** beside the recipe (the **+** on its tab, see [Foods](index.md#one-dock-three-sections)),
make the food there, and pick it here. A **double-click** on an ingredient opens it in the section beside, to look at or correct it.

An ingredient that is a recipe opens into its own ingredients, as much of each as the share you use: half of a fried cabbage shows
half of its cabbage and half of its oil. This goes down to six levels. A recipe can not contain itself, not even through another
recipe: nomd refuses it.

### Final weight and water

**Final weight** is what the finished dish weighs, in grams. While you leave it empty, the field shows the weight of the ingredients
in grey, and the line beside it says *The ingredients weigh 1,250 g.*

Cooking changes the weight: soup boils down, pasta and rice take water in. The difference between the final weight and the
ingredients is counted as **water**, never below zero, and the values are those of 100 g of the **finished** dish, the totals divided by
the final weight, never by the raw one. A recipe you did not weigh uses the raw weight.

Weighed in a pot? Pick the pot in **Container** (your [kitchenware](../kitchenware.md)); the list shows each piece's photo, and
the picked one's photo sits in the field: a click on it shows it large. The field is then called **Weight on the
scale**: type what the scale shows, and nomd takes the pot's empty weight off, and the lid's too when you tick **With lid** (it appears
for a pot with a lid weight). Under the field it says what it saved: *Food: 1,430 g (1,880 g on the scale, less the container).* The
container is only a help for this one weighing, it is not saved with the recipe.

### Deep frying

Tick **Deep fried** for a dish cooked in a fryer or a pot of oil. Pick the **Frying oil** (a food of yours or of the
databases), weigh the oil **without the fryer** before frying and after it, and type both weights: **Oil before
frying** and **Oil after frying**. The oil the food took in counts as an ingredient:

*took in = before − after + crumbs in the oil − oil lost otherwise*

- **Crumbs in the oil**: batter, breading and bits of the food left in the oil. They weigh on the oil after frying, yet
  they are not oil, so they are added back.
- **Oil lost otherwise**: oil that spattered, smoked or stayed on the basket and the paper. The food did not take it
  in, so it is taken off.

The line under the fields says *The food took in 62 g of oil (513 kcal).* That much oil is the last ingredient of the
recipe (on its page it says **Taken in deep frying**), it is part of the raw weight, and the values follow from it as
from any ingredient. Untick **Deep fried** and the oil leaves the recipe.

**Estimate with AI** asks your language model for the crumbs and the loss, which are hard to weigh. Add photos of the
oil after frying (its sediment), the skimmer and the fried food, and say what you fried and how (*battered fish, two
batches*). The model knows the recipe and the weights; it fills in both fields and says why in a line under them.
Check them before saving; you can change them like any field.

### At home

If you keep an [inventory](../inventory.md), this section says which ingredients are at home for as much of the recipe as you want to make, and **Cooked** takes them
off the inventory and can store the dish. See [Cooking](../inventory.md#cooking). **Plan to cook** plans it for a day and puts what is missing on the shopping list, see
[Recipes planned to cook](../inventory.md#recipes-planned-to-cook).

### Portions

The **Portions** table has the columns **Name**, **Share** and **Grams**. A recipe has two kinds of portion, and may have both:

- **By count**: the dish divided into so many equal parts. Type the count in **Share**, which is written *1/*: with *1/6* the
  portion is a sixth of the pot. Its weight is not typed: it follows the final weight, so a pot that came out heavier has
  heavier portions.
- **Of a fixed weight**: leave **Share** empty and type the weight in **Grams**, for a *large plate* of 300 g.

Click a row to see the label per that portion. **Default portion** works as for a food: use **Grams** for a recipe that is mostly
an ingredient of other recipes, and a portion for a dish you eat in portions.

### Eaten up

Tick **Eaten up** at the top of a saved recipe of yours when nothing of it is left. It is saved at once, and the recipe need not be
stored first. The diary's search then leaves the recipe out like an expired one, and its [storage](#storage), if it has one, is
closed. Untick it and the recipe is found again and its last storage is open again; a recipe that was never stored is just not stored.
Storing a recipe again takes the mark off.

### Storage

A saved recipe of yours has **Storage** under its ingredients: the pot of chili in the fridge, the soup in the freezer. **Store**
starts it on the day it is shown for, with all of the recipe left (its final weight, less what you logged of it before). From then
on the panel shows what is **left** and the **use by** day, and saves each field as you change it:

| Field | Meaning |
|---|---|
| **Container** | the piece of [kitchenware](../kitchenware.md) it is in, or none |
| **Kept in** | **Fridge**, **Freezer** or **Room temperature** |
| **Made on** | the day it was cooked; the days it keeps count from it |
| **Keeps for** | how many days it is good for; empty is not known. *Use by* is the made-on day plus these days |

Each time you log the recipe in the diary, what you logged comes off what is left. Past its use-by day the panel says so in red
(*Past its use-by day (Jun 30, 2026)*), the Kitchenware tab marks it *expired*, and the diary's search leaves the recipe out (see
[Adding a food](../diary/index.md#adding-a-food)).

- **Gauge with AI** asks your [language model](../language-models.md) how long it keeps. It looks at the recipe's name and
  ingredients and at where it is kept, may ask one question (was it cooled quickly, did it go into the freezer), and sets **Keeps
  for** with its reason written under the field. Tell it in the chat when you move it into the freezer, and it sets the days again.
  Its answer is guidance from food safety rules for home cooking: food that smells or looks off goes out whatever the date.
- **Weigh what is left** puts the container on the scale: type what the scale shows (tick **With lid** when the lid is on it), and
  that becomes what is left. Use it when what is left no longer matches what you logged.
- **Thrown away** ends the storage, as [Eaten up](#eaten-up) at the top of the page does. The recipe is then left out of the diary's
  search like an expired one.

You can [log it by weighing what is left](../diary/index.md#weighing-what-is-left) instead of what you took.

## Saving

**Save** (enabled once the recipe has a name or ingredients) writes it. nomd works out the weights of the ingredients, the values, and the
weights of the portions by count. Like a food, a recipe that is already in the diary changes the days it is in: you are asked
before, and the entries logged in a portion whose weight changed get the new grams. The recipes that use this one are computed
again, and the ones that use them in turn.

**Delete** at the top sends the recipe to the [trash](../trash.md) after you confirm; the days it is logged on still count it.

## The recipe assistant

**Assistant** (in the header of a recipe of yours) opens a chat beside the recipe. It does not block the page, so you see the recipe
change while you talk; drag it by its title and resize it where it suits you. It needs a [language model](../language-models.md).
Each recipe has its own conversation, and it is kept: close the page (or the app on the iPhone) and open the recipe again, and the
conversation is there to go on with. **Clear** starts it over. Saving the recipe does not end it. The photos you sent
are kept for 30 days and are shown with the conversation in the web, small, and the assistant sees them again, so you can still ask it to add one to a food. Then they go
to the [trash](../trash.md), and the conversation keeps only how many there were. Until then the **Resources** tab has them in full, also after
**Clear**. Of a PDF only the name is kept. A PDF (a restaurant's nutrition table) goes with **Add photos or PDF**: the
assistant reads its text and makes the item you name, see [Foods from a PDF](custom-foods.md#foods-from-a-pdf). What the assistant changed in the editor is not kept until you save the recipe.

![The recipe assistant beside a recipe](../../images/recipe-assistant.png)

Tell it what goes into the recipe, in words, and press **Send**, or add photos with **Add photos** (or paste a copied picture with Ctrl+V / Cmd+V): an ingredient on the scale, a
package, the pot. Photos need a model marked **Multimodal**. The model finds the foods among yours and the databases (and makes
one from a label photo when it is missing), and then puts it all into the editor: it adds, changes and removes ingredients, sets the
final weight, divides the dish into portions and renames the recipe. For example: *add 500 g of cabbage, set the final weight to 1800 g,
split it into 6 portions.* **Stop** ends an answer that takes too long.

When it finds the product, the assistant compares your photos with the food's (Open Food Facts' when the food has none of its own) and **keeps
yours when they show more** of the package, such as the list of ingredients. A database's food becomes your own version of it then.

It also takes over a **written recipe**: send a photo of a notebook page or a printed table, or paste a list of ingredients with their
weights, and say *import this recipe*. The energy written beside an ingredient helps it pick the right food (dried or fresh yeast, say),
but the values always come from the foods, not from the page. It tells you when the weights do not add up to the written total or a row
looks miscalculated. Check the weights against the page before you save, above all handwritten ones.

Weights come from the scale (when you send a photo of it), from your words or from the food's portions, never from a guess. You can
also say that the weight is in a pot of yours (or show the pot on the scale), and it takes the pot off; it does not assume a pot when
neither the photo nor you mention one, even if you have only one saved. Every change is only a change in the editor: **you** save the
recipe. Nothing is saved by the assistant except the foods it makes.

It knows your [inventory](../inventory.md) too: ask it to use up what ends soon. A change of the inventory you tell it about is
[proposed](../inventory.md#telling-the-assistant) for you to confirm. Which of your recipes you have the food for shows
[What can I cook?](../inventory.md#what-can-i-cook).

### A recipe from the web

The [cooking planner](../inventory.md#cooking-planner) finds a recipe, matches its ingredients with your foods and saves it once you confirm. The steps, what was replaced and where the recipe comes from stand in its notes, and its page links the
page it was read from.
