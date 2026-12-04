---
label: Statistics
icon: graph
order: 930
---

# Statistics

The **Statistics** tab draws your diary over time. It has three graphs, each in its own box with its own range, so you can look at
a month of energy beside a year of weight. They are drawn when you open the tab, so a change you made in the diary shows after you
switch back to it.

## The ranges

Every graph has a list **Range**:

| Range | The days it shows |
|---|---|
| **All the time** | from the first day with food or a measurement to today (the choice at first) |
| **Current week** | Monday to today |
| **Last week** | the week before, Monday to Sunday |
| **This month** | the first of the month to today |
| **Last month** | the whole previous month |
| **Last two months** | the first of last month to today |
| **Custom** | the days you pick in **From** and **To**. They start as the range you had before you chose Custom |

A range never reaches past today. Hover a graph to see the values of the day under the pointer, all series at once; click a name
in the legend under the graph to hide or show that series.

A graph with nothing to draw in its range says `Nothing recorded in these days.`

![The energy consumed, by macronutrient, over two months](../images/statistics-energy.png)

## Energy consumed (kcal)

The energy of each day as **stacked areas**, one colour for each source of it: **Protein** at the bottom, then **Carbs**, **Fat**
and **Alcohol** (when you logged any). The energy is counted from the grams, at 4, 4, 9 and 7 kcal per gram. A day with nothing logged
is a gap in the graph, not a day of zero: nothing is drawn for it.

The total height of the stack is the energy you ate that day, so you can see the days over or under your usual, and how the
share of protein, carbohydrates and fat shifts.

## Biometrics

One measurement over time. The list above the graph picks it: **Weight** at first, and any measurement you have:
**Body fat**, **Waist**, **Sleep**, **Resting heart rate**... [Measurements](diary/biometrics.md) explains where they come from.
The graph has the last value of each day, and the line goes on over the days without one, so a weight you take twice a week is a
smooth line.

## General graph

Whatever you pick. **Plotted** is a list of series; open it and tick as many as you like. At first it has **Energy eaten** and
**Weight**. The series you can plot:

- **Energy eaten**, **Energy net** (eaten minus what exercise burned) and **Burned**, in kcal;
- every **measurement** you have;
- **every nutrient** of the catalog: calories aside, all the vitamins, minerals, fats, amino acids and the rest, each as the day's
  total in its own unit.

![The general graph: energy eaten and weight, with two axes](../images/statistics-general.png)

Each series keeps the colour of its place in the list, so it does not change colour when you add another. Series with the **same
unit share an axis**; a second unit gets a second axis (the first on the left, the next on the right, with the unit as the axis's
title). That breaks the rule that a good graph has one axis, on purpose: the graph is for spotting what moves with what, such as
energy and weight, and not for reading values across. Measurements are drawn as lines that go on between the days you measured,
and the energy and the nutrients have gaps on the days with nothing logged.

Try: your **Energy eaten** and **Weight** over **All the time** to see whether your weight follows what you eat, or a nutrient
you watch (**Sodium**, **Magnesium**) over **Last two months**.

!!!info Only what is in the diary
The graphs are the sums of your diary entries (the nutrients of each food times the amount) and your measurements. A day you did
not log has no data, whether you ate or not; the statistics do not tell the two apart, so [finishing a day](diary/index.md#finishing-a-day)
is how you mark the days you did log fully. The graphs count finished and unfinished days alike.
!!!
