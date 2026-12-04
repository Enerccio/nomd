---
label: Apple Health
icon: heart
order: 290
---

# Apple Health

The iPhone app can keep your body's numbers in nomd without typing them: it reads your **measurements, sleep and workouts** from Apple Health and sends them to your server, where
they show in the diary beside your food. It can also write each day's **nutrition** to Health, for other apps.

This is also how a Garmin (or any watch or scale) gets into nomd. nomd does not talk to Garmin. **Garmin Connect writes to Apple Health, and the nomd app reads
Apple Health**, so whatever a watch, a scale or another app writes there comes along. Turn on Apple Health in the Garmin Connect app first, and check in
Health that the data is there.

The sync needs the iPhone app and a phone that has Health; **More → Apple Health** is not shown on a device without it.

## Turning it on

![The Apple Health screen](../../images/ios-apple-health.png)

Open **More → Apple Health** and turn on **Sync with Apple Health**. iOS asks which kinds of data nomd may read (and write, if you turn on the writing). It also asks how far back the app may
look, the last 30 days or everything; what you allow there limits the first sync, whatever **Read from** says. The first sync runs at once.

| Setting | Meaning |
|---|---|
| **Sync with Apple Health** | the main switch |
| **Read from** | the first day read from Health. Nothing before it is synced. It starts at 30 days before you turn the sync on. Keep it **after the last day of an import** (from Cronometer, say), or the measurements of those days are there twice |
| **Write nutrition to Health** | writes each day's nutrition to Health, see [below](#what-is-written-to-health) |
| **Sync now** | runs a sync at once. While it runs the button waits |

Under them the screen shows the time of the **Last sync** and what it did (*4 measurements and 1 workouts changed*), and in red the error of a sync that failed.

## What is read from Health

| From Health | In nomd |
|---|---|
| weight, body fat, height, waist, blood pressure | measurements, as they were taken, each at its time |
| resting heart rate; the day's lowest, average and highest heart rate; heart rate variability; blood oxygen (average and lowest); respiration | one value per day for each, in the day's measurements |
| sleep | the hours **asleep** for each night, counted on the morning's day. The stretches of one source are merged, and when several sources saw the same night (a watch and the phone) the one that saw the most is taken, so they are not added up |
| workouts | **exercise** entries named for the kind of workout (*Running*, *Strength training*...) with their active energy as the calories |

The measurements appear in the **Biometrics** group of the day in the web's [diary](../diary/index.md) (**Measurements** in the app) and the workouts under **Exercise**.

## When it syncs

- when you **open the app**,
- when **Health has new data**: iOS wakes nomd about once an hour for it,
- when you press **Sync now**.

The first two wait at least ten minutes after the last sync.

A sync does not send only what is new. It sends **everything in a window**: from a week before the last sync (never before **Read from**) to the end of today. The server then makes its rows
from Health in that window the same as Health has them: it adds new ones, changes the ones that changed and **removes the ones that are gone from Health**. So late data (a watch that synced three days later) arrives,
and a measurement you delete in Health goes away from nomd too, for a week after it.

- Measurements you typed in nomd and ones you imported (from Cronometer, say) are never touched: only rows that came from Health are changed.
- The workouts of a **finished day** are left as they are.
- When Health does not answer a query the whole sync stops, so nothing is removed because Health did not answer.

## What is written to Health

With **Write nutrition to Health** on, each sync also writes the totals of each day of the **last two weeks** to Health: the dietary energy, the macronutrients, the fats (saturated, mono- and polyunsaturated),
cholesterol, sodium, potassium, caffeine and the vitamins and minerals that Health has a place for. Water is not written: in nomd it is part of the food.

It is one sample per day and nutrient, with an identifier, so a newer sync **replaces** the day's earlier one, and a nutrient the day no longer has is removed from Health. Other apps read them
from there. Whether Garmin Connect uses nutrition from Apple Health for its calorie balance is for Garmin to decide: check its settings.

## Your privacy

The data goes from Health to **your server** and nowhere else. Turning the sync off stops it, and Health keeps what it had. The data that is already in nomd stays until you delete it. You can take
nomd's access away at any time in the Health app (your picture at the top right, then **Apps → nomd**).

## If nothing comes

- Health has no data of the kind, or **Read from** is after it.
- iOS does not let nomd read it: check the Health app (your picture at the top right, then **Apps → nomd**).
- You are not logged in to the server: the sync only runs while you are.
- Press **Sync now**; an error is shown in red and tells why.
