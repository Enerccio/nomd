---
label: Dashboard
icon: home
order: 940
---

# Dashboard

The **Dashboard** is the first tab, and the page you land on after the login: today at a glance, with the buttons you need to log
the next thing.

![The dashboard](../images/dashboard.png)

Its title says **Today** and the date. Which day that is follows the [diary's day](diary/index.md#the-day): until 04:00 it is still
yesterday. The page is drawn again every time you open the tab, so it shows what you just did in the diary.

The dashboard has three cards, and a fourth, **Eat soon**, when food in your [inventory](inventory.md) is past its date or near it. Its
button **Inventory** opens all of it.

## Adding to today

The first card starts with four buttons. They open the same windows as the diary's, for today:

| Button | What it opens |
|---|---|
| **Add food** | the window to search a food and enter an amount, see [Adding a food](diary/index.md#adding-a-food) |
| **Add from photos** | logging from photos and descriptions, see [Logging from photos](diary/photos.md) |
| **Add a measurement** | weight, body fat, waist or body photos, see [Measurements](diary/biometrics.md) |
| **Log exercise** | an activity and its minutes, see [Exercise](diary/exercise.md) |

Under them: `Added to today, food under Other.` Food added from the dashboard goes to the group **Other** of today, because the
dashboard does not know the meal. Open the diary to drag it to the right group.

When today is [finished](diary/index.md#finishing-a-day), the buttons are off. Open the day again in the diary to add to it.

## Today's numbers

Under the buttons the card shows the diary's [information panel](diary/index.md#the-information-panel) in a shorter form:

- the tiles **Eaten**, **Burned**, **Budget** and **Left** in kcal, and **Deficit** (or **Surplus**) when exercise does not add to your budget;
- the bars of **Energy**, **Protein**, **Carbs**, **Fat** and **Fiber**, with the warnings of your limits, and the line of nutrients
  that passed their upper limit;
- the summary in words.

The evaluation by the language model and the rings of the energy by group and category are not on the dashboard: they are on the
diary page. The supplement stacks that log themselves are logged for today when the dashboard is shown, so they count in the
numbers.

## Weight

The second card draws your **Weight** as a line. The list above the graph picks the range: **Current week**, **This month** or
**All the time** (the one shown at first). The graph has a point for each day you weighed, and the line goes on between them. With
no weight in the range it says `Nothing recorded in these days.` Weights are entered as [measurements](diary/biometrics.md); the
[statistics](statistics.md) can draw any measurement over longer ranges.

## Streaks

The third card counts how consistent you have been:

| Tile | What it counts |
|---|---|
| **Days logged in a row** | the days with something logged in a row, counted up to today, or up to yesterday while today is still empty, so a morning with nothing yet does not break it |
| **Longest run** | the longest run of days logged you have ever had |
| **Days logged** | all the days with something logged |
| **Days finished** | all the days you [finished](diary/index.md#finishing-a-day) |
| **Days finished in a row** | the days you finished in a row |

## Next

- [The diary](diary/index.md)
- [Statistics](statistics.md)
