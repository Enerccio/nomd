---
label: Exercise
icon: zap
order: 890
---

# Exercise

The **Exercise** row of the [day's table](index.md#the-table) holds what you did: a walk, a swim, a run, a session at the gym.
Each entry has an activity, a duration and the energy it burned, which nomd works out for you or takes from your watch.

## Before you start: the activities

Activities come from the **2024 Adult Compendium of Physical Activities**: over 1,100 activities, each with its energy cost as a MET
value. Like the food databases it is not part of nomd: an administrator uploads its PDF once, in **Admin → Food databases**, on the
card **Exercise activities** (see [Food databases](../administration/food-databases.md)). Until then the window below says `There are
no exercise activities yet: an administrator imports the Compendium of Physical Activities in Admin → Food databases.`

An administrator can also have the names of the activities translated into a language; you then see and search them in yours.

## Logging exercise

The **+** (**Log exercise**) at the end of the **Exercise** row opens the window **Log exercise**. The dashboard's **Log exercise**
button does the same for today.

![Logging exercise](../../images/diary-exercise-dialog.png)

| Field | What to enter |
|---|---|
| **Activity** | type any word of what you did: `bicycling`, `swim`, `yoga`. The list shows the activity families, each with its heading and how many efforts it has. Pick one |
| **Effort** | how hard: the variants of the family, each with its MET value (`Bicycling, stationary, 100 watts · MET 8.8`). Picking an activity chooses its usual effort (the one called *general*, when there is one); the field is only enabled when there is more than one to choose from |
| **Duration** | the minutes, 30 at first |
| **Time** | when you started (optional); now when the day is today |
| **Calories (from a watch)** | optional, in kcal: a number from your watch or machine, used instead of the computed one |

As you type, a line under the fields shows the calories nomd computes: `≈ 215 kcal above resting (MET 5.8, 82 kg)`.

**Save** logs it. You must pick an activity (`Pick an activity first.`) and give a duration.

### How the calories are computed

The energy is the *net* energy of the activity:

> (MET − 1) × your weight in kg × hours

The MET value says how many times its resting energy your body uses during the activity; the 1 that is subtracted is the resting
part. nomd takes it off because the diary's budget already contains your resting energy for the whole day, so counting it again
for the minutes you exercised would count it twice.

The weight is your latest measured by the end of the day, or the first one after it when there is none before. Without any weight
nomd cannot compute the calories, and the window says `No weight yet: add one in Biometrics, or enter the calories.` Add a
[measurement](biometrics.md), or type the calories from a watch.

When you enter **Calories (from a watch)** that number is stored as it is and nothing is computed. When you change such an entry
later, the number you entered stays; a computed one is computed again, with the day's weight at that time.

## In the table and the totals

An exercise row shows the activity's name, `30 min`, the start time, and its calories as a **negative** number: it is energy
going out. The **Exercise** row adds them up. The day's **Burned** tile in the [information panel](index.md#the-information-panel)
is that sum.

Exercise is not counted as eaten. Whether it also raises your budget depends on your profile in **Settings → General Settings**
(see [Settings](../settings.md)):

- With **Compute TDEE** and an activity level above *Sedentary*, your daily energy is your resting energy times a factor that
  already counts your usual exercise. **Logged exercise is not added**: the activity level already counts it. It is still
  logged, and shown as what you burned.
- Without it, or with an activity level of *Sedentary* or below (next to no exercise), the exercise you log is extra on top of
  your daily energy: **logged exercise is added to the day's budget**, so you may eat it back.
- With **Exercise does not count for the calorie budget** ticked, exercise is extra burn: **it adds to the deficit, not to what you
  may eat**. The budget stays the same.

The settings page says which of the three applies to you.

## Changing and deleting

Double-click an exercise, or right-click it and choose **Edit**: the window **Edit the exercise** has the same fields. **Delete
selected** removes it, after a question, into the [Trash](../trash.md).

A [finished day](index.md#finishing-a-day) takes no changes.

## From your watch

Workouts that the phone app reads from [Apple Health](../phone/apple-health.md) (with their active energy) are logged here as
well, as exercise of the day they were done.
