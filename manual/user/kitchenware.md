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
| **Add photos** | pictures of the piece, as many as you like: with the lid and without, say (JPEG, PNG, GIF or WebP images; they are made smaller and turned upright). The first one is the piece's photo in lists; a click on a photo shows all of them large, and the **×** on a photo takes it off when you save. Pictures help to find the piece in a list of several similar ones |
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
first one opens so that you can check it. Each piece keeps the photos that show it (with several pieces in the photos, the model
says which photos are whose; otherwise a piece keeps all of them). If nothing could be saved, the dialog says why,
for example that the model sees no weight.

## Weighing a dish in a piece

This is what the pieces are for. In a [recipe](foods/recipes.md#final-weight-and-water) pick the piece in **Container**, tick **With lid**
when the lid was on the scale (the box shows only for a piece that has a lid weight), and type the number the scale shows in **Weight on the
scale**. Under the field nomd writes the food's weight: *Food: 1,430 g (1,880 g on the scale, less the container).* That is what is
saved as the recipe's final weight.

## Stored food

Above the pieces, **Stored food** lists the recipes you [stored](foods/recipes.md#storage): the leftovers in the fridge and the freezer.
Each row has the **Name**, where it is **Kept in** (the fridge, the freezer or room temperature, and its container), the day it was
**Made on**, the **Use by** day (in red with *expired* once it is past) and what is **Left**. A click on a row opens the recipe. The
list shows only what is still stored: a recipe eaten up or thrown away leaves it.

## The weighing calculator

**Weighing calculator** (beside **New piece**) works out what the food in a piece weighs. Pick the **Container**, type what the
scale shows in **Weight on the scale**, and tick **With lid** when the lid is on it. *The food weighs 640 g* is the scale less the piece
(and its lid), never below zero. Then:

- **Log** opens [Add food](diary/index.md#adding-a-food) with that many grams, for the food you pick: a lunch box packed for
  work is logged as what is in it.
- **Set what is left of** a stored recipe: the recipe moves into the piece you weighed, with that much left. Nothing is logged;
  use it when you move leftovers from the pot into a box.

## In the iPhone app

The [iPhone app](phone/ios.md#more) has the same list under **More → Kitchenware**, with **New piece** and **From a photo** in the **+** menu. A piece
there takes several photos too (**Add photos**; the **×** on one takes it off when you save, a tap shows it large), and **From a photo**
sends all the photos you add.
It also has the **weighing calculator**, because it is used standing in the kitchen with a spoon in one hand: **More → Weighing
calculator**, and the stored recipes: **More → Stored food**.

Pick the **Pot** (or *None*), type what **The scale shows** in grams, and tick **With the lid** when it is on, if the piece has a lid weight.
**The food weighs** shows the result: the scale less the pot and the lid, never below zero. The same calculator opens from a recipe
as **Weighed in a pot**, and **Use** puts the result into the recipe's final weight. Under it, **What is left of** and **Set what is
left** do the same as in the web for a stored recipe.
