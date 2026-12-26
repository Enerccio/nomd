---
label: Inventory
icon: archive
order: 775
---

# Inventory

The **Inventory** is the food you have at home: what it is, how many packages, where it lies and until when it is good. It is meant to
cost little: you count packages, not grams, you scan while you shop, and what you log in the [diary](diary/index.md) comes off by itself.
The diary never depends on it: food that is not in the inventory is logged as always, and more than there is only empties the package.
It need not be exact: log what you like, and when you see that something is gone, press **Ran out**.

The inventory is yours alone. Other users of the server do not see it.

![The Inventory](../images/inventory.png)

New to it? [From a wish to the plate](from-wish-to-plate.md) shows on one page how planning, shopping, cooking and the diary belong together.

## The tab

The food is listed **By place** or **By date** (past their date, in the next days, later, without a date). The second list picks what is
shown: **All food**, **Ending soon**, **Opened**, **Staples** or [**Used up**](#used-up); the search finds a name, a brand or a barcode. Your
[stored recipes](foods/recipes.md#storage) are in the list too, since leftovers are food at home.

A row says what there is (*2 × 200 g*, *½ package*) and its date: **Use by** (red once it is past: do not eat it), **Best before** (it may
still be fine afterwards) or **Estimated until** (nobody printed it, see [Dates](#dates)). A click opens the food,
and **Ran out** says that there is none left. Under it stands what of it is [planned](#recipes-planned-to-cook) for something: *300 g for cooking Pancakes*.

## Adding food

**Add to the inventory** adds one thing: type or scan its **Barcode**, or search it with **Pick the food**, or just give it a name. Then the
amount, the **Size of one** package, the **Place** and the date. nomd remembers the place, the size and how you count each food, so the
next time they are filled in. Without a place the food goes to [To put away](#to-put-away).

| Amount | For |
|---|---|
| **Packages** | most food: so many packages of a size, such as *3 × 125 g*. A multipack is its pieces |
| **By weight** | loose food, meat from the counter |
| **Pieces** | eggs, tablets |
| **Staple, without an amount** | salt, oil, spices, flour: only **Have it**, **Running low** or **Out**. Logging takes nothing off a staple |

While you shop, the phone apps scan one product after another: see [Shopping](phone/ios.md#shopping). Or add the [receipt](#receipts) of the whole shopping.

### A product nobody knows

A barcode is looked for among your foods, then in the server's food databases, then at Open Food Facts on the internet, unless the
[administrator](administration/food-databases.md#unknown-barcodes) turned that off. When nobody knows it, take photos of its **Front**, its **Nutrition table** and its
**Date**, any of them. The [language model](language-models.md) reads them, and **Check and confirm** shows what it read. The food is saved only when
you **Confirm**. nomd copies the values the photo shows; it never makes any up. With no nutrition table in the photos you get a food with a name
and no values.

Until then the product is in the inventory as an *Unknown product* with its photos. You can also **Pick the food** it is; nomd remembers
the barcode for the next time. Food without a known food cannot be logged.

A code that starts with **2** is the shop's own, for goods it weighs or packs. It is never asked for on the internet. nomd knows the goods again by
the code's first digits once you said what they are, and reads the weight from codes that start with 28.

## Receipts

**Receipts** turns the receipt of a shop into food at home. **Add photos or PDF** takes the photos of one receipt, a long one in parts from top to
bottom, or its PDF; **Read the receipt** sends it off. The [language model](language-models.md) reads it on the server, which takes from half a minute to a few minutes: you
can close the window, and even nomd. What was read then waits above the inventory until you **Check and confirm** it, on any of your devices.
Nothing is added before that.

![A receipt to check](../images/inventory-receipt.png)

At the top are the shop, the day, the time and the total, to correct when something was misread. When the lines do not add up to the total, nomd says so: something may be missing or misread.

Each line has the shop's own text, the food nomd takes it for, the amount and what was paid, with the line's discount already taken off. What it is comes from,
in this order:

1. **Scanned**: something you scanned or added that day.
2. **Remembered**: what you confirmed for the same text of that shop before.
3. **Proposed**: a food the language model picked among yours and those of the food databases.

A click on a line changes it: pick another food, or **No food, only a name**, the amount, the size of one package and the price. Untick a line to leave it out. A
line without a food is added under its name; you can say later what it is. An **Unreadable** line is shown with what could be read of it and is left out until you
fill it in. Deposits and what is not food are under **Left out**; tick one to add it all the same.

**Add to the inventory** puts the food into [To put away](#to-put-away), bought on the receipt's day.

### When you scanned while shopping

The receipt then completes the shopping and adds nothing twice. Each line says what it does:

| | |
|---|---|
| **Gets its price** | it was scanned as it is on the receipt. These lines are folded under **As scanned** |
| **Gets its weight and price** | loose goods whose weight was not known yet |
| **Fewer were scanned: the rest is added** | you paid for more than you scanned |
| **More were scanned than paid for** | what you scanned stays as it is; correct it if the receipt is right |
| **Will be added** | nobody scanned it |

What you scanned and the receipt does not have is listed under **Scanned, not on the receipt**; it stays. A package of clearly another size than the scanned one counts as
another product.

### The same receipt twice

nomd notices a receipt you added before, by its shop, day, time and total. It says so, and adds nothing unless you press **Add it again**.

### Prices

The price is kept with the food: its window shows what a package or 100 g cost, and [Thrown away](statistics.md#thrown-away) adds up the money. nomd never asks for a price.

### Remembered texts

The tab **Remembered texts** lists what the shops' short texts mean, as you confirmed them. Remove one when it is wrong, and the next receipt asks again.

### Photos and receipts you no longer need

The photos stay with the receipt until you **Remove the photos** or delete it. A deleted receipt goes to the [trash](trash.md); the food it brought stays.

## To put away

What you buy waits in **To put away** until you sort it. It counts as food at home at once. Several shopping trips add up here.

For each food pick the **Place** (where it was the last time is filled in), type the date if it has one, and press **Put away**. What belongs in the
fridge or the freezer comes first. With several packages of one food you can put away only some of them, with their own date: they become a
row of their own. **Put away all with a place** does the rest at once.

**Read dates from photos** spares the typing: photograph the packages, several in one photo if you like, and the language model says which food each
one is and what its date is. The dates are filled in for you to check; nothing is put away by itself.

Putting food into a freezer asks whether **I am freezing it**. Then the printed date no longer counts.

## One food

A click on a food opens it:

| Button | What it does |
|---|---|
| **Open a package** | marks a package as opened. It becomes a row of its own, because it keeps for fewer days once open; **Days it keeps once opened** sets how many |
| **Take some** | takes food off without logging it: given away, eaten by a guest |
| **Ran out** | the food is gone: empties it, see [Used up](#used-up) |
| **How much is left** | corrects the amount |
| **Move** | puts all or some of it to another place |
| **Throw away** | throws away all or some; it counts in the [statistics](statistics.md#thrown-away) |
| **Delete** | for what was added by mistake; it goes to the [trash](trash.md) |

**What happened to it** lists every change: added, eaten, opened, moved, corrected, ran out, thrown away.

### Dates

Vegetables, bread or meat from the counter often have no date. **Estimate with AI** asks the language model how long the food keeps where it is; tell it
what matters (*cut in half*, *bought at the market yesterday*). Its answer is marked **Estimated until** and is a guess, not a promise. nomd remembers the
estimate for that food and kind of place.

## Eating

When you log a food that is at home, [Add food](diary/index.md#adding-a-food) shows **At home** with what there is, and offers **½ package**, **1 package** and
**the rest** as amounts. Logging takes it off the inventory: the opened package first, then what ends soonest. Untick **Take from the
inventory** when you ate it somewhere else.

- The entry carries a small mark; its window says what it took and from where, and unticking **Take from the inventory** puts it back.
- Change the amount, delete the entry or restore it, and the inventory follows.
- [Planned food](diary/index.md#planned-food) takes nothing until it is eaten.
- An entry on an earlier day takes only food you had bought by that day.
- A recipe takes nothing when you eat it. Its ingredients come off when you [cook](#cooking) it.
- Food is matched exactly. Raw rice at home is not touched by *cooked rice* from a food database.

When logging takes the last of a food, nomd says so in passing (*Rolled oats: that was the last one.*). There is nothing to answer.

## What should I eat?

**What should I eat?** here and in the [diary](diary/index.md) asks your [language model](language-models.md) for a meal from what is at home. Say what you are after if
you like (*something warm, 10 minutes*) and press **Suggest**. The model sees the food at home, what is left of the day's budget and
macronutrients, the nutrients that ran low last week, what you planned and what you usually eat. Leftovers and what ends soonest come first.

![Suggestions from the food at home](../images/inventory-eat.png)

A suggestion names the foods with their amounts and dates. Its calories and macronutrients are computed from the foods, not by the
model, and it says how much of the day's budget is left after it. Pick the meal, then **Plan it** puts it into the diary as
[planned](diary/index.md#planned-food) and **Eaten** as eaten, which takes it off the inventory. **Something else** asks for other suggestions.

- Food past its **Use by** is never suggested. Food past its **Best before** may be, and is marked.
- On a day that is full, the model says so and suggests something small, or nothing.
- With an empty inventory nomd says that there is nothing to suggest from, and no model is asked.

## What can I cook?

**What can I cook?** compares your [recipes](foods/recipes.md) with the food at home and lists those you have something for, the best first: how many
ingredients are at home, what is **Missing**, of what there is **Not enough**, and the food in it that ends soon. This is computed and needs no model.
Food reserved for something else counts as at home, and the recipe says what it is **Planned for**. A click opens the recipe.

![Recipes against the food at home](../images/inventory-cook.png)

**Let the model pick** chooses the ones worth cooking now, for your wish if you wrote one, and says what could stand in for something missing:

- *replace it with*: another food you have, or doing without it;
- *perhaps your ...*: food at home that the model takes for the ingredient, such as a shop's own brand. That is its guess, marked as one. **Remember it** when
  it is right, and from then on the food [stands for](#what-stands-for-what) the ingredient.

An ingredient counts as being at home when it is the same food as in the inventory, or when you said that another one stands for it. Food you added
under a name alone matches nothing, so nomd asks about one with a fitting name: *Is it your "Olive oil"?* A click makes it that food. Water is not counted.

## Cooking

The page of each of your recipes has a section **At home**: for as much of it as you say (**the whole recipe**, **½**, **2**, or a number of its portions) it shows
of each ingredient whether it is **At home**, **Missing**, or how much of it there is.

![What a recipe needs, and what is at home](../images/recipe-at-home.png)

When an ingredient is missing but you do have it, under a name alone or as another food, press **It is at home** and pick it. nomd remembers it.

**Cooked** says that you made the recipe, and takes the food off. First it shows what it takes, ingredient by ingredient and package by package: the opened one first, then
what ends soonest.

![Cooked: what is taken off the inventory](../images/recipe-cooked.png)

- Change any amount, or empty it to take nothing. What there is too little of never stands in the way.
- **Something else at home** takes another food for the ingredient. Tick **Remember** if it should always stand for it.
- A [staple](#adding-food) takes nothing.
- Food past its **Use by** is not taken, unless you type an amount for it.
- A recipe used in this one is taken from its [storage](foods/recipes.md#storage) when some is stored, else its ingredients are taken.
- **Store what is cooked** puts the dish into the recipe's [storage](foods/recipes.md#storage), on top of what is still there. The next time it is ticked as you left it.

The last cookings are listed in the section, each with **Undo**: the food is back in the inventory as it was, and what was stored is taken out again.
Eating the dish later takes from the storage, never from the ingredients a second time. You can cook a recipe as often as you like.

### What stands for what

**Receipts** has a tab **What stands for what** with the foods you said stand for another one, such as a shop's brand for the *Butter* of a recipe. **Forget** removes one.
It is used by **Cooked**, by [What can I cook?](#what-can-i-cook) and by the language model.

## Cooking planner

**Cooking planner** is a conversation that ends in a dish you confirm. Name a dish (*Salisbury steaks*), a wish (*something Mexican for four*) or what is to be used up. It is in the Inventory, on the
[shopping list](#shopping-list) and among your [recipes](foods/recipes.md), and needs a [language model](language-models.md).

![Questions to tap](../images/planner-questions.png)

- **It asks little**: tap an answer, or write your own. It does not ask what your inventory already says.
- **The recipe is a real one**: one of yours, or one it finds on the web, with a link to its page. Without the [web search](administration/index.md#web-search) it knows your own recipes and one you paste. It writes a recipe itself only when you ask it to, and
  the recipe then says so.
- **For the shops of your country**: what they do not have is replaced, and the card says by what and what that changes. Tell it when you want the original. It uses the **Country of residence** of your [Settings](settings.md) and asks for it when there is none.

![A dish to confirm](../images/planner-dish.png)

The card shows the dish with its **Portions** and **Day**, both yours to change, the nutrients of a portion against that day's budget, what is **At home** and what is **To buy**. What other plans reserve does not count as at home. **Steps** opens the steps. The numbers
come from the foods, never from the model or the page; ingredients without nutrient values are named.

**Confirm** does everything at once: it saves the recipe with its steps and the address of its page, [plans it](#recipes-planned-to-cook), and puts what is missing on the shopping list. Untick **Plan to cook** or **What is missing goes on the shopping list** to leave that out.
Nothing is saved before. **Discard** takes the card away.

You can plan several dishes in one conversation and go on with it later: the clock lists the earlier ones. The answer goes on when you close the window. **Stop** ends it, and **Ask again** asks once more.

## Recipes planned to cook

**Plan to cook** on a recipe's page, or on the [shopping list](#shopping-list), says that you mean to make so much of it on a **Day**, or **some day**.

![Planning to cook a recipe](../images/plan-cooking.png)

- **It counts nothing in the diary.** Planning to cook is about the food at home and the shopping; what you will eat of the dish is
  [planned](diary/index.md#planned-food) or logged in the diary as any food. So nothing is counted twice.
- **It reserves the food it needs.** The food says so in the inventory, and other plans, [What can I cook?](#what-can-i-cook) and [What should I eat?](#what-should-i-eat)
  know what is spoken for. A plan takes what an earlier one leaves. A planned diary entry reserves its food too.
- **Nothing is locked.** You can eat or cook what is reserved; the plan then lacks it.
- **What is missing goes on the [shopping list](#shopping-list)**, unless you untick it.

Your plans stand on the recipe's page, on the shopping list and in the [diary](diary/index.md#recipes-to-cook) on their day.

![A recipe with a plan](../images/recipe-planned.png)

| | |
|---|---|
| **Cooked** | the recipe was made as planned: takes the food off at once and stores the dish as you did the last time. **Undo** on the recipe's page takes it back and the plan stands again |
| **Change** | another amount or another day |
| **Cancel the plan** | what it reserved is free, and what it put on the shopping list goes from it |

To correct what is taken, use **Cooked** under the ingredients instead: it shows the [preview](#cooking) and fulfils the plan of that day. A plan whose day has passed reserves nothing and
puts nothing on the list until you move it to another day.

## Shopping list

**Shopping list** has what is **To buy**, what is **In the basket**, what ran out, and the recipes planned to cook.

![The shopping list](../images/shopping-list.png)

- **You add** a food or words in the field at the top: *Rice*, *candles*. A click on a row changes its amount. Mark what is **Not food**: ticking it puts nothing into the inventory.
- **Planned recipes add** what they lack, added up over all of them, in whole packages when nomd knows the size of the package, with the recipes named. When you change or cancel a plan,
  its rows follow. A row you changed is yours and stays as you left it; what you removed does not come back for the same plan.
- **Ran out or runs low** offers the foods you used up and the staples that run low. **Add** takes one over; nothing gets on the list from there by itself.

When you typed *rice* yourself, a plan that needs rice adds only what your row does not cover.

**Copy** gives the list as text, **Print** as a page with boxes to tick.

### Ticking

In the shop the [phone](phone/ios.md#the-shopping-list) shows the list while you scan:

- **Scanning** a product ticks its row when it is the same food, or one that [stands for](#what-stands-for-what) it.
- **A tick by hand** puts loose goods into the basket, as they stand on the list.
- **It is this one in the basket** says that another brand you scanned is what the row meant, and can remember it.
- **Unticking** takes loose goods out of the basket again; what was scanned stays in it.

**Shopping done**, on the list as well as in the shopping mode, puts what is in the basket into [To put away](#to-put-away) and takes the ticked rows off the list. The rest stays for the next time. When you drop the trip, everything is
to be bought again. A [receipt](#receipts) you confirm without having scanned takes what it has off the list too.

## Telling the assistant

The [Diary assistant](diary/chat.md) and the [recipe assistant](foods/recipes.md#the-recipe-assistant) know the inventory too. Ask *what ends this week?*, or tell them what
happened: *I threw the yogurt away and put the bread into the freezer*, or *I cooked a double batch of the pancakes*. They also put things on the [shopping list](#shopping-list) and [plan a recipe](#recipes-planned-to-cook): *plan half a batch of the pancakes for tomorrow and put candles on the list*. They answer with **Proposed changes of the inventory**: untick what is wrong,
then **Confirm** or **Discard**. Nothing changes before you confirm.

## Used up

**Ran out** empties a food in one go, all its packages wherever they lie; a staple becomes **Out**. It is a correction, so it does not count as
[thrown away](statistics.md#thrown-away). **Undo** in the notice, or later in the food's window, brings everything back.

**Used up** in the second list shows the foods you had and have no more, each once, the latest first, whether you ate them, threw them away or they ran out.
A click opens the food; **How much is left** corrects it when some turned up after all.

## Eat soon

The [dashboard](dashboard.md) has a card **Eat soon** with the food whose date is past or near. The phone apps can remind you too, see
[Reminders](phone/ios.md#reminders).

## Places

**Places** has your places: a **Fridge**, a **Freezer** and a **Pantry** at first. Add, rename and reorder them, and say of each whether it is a fridge, a freezer or at room
temperature: estimates and reminders use it. When you remove a place, what is there goes back to **To put away**.

## Inventory settings

The cogwheel opens them:

- **Warn so many days ahead**: when food counts as ending soon (3 at first).
- **Read photos of unknown products by itself**: the server has photos read as they arrive. Off: you press **Read the photos** when you want it.
