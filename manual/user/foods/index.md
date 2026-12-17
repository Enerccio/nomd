---
label: Foods
icon: package
order: 800
expanded: true
---

# Foods

Everything you can eat in nomd is a **food**: an egg from a database, a product you made from a label, a supplement, a
recipe you cooked. The workspace has three sections for them:

| Section | What it holds | Who changes it |
|---|---|---|
| **Recipes** | your dishes, made of other foods and weighed when cooked | you |
| **Custom foods** | the foods and supplements you made yourself, usually from a label | you |
| **Food database** | the foods the administrator imported: national tables, USDA, Open Food Facts | nobody here: it is read only |

Every food is kept **per 100 g** (a supplement **per unit**: a tablet, a capsule) with its **portions** ("1 slice = 30 g",
"1 cup = 80 g"). A portion is only a way to say how many grams you ate: the diary and recipes always count in grams
underneath.

## One dock, three sections

The three sections are one dock. In the navigation on the left they are three tabs under the **Diary**:

![Recipes and Custom foods open side by side, Food database with its + button](../../images/foods-dock.png)

- **Pick a tab** and its section fills the screen. The other two are minimized, and they keep what they show: a recipe you
  were half way through editing is still there when you come back.
- While one of the sections is on screen, the tabs of the other two have a **+** (**Open beside**). It opens that section
  next to the one you are in. This is how you edit a recipe with **Custom foods** open next to it, to make the food it is
  missing without leaving the recipe, or look something up in the **Food database** while you fill in a label.
- A section that has others beside it has a button that minimizes it. The last one on screen has no such button, so
  something is always shown.

In a recipe, a double-click on an ingredient opens that food in the section it belongs to (a food you made in **Custom
foods**, a database food in **Food database**) when that section is open beside. If it is not, nomd says so: *Open Custom
foods beside to see the ingredient there.* If that section has a food with unsaved changes, you are told to save or
discard them first.

## The lists

Each section starts with a list. Type in **Filter** to narrow it down; clicking a row opens the food in place of the list, with
an arrow (**Back**) at the top left to return to it. What is listed and what each list offers is on the page of the
section:

- [Food database](food-database.md): searching the shared foods and reading one.
- [Custom foods](custom-foods.md): a food's whole view, entering a label, saving, supplements and foods from photos.
- [Recipes](recipes.md): ingredients, final weight, portions and the recipe assistant.

## Searching your foods

**Custom foods** and **Recipes** have two more ways to find one of your own, beside **Filter**:

- **Advanced search** (the magnifying glass with a plus) searches by every detail: **Words** that must all be in the
  name, brand, category, aliases or the note, **Type** (Custom foods: food or supplement), **Category**, **Made from** and
  **Made until** (the days the food was made), **Amount of** a macronutrient per 100 g (per unit of a supplement) with
  **At least** and **At most**, and **Has a note**. It searches back from the last day (else today), the newest first;
  **Search forward** searches from the first day onwards, the oldest first. **Sort by** shows the foods found the
  **Newest first** or by **Name**. Up to 300 are shown; a click opens one.
- **Find with AI** is a conversation with your [language model](../language-models.md): describe what you are looking
  for (*the soup I made last Christmas*, *a cake with a note from grandma*, *something with lots of protein*). It
  searches your foods by their words, notes, categories, days and values, looks into the likely ones, and lists the ones
  that answer under the conversation, saying why. When your description could mean many things, or nothing fits, it
  asks for a detail (roughly when you made it, a word of its name, what was in it); answer and it searches again.
  A click on a food opens it. It never makes up foods or values: everything it shows is from your foods.

## A food that is open

When you leave a food that has unsaved changes (by the arrow, or by opening another food), nomd asks: **Discard Changes**,
**Save and continue** or **Return to editing**.

!!!info Deleting
The web has no button that deletes a food or a recipe. You can delete them in the [iPhone app](../phone/ios.md#foods) (swipe a
row to the left), and what you delete goes to the [trash](../trash.md), from where you can restore it. A food you no longer
want can also simply stay: it only shows in its list.
!!!
