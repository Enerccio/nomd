---
label: Measurements
icon: pulse
order: 900
---

# Measurements

Weight and the other measurements of your body are in the diary, on the day they were taken. nomd calls them *biometrics*: the
**Biometrics** row at the top of the [day's table](index.md#the-table) has them. They are not only a log: your latest weight is what
the [calories of exercise](exercise.md) are computed from, and what an automatic daily calorie limit follows, see
[Settings](../settings.md); and the [dashboard](../dashboard.md) and the [statistics](../statistics.md) draw them as graphs.

## What you enter by hand

The **+** (**Add a measurement**) at the end of the **Biometrics** row opens the window **Add a measurement**. On the
[dashboard](../dashboard.md) the button **Add a measurement** does the same for today.

| Field | What to enter |
|---|---|
| **Measurement** | **Weight**, **Body photo**, **Body fat** or **Waist** |
| **Value** | the number, in the unit shown after it: kg for the weight, % for the body fat, cm for the waist. Weight in pounds cannot be entered yet |
| **Time** | when it was measured: now when the day is today, 12:00 on another day |

![Adding a weight](../../images/diary-biometric-dialog.png)

**Save** records it on the day shown. A value you leave empty is refused (the field turns red).

### Body photos

Choose **Body photo** and the value field gives way to **Add photos**: pick one or several pictures (JPEG, PNG, WebP or GIF) or paste a copied one with Ctrl+V / Cmd+V; the
window says how many are waiting (`3 × Body photo`). **Save** records **each picture as a measurement of its own**, with the time
you gave. In the table a photo is a small picture in its row; a click opens it large. Without a picture the window says
`Add a photo first.`

A photo cannot be changed: delete it and add another.

**Private** (under the photos, and in the window of a photo you open) keeps a photo out of sight: the table shows a closed eye
instead of the picture, and a click on it asks *This photo is private. Show it now?* before the photo opens. Untick it to
have the thumbnail back. The [iPhone app](../phone/ios.md) does the same.

## What comes from devices

The other measurements are not entered by hand: **Muscle mass**, **Body water**, **Height**, **Blood pressure** (systolic and
diastolic), **Heart rate** and its day's **Resting**, **Lowest**, **Average** and **Highest** values, **Heart rate variability**,
**Blood oxygen** (average and lowest), **Respiration**, **Sleep**, **Sleep score** and **Recovery**. They come from the phone app
reading [Apple Health](../phone/apple-health.md) (and so from whatever writes to it: a watch, a scale), or from an import of your
[data file](import-export.md). They show in the table like the others; **Sleep** reads `7 h 30 min`, and a value that belongs to the
whole day (the night's sleep) has no time.

## Changing and deleting

Double-click a measurement, or right-click it and choose **Edit**: the window **Edit the measurement** shows the kind (it cannot be
changed) and lets you change the value and the time. That works for the measurements from devices too, but the next sync from
Apple Health puts back what Health has for the days it covers, so correct such a value at its source.

**Delete selected** (right-click menu) deletes the selected measurements, with the entries and exercise selected with them, after a
question. They go to the [Trash](../trash.md).

A [finished day](index.md#finishing-a-day) takes no new measurements and no changes.

## Your weight and the settings

**Settings → General Settings** shows your latest weight and body fat, read only, with **Enter weight**, which records a new
weight in the same way as this window (the settings are explained in [Settings](../settings.md)). The weight the settings and
the exercise calories use is the latest one measured by the end of the day; when there is none yet, the first one after it.
