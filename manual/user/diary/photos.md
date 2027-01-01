---
label: Logging from photos
icon: device-camera
order: 870
---

# Logging from photos

Instead of searching for each food, you can show nomd your meal, or tell it what you ate, and let a language model find the foods
and propose the entries. You look at the proposal, change what is wrong, and add it to the diary. **Nothing is logged before you
say so.**

This page is about **Add from photos**. It takes photos of a meal, of its package or its nutrition label, and a description in
words, and it works with a description alone: it is also how you log from plain language on the web.

## Before you start

- A language model must be set up: see [Language models](../language-models.md). nomd asks the model of
  **Logging from photos and words** in [Settings → Language models](../settings.md#language-models), else your default one.
- For **photos** the model must take images: its entry in **Inference Providers** has to be marked **Multimodal**. Otherwise nomd
  says `The model <name> does not take images: mark it Multimodal in Inference Providers.` A description alone works with any model.
- Photos and descriptions go to that model. If it runs elsewhere, so do your photos.

## Opening it

- The **camera** button (**Add from photos**) at the end of each food group's row in the [diary table](index.md#the-table): the
  entries will go to that group at first.
- **Add from photos** on the [dashboard](../dashboard.md): the entries go to today, in **Other** at first.
- **Foods from photos** in the Custom foods section opens the same window for making foods only, see
  [below](#foods-from-photos-without-a-diary).

The buttons are off on a [finished day](index.md#finishing-a-day).

## Asking for a proposal

![The window Add from photos, with two photos and a description](../../images/diary-photo-dialog-request.png)

The window **Add from photos** starts with:

| Part | What to do |
|---|---|
| **Add photos or PDF** | pick one or several pictures: JPEG, PNG, WebP or GIF, up to 30 MB each, or a PDF (a restaurant's nutrition table: the model gets its text, see [Foods from a PDF](../foods/custom-foods.md#foods-from-a-pdf)). A picture copied to the clipboard (a screenshot, *Copy image* in a browser) can be pasted with Ctrl+V (Cmd+V) anywhere in the dialog. Each shows as a small thumbnail; remove one from the list of files. A phone photo that is stored sideways is turned upright, and a large picture is scaled down to 1568 pixels on its longest side before it is sent (more would only cost more) |
| **Description** | optional words: what and how much it was. `half a pizza margherita and a can of cola` |
| **Propose entries** | asks the model. It needs at least one photo or a description |

Photos that help: the plate, and **the package or the label** of a packaged food (its barcode and brand, its nutrition table). A
description helps most with amounts, which a photo cannot show well: `about 150 g of the rice`, `two slices`. **What you write
wins over what the model estimates by eye.**

## What the model does

The model looks at your photos and reads your description. Then, for each food:

1. It searches for it in the food databases, **your own foods and recipes first**. A packaged product it searches by brand and
   name, in other words and languages too, and by its **barcode** when one is readable in the photo.
2. When the food is a packaged product that it cannot find but whose nutrition label a photo shows, it **creates it as your own
   food** from the label (see [below](#foods-made-from-labels)).
3. When it finds the product, it compares your photos with the food's (Open Food Facts' when the food has none of its own) and **keeps
   yours when they show more** of the package, such as the list of ingredients. A database's food becomes your own version of it then.
4. It proposes the entries: a food with an amount in grams, or a number of one of the food's portions (`2 × slice`). Each proposal
   replaces the one before and is checked against the foods: an unknown food or portion is refused, and the model corrects itself.

**The numbers of an entry are the food's own for the amount: the model never gives nutrient values**, only the food and the
amount. When no food fits, the model is told to say so, and to propose a close one only when it is close, saying it is
approximate. A dish is proposed as your recipe or a database dish when one matches, or made from a nutrition table that
lists it. When nothing matches (a restaurant's dish, a menu item), the model **rebuilds it from its ingredients**: it works
out what the dish is made of from the photo, your description and the menu (a ham mini pizza: dough, tomato sauce, ham,
cheese), finds each ingredient among the foods and proposes each as an entry with grams it estimates. When you or the menu
give the dish's weight (*it weighs 130 g*), the grams add up to it. When you give its energy, from a website for example
(*246 kcal per 100 g*), the model picks the grams so the entries come close to it and says how close; the values are still
the foods'. The answer says the dish was rebuilt and lists the grams, so you can correct
them in the chat (*more cheese, less ham*) or on the proposal's rows.

!!!warning Amounts from a photo are estimates
The model says in its answer which amounts it estimated and which matches it is unsure of. Check them before you add the entries,
and write the amounts you know. A portion judged by eye from a picture is often off by a lot.
!!!

### A photo of the scale

For an exact amount, put the food on a kitchen scale and say the number: `180 g cooked rice`. A picture of the scale's display
is seen by the model like any other text in a photo, but nomd's instructions for logging do not single it out, so the number you
write is the one to rely on. Where the scale does matter most is cooking: the **recipe assistant** reads weights from photos of
the scale and of your pots, see [Recipes](../foods/recipes.md) and [Kitchenware](../kitchenware.md).

## Talking it over

When the model answers, the window shows two things.

![The proposal: the model's answer and the proposed entries](../../images/diary-photo-dialog-proposal.png)

- **The conversation**: the model's answer says what it saw, what it estimated and which matches it is unsure of. Under it a field
  lets you write back: `that was oat milk, not cow's milk`, `make the rice 150 g`, `leave out the bread`. The model changes the
  proposal, or answers your question. Your photos, the conversation and the proposal so far go with each turn.
- **Proposed entries**: a table of the **Food**, the **Amount**, the calories (**kcal**) and **Protein**, **Carbs** and **Fat** of
  each entry, with a bin to remove one, and `Total: <n> kcal` under it.

While the model works, its message says `Looking at the photos…` and what it looks up; the square button (**Stop**) cancels. After
the first answer **Propose entries** becomes **Start over**, which asks for a new proposal from your photos and description.

## Adding it to the diary

At the bottom of the window:

- **Group**: the meal group the entries go to. It starts with the group whose button you pressed; change it before you add.
- **Add to the diary** adds every entry of the proposal to the day and says `N entries added to the diary.` It is off while there
  is nothing proposed or the model is working.
- **Discard** closes the window and adds nothing.

The entries are ordinary diary entries afterwards: edit, move or delete them as any other. They are marked as logged by the model,
which only matters for the record.

## Foods made from labels

A packaged product that nomd finds neither by name nor by barcode, but whose **nutrition label** is in a photo, is created as
**your own food**, in the Custom foods section (see [Custom foods](../foods/custom-foods.md)). The rules are strict, because this
is where a model could make a number up:

- The model **transcribes** the label: it reads the numbers as printed, per 100 g or per the label's serving (nomd scales that to
  100 g), energy in kcal or kJ (converted), salt (kept as sodium). It leaves out what the label does not print. It is not allowed
  to take values from memory or to estimate them.
- Energy, fat, carbohydrates and protein are required; when fat, carbohydrates and protein do not add up to the energy, the model
  is asked to read the label again. A value you state yourself (*it has 0 kcal*) counts as printed.
- A **supplement** taken by the piece (tablets, capsules, a scoop) whose label gives amounts per dose is created as a supplement:
  its values are kept per tablet (*3000 mg per 6 tablets* is 0.5 g per tablet), and it needs no energy or macronutrients,
  though the energy and fat its label prints (an oil capsule's) are kept. The model fills in the **weight of one unit** (the
  net weight over the count: 336 g of 240 capsules is 1.4 g) and makes its portions counts of units: the serving the label
  names (*1 serving* = 2 capsules) and the package (*1 package* = 240 capsules). An
  ingredient that is itself a nutrient, with its amount printed, counts as that nutrient: glucomannan (konjac), inulin, psyllium
  or beta-glucan as fiber, a vitamin or a mineral by its elemental amount; the model says which it took as which.
- The barcode is kept only when all its digits are readable and its check digit fits. The package weight becomes the portion
  `1 package` (a supplement's package is its count of units).
- The food gets the provenance **Label photo** and a note to check it against the package. The photo that shows the product's
  front best becomes the food's photo.
- A food is **not created twice**: a known barcode, one of your foods with the same name (spaces, case and accents ignored), or
  a food of yours or of a database that shares a word of the name or the brand and has the same energy, fat, carbohydrates and
  protein stops it, and the model is told which food that is. The values count only for a food with some energy (10 kcal per
  100 g or more): foods with zero values are all alike.
- **You have the last word.** Ask for a new food although a similar one exists, or for one without energy and macronutrients,
  and the model creates it, still only with the values printed or that you gave.

## Correcting a food from its label

A product the model finds may have values that its label shows to be wrong or missing: a database entry without protein,
fiber or salt, an energy that differs. The model then corrects the food from the label (it gives every value the label prints;
nomd changes only those that differ, and a European label's carbohydrates get its fiber, as when creating):

- A food of a **database** is not changed. You get **your own version** of it, with the label's values and the database's
  others; from then on your diary and recipes use your version, as when you edit a database food yourself
  (see [Edit for me](../foods/food-database.md#edit-for-me)).
- **Your own food** is changed in place.
- A **recipe** is never corrected: its values come from its ingredients.

The model tells you what changed, value by value (*protein: none → 32 g*), and the food's note records it. The corrected food
appears in the list with the created ones.

## Renaming a food with a poor name

A food the model finds may have a name too short or vague to recognize it later: a database entry called just *BREAD* for a
particular branded loaf, a name cut off or full of codes. The model then renames it, from the package's name in a photo or from
what you wrote (it may add the brand too). As with a correction, a **database** food is not changed: you get **your own version**
of it with the new name; **your own food** is renamed in place; a recipe is not renamed. The food's note records the old name,
and the renamed food is listed with the created ones. A name that is fine is left as it is.

The foods created, corrected or renamed appear under **Foods created or corrected** in the window. They **stay even when you discard the entries**. Open them later
in **Custom foods** and check them against the package: a label read from a photo can still be misread.

## Foods from photos, without a diary

In the **Custom foods** section, **Foods from photos** opens the same window without a day. It is for stocking up on foods: photograph
the packages of what you bought (name, barcode, nutrition label), press **Find the foods**, and the model finds each product among
your foods and the databases, creates the missing ones from their labels, corrects found ones whose values the labels show
wrong or missing and renames found ones whose names are too poor to recognize them. Nothing is logged. **Foods created or corrected** lists them, and a
click on one opens it in the section; **Close** ends the window. It has its own prompt in **Settings → Diary → Language model**,
**Prompt of foods from photos**, see [Chat and evaluation](chat.md#your-own-prompts).

A photo without a readable label gets an answer saying what is missing (a photo of the label), and nothing is created.
