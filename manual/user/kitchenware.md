---
label: Kitchenware
icon: container
order: 770
---

# Kitchenware

Food is weighed in whatever it was cooked or stored in: a pot, a pan, a baking tray, a lunch box. The scale shows the pot too.
**Kitchenware** is your inventory of those pieces with what they weigh **empty**, so that nomd can take the pot off and tell you
what the food weighs. Weigh a piece once, and every recipe you weigh in it afterwards is a subtraction away.

## The tab

![The Kitchenware tab with a piece open](../images/kitchenware-list.png)

The tab shows a list of your pieces with a small **photo**, the **Name**, the **Empty weight** and the **Lid**, in grams;
*No kitchenware yet.* is what an empty list says. A click on a row opens the piece in an editor beside the list. **New piece**
starts an empty one, **From photos** makes pieces from pictures, see [below](#from-photos).

| Field | Meaning |
|---|---|
| **Change photo** | a picture of the piece (a JPEG, PNG, GIF or WebP image; it is made smaller and turned upright). A picture helps to find the piece in a list of several similar ones |
| **Name** | what you call it: *Blue pot*, *Lunch box*. A piece needs a name |
| **Empty weight** | what it weighs empty, in grams |
| **Lid** | what the lid weighs, in grams, when it has one. Leave it empty for a piece without a lid |

**Save** writes the piece (*Saved.*). A weight cannot be negative. **Delete** removes it after asking *Delete Blue pot? Recipes keep
their weights.*: the recipes you already weighed in it keep what they weigh, and a deleted piece goes to the [trash](trash.md).

!!!info Weigh the piece empty and dry
Put the empty pot on the scale and write the number down; do the same with the lid. If you only know the weight with and without the
lid, you can give both (see [From photos](#from-photos)) and nomd works out the lid.
!!!

## From photos

**From photos** reads a piece from pictures, with a [language model](language-models.md) that is marked **Multimodal**. The
best picture is one of the empty piece on the kitchen scale, with its display in the picture.

1. Press **Add photos** and pick the photos, or paste a copied picture with Ctrl+V (Cmd+V).
2. In **Description**, write the weights when the pictures do not show them: *with the lid 1450 g, without 1120 g*. A scale's
   millilitres are taken as grams.
3. Press **Read the photos**.

![The From photos dialog](../images/kitchenware-from-photos.png)

The model saves each piece it finds, with a name and **only the weights a scale shows or that you wrote**: it never estimates
one. When it is given the weight with and without the lid, nomd computes the lid's weight. The pieces appear in the list and the
first one opens so that you can check it; the first photo is kept as the piece's photo. If nothing could be saved, the dialog says why,
for example that the model sees no weight.

## Weighing a dish in a piece

This is what the pieces are for. In a [recipe](foods/recipes.md#final-weight-and-water) pick the piece in **Container**, tick **With lid**
when the lid was on the scale (the box shows only for a piece that has a lid weight), and type the number the scale shows in **Weight on the
scale**. Under the field nomd writes the food's weight: *Food: 1,430 g (1,880 g on the scale, less the container).* That is what is
saved as the recipe's final weight.

## In the iPhone app

The [iPhone app](phone/ios.md#more) has the same list under **More → Kitchenware**, with **New piece** and **From a photo** in the **+** menu.
It also has the **weighing calculator**, because it is used standing in the kitchen with a spoon in one hand: **More → Weighing
calculator**.

Pick the **Pot** (or *None*), type what **The scale shows** in grams, and tick **With the lid** when it is on, if the piece has a lid weight.
**The food weighs** shows the result: the scale less the pot and the lid, never below zero. The same calculator opens from a recipe
as **Weighed in a pot**, and **Use** puts the result into the recipe's final weight.

!!!warning Not built yet
Batches (which piece a cooked dish is in now, and how much of it is left), logging a portion by weighing the pot before and after you take it, and the
calculator in the web workspace are planned but not in nomd yet. In the web, the pot is used only for weighing a recipe.
!!!
