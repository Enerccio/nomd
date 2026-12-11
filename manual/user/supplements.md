---
label: Supplements
icon: beaker
order: 780
---

# Supplements

Supplements are tracked in two steps. A single **supplement** is a food with its values per unit (a tablet, a capsule, a
scoop). A **stack** is the supplements you take together, each with its dose, on the days and at the time you take them. The
diary then shows what is planned for a day, you tick it, and it is logged, and the minerals and vitamins it holds count
with your food against your [targets](settings.md#nutrient-targets).

## A single supplement

Make one in **Custom foods**: press **New supplement**, or open an existing one. It is a custom food (see
[Custom foods](foods/custom-foods.md#a-foods-view)) with these differences:

- there is a field **Unit**, where you write what one is called: *tablet*, *capsule*, *scoop*, and beside it **Weight of
  one unit**, what one weighs in grams: the package's net weight divided by how many it holds (336 g of 240 capsules is
  1.4 g). It is optional; with it, the diary shows what a dose weighs;
- its **portions** are counts of units: a **Units** column says how many one is (*1 serving* = 2 capsules, *1 package* =
  240), and their grams follow from the weight of one unit. Logging *1 serving* logs 2 capsules. A portion with grams and
  no units counts as one unit of that weight;
- the values are **per unit**, not per 100 g: the label says *per tablet*, and the fields where you enter the label's values are
  *per tablet* too. Write what the package says for one;
- in the list its energy is that of one unit, for example *6 / capsule*.

![A supplement: values per unit](../images/supplements-food.png)

In **Custom foods** the choice **Supplement** next to **Filter** shows the supplements only, and **Food** the rest.

Vitamins, minerals and the other nutrients that a supplement has go into the fold **Other nutrients**, where there are fields for
all of them. Fill in every one the package lists: it is what makes the totals of the day right, and what the
[upper limits](#upper-limits) are checked against. A nutrient the list lacks (hyaluronic acid, say) you add yourself in
[My nutrients](settings.md#my-nutrients); its field then comes last in the fold.

When you change a supplement's values, the days it was already logged on count the new values, as with a food: correct a
wrongly entered supplement and the past days are corrected too. Changing a stack in the Supplements tab (another
supplement, another dose) leaves the days already logged as they were. When the product itself changes (a new formula),
make it a new supplement, so the days logged with the old one keep its values.

## The Supplements tab

The tab **Supplements** lists your stacks with their **Name**, **Days** and **Time**; *No stacks yet.* says there are none. A
click on a row opens the stack in an editor beside the list; **New stack** starts an empty one.

![The Supplements tab with a stack open](../images/supplements-stack-editor.png)

| Field | Meaning |
|---|---|
| **Name** | what you call the stack (*Morning*, *Evening*, *Training days*). A stack needs a name |
| **Time** | when you take it. The entries it logs get this time. Leave it empty for no time |
| **Days** | tick the days of the week it is for. Leave them all unticked for **Every day**, the helper text says so |
| **From**, **To** | the first and the last day the stack is active. Both are optional: use them for a course of six weeks |
| **Log by itself** | have the stack logged without you ticking it, see [below](#in-the-diary) |

Under the fields is the table of the stack's items, with **Food**, **Amount** and a unit, and a bin to remove an item. Add one with
the field **Add**: type to search all your foods, supplements and recipes and the database foods, and pick. It is added as one unit of
a supplement, as one portion of what a food is offered in, else 100 g. Then change the amount (it takes halves: *0.5*) and pick
the unit: the supplement's own unit, grams, or one of its portions. An item with the amount 0 is dropped when you save.

**Save** writes the stack (*Stack saved.*). **Delete** removes it after asking *Delete the stack Morning? The entries it logged stay
in the diary.*; a deleted stack goes to the [trash](trash.md).

## In the diary

The **Supplements** group of the [diary](diary/index.md), after **Other**, has a row for each stack that is planned that day (and each
one you took although it was not planned). It shows the stack's name, a check box (its tooltip is **Taken**), and *not taken* while nothing of it is logged.
The entries of the stack stand under its row.

- **Ticking the box** logs all the items of the stack, at the stack's time.
- **Unticking it** sends those entries to the trash and records that you skipped the stack that day.
- A stack with **Log by itself** is logged when you open its day in the diary, or when the dashboard shows today. Never for a day
  ahead of today, never on a finished day, and a stack without a **From** day not for days before you made the stack. If you
  untick it, or delete its entries, it is not logged again that day.
- The entries of a stack cannot be moved to another group by dragging.

On a [finished day](diary/index.md) nothing changes until you open it again.

In the [iPhone app](phone/ios.md#more) the stacks are under **More → Supplements**, and the diary lists them as switches that
you flip.

## Upper limits

[Settings → Nutrient targets](settings.md#nutrient-targets) has a **Minimum**, a **Maximum** and an **Upper limit** for every nutrient. The upper
limit is the tolerable upper intake level, and the diary warns when **food and supplements together** pass it: *Above the upper limit:
Vitamin A*, with the amounts. They are the usual ones that supplements push over once they count with the food: vitamins A, D and B6, zinc,
iron, iodine and selenium. nomd does not fill the limits in for you: look them up for your age and sex, and enter them.
