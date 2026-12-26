---
label: Statistics
icon: graph
order: 930
---

# Statistics

The **Statistics** tab has three tabs of its own. **Graphs** draws your diary over time: your [weight trend](#weight-trend) and
three graphs, each in its own box with its own range, so you can look at a month of energy beside a year of weight. They are drawn when you open the tab, so a change you
made in the diary shows after you switch back to it. **Nutrients** shows your [nutrient gaps](#nutrient-gaps) and where a
nutrient came from. **Reviews** has the language model's [reviews](#reviews) of your weeks and months.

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
| **Last three months** | the three months up to today (the weight trend's choice at first) |
| **Last year** | the year up to today |
| **Custom** | the days you pick in **From** and **To**. They start as the range you had before you chose Custom |

A range never reaches past today. Hover a graph to see the values of the day under the pointer, all series at once; click a name
in the legend under the graph to hide or show that series.

A graph with nothing to draw in its range says `Nothing recorded in these days.`

## Weight trend

Your weight changes from day to day with water, salt and the time you weigh yourself, by a kilogram or more. The **weight
trend** smooths that out: each day it moves a tenth of the way from where it was to that day's weigh-in, and it stays where it
is on the days you do not weigh yourself. A weigh-in after a gap counts for each day of the gap, so the trend follows weighing
once a week, or again after months, as well as weighing every day. The box shows:

| | |
|---|---|
| **Trend** | the trend today, and the day you last weighed yourself under it |
| **Change per week** | how fast the trend went up or down over the last four weeks, from their first weigh-in to the last. It needs at least four weigh-ins, two weeks or more apart from the first to the last; until then it says so |
| **Daily energy from the trend** | the energy you really spend a day: what you ate on the [finished days](diary/index.md#finishing-a-day) of the last four weeks, less the energy the trend's change stands for (about 7,700 kcal a kilogram), spread over the days. It needs ten finished days in the four weeks and the weigh-ins of the change per week. Under it: how many finished days it counted, which days, and what you ate on them a day |
| **Daily energy by the equation** | the daily energy of [Body and daily energy](settings.md), from your BMR equation and activity |

When the two energies differ, the one from the trend is what your body did; the equation is an estimate for an average body.
With a daily calorie limit set, a line under the boxes says how much your weight would change a week eating the limit, by the
trend's energy.

Only finished days count, because a day you did not log in full would look like a day you ate little. The days you did not
finish are taken to be like the finished ones.

The graph under the boxes has your weigh-ins as dots and the trend as a line, in the unit of your weight (kg or lb), over the
range you pick (**Last three months** at first). Under it, a table of the weeks in the range, the latest first: the week's
Monday, how many of its days are finished, what you ate a finished day, the trend at the week's end and its change from the
last week you weighed yourself (a week without a weigh-in has a dash), and the daily energy from the trend of the four weeks up
to the week's end.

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
is how you mark the days you did log fully. The graphs count finished and unfinished days alike; the weight trend's energy
counts the finished days only.
!!!

## Nutrient gaps

The **Nutrients** tab looks at the [finished days](diary/index.md) of the **Last 7 days** (or 14, or 30; pick above the
list). A nutrient whose [target](settings.md#nutrient-targets) has a minimum, and that you ate less of on average on those
days, is a **gap**. Protein, carbohydrates, fat and fiber without a target of yours count from where the diary warns below
them: their share of your daily limit, or the warnings you set in Settings → Diary. The lowest first, each shows what you ate a day on average against the minimum, with a bar. Under it are
up to five foods **you already eat** that have the most of it, from the last 90 days. Each shows your usual amount, what that
amount adds, and on how many days you ate it, for example *Oats: your usual 40 g adds 55 mg (eaten on 12 days)*. Foods you eat
often come before ones you rarely eat. The usual amount is the amount and portion of most of your entries of that food
(*2 × 1 slice*), else the middle of their weights. A food whose usual amount gives less than 2 % of the minimum is not listed.

The gaps need at least 3 finished days in the range. A finished day without any value of a nutrient counts as none of it,
so an unknown value in your foods can make a gap: open the food and fill it in.

**Where it comes from** lists, for a nutrient you pick (the first gap's at first), the foods that gave it to you over the same
days, the most first: the amount, its **Share** of all of it, and the **Days eaten**. It counts every day, finished or not,
and leaves planned entries out. It answers questions like "what gives me the most sodium".

The iPhone app has the gaps under **Statistics → Nutrient gaps**, and the [agents](agents.md) have them as the tools
`nutrient_gaps` and `nutrient_sources`.

## Thrown away

The last card of **Graphs**, **Thrown away**, lists the food of the [inventory](inventory.md) you threw away in the picked days, with its amount and all of it
**Together** in grams, and its price where a [receipt](inventory.md#receipts) gave one, a sum for each currency.

## Reviews

The **Reviews** tab asks the [language model](language-models.md) to look back at a whole period of your diary and keeps what it
writes, so you can read it again and the next review can compare with it.

**Review a period** at the top:

| Field | What it is |
|---|---|
| **Period** | **Week** (Monday to Sunday), **Month** (the calendar month) or **Days** (any range, at most 92 days) |
| **From**, **To** | the days reviewed. With **Week** or **Month**, picking any day moves both to the week or the month that holds it; at first they are the current week |
| **Anything to look at (optional)** | something you want the review to answer besides, such as *my protein* or *eating out at weekends* |

**Review** starts it. The model reads the period day by day (the calories, macronutrients, exercise, weight and water of each day,
and the averages against your targets) and looks further with its tools: a day in detail, your **usual meals** (what you eat most
often at each meal, with its usual amount), the averages of **earlier weeks or months** to see trends, your **earlier reviews**
(did you reach the goals of the last one?) and the **evaluations** of single days with your notes. By default it writes how the
calories and macronutrients went against your budget and target weight, how your weight moved, which nutrients were low or over
on most days and which foods gave them, what would make your usual meals better, what got better or worse than before, and three
concrete goals for the next period, in under 600 words.

While it works the line beside the button says `Reviewing the period…` and what the model looks up; it can take a few minutes.
**Cancel** stops it, and so does closing the page; nothing is kept then. If it fails, a message says `The review failed: ...`.

**Reviews written** lists the reviews, the latest period first, with when each was written. The one you click is shown beside
the list (the latest at first) with the model that wrote it and your question. **Delete** moves it to the [trash](trash.md).

The prompts of reviews are yours to change in **Settings → Diary** (see [Your own prompts](diary/chat.md#your-own-prompts)). The
iPhone app has the reviews too, under **Statistics → Reviews**.

