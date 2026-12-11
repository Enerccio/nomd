---
label: Bloodwork
icon: pulse
order: 765
---

# Bloodwork

**Bloodwork** keeps your blood tests. There is one **report** for each blood draw, holding the results the lab gave and
the lab's reference ranges. You can see how a marker changed over the reports and which values were outside their range.

You can type a report in, or let the [language model](language-models.md) read the lab's PDF or photos of its pages.
The [iPhone app](phone/ios.md#bloodwork) does both too.

## The list

The list shows each report with these columns:

- **Blood taken**: the day the blood was taken. The newest report is at the top.
- **Lab**: the lab that did the tests.
- **Results**: how many results the report has.
- **Out of range**: how many results were outside their range, in red when there are any.

*No blood tests yet.* is what an empty list says. A click on a row opens the report in an editor beside the list.

Under the list, **Marker over time** graphs one marker across your reports: its values, and the lab's range as two grey
lines (**Range from** and **Range to**). Pick the marker above the graph; only markers with results are offered. A
marker reported in another unit by another lab is graphed in the unit of its latest result. The graph says how many
results it left out because they were in other units.

## A report

**New report** opens an empty report. A report has:

| Field | What it holds |
|---|---|
| **Blood taken** | the day the blood was taken: required |
| **Time** | the time of the draw, when you know it |
| **Lab** | the lab |
| **Note** | anything else: fasting, a cold, a new supplement |

**The lab's report** lists the files kept with the report: the lab's PDF or photos of its pages. A click opens one in
a new tab. Add more with **Add photos or PDF** (or paste a picture); they are kept when you **Save**, and until then they
say *(not saved yet)*. The × next to a file takes it off the report and moves it to the [Trash](trash.md).

Below these come the **results**, one per row. Each row has:

- **Marker**: what was measured. Pick it from nomd's list, which is grouped as blood count, white cell differential,
  electrolytes, kidneys, liver, blood sugar, lipids, thyroid, iron, vitamins and minerals, inflammation and hormones.
  You can also type a name the list does not have: it becomes [one of your own markers](#your-markers) when you save the
  report. Until then it is shown as *(new marker)*.
- **Value**: a number, with a decimal point or comma. A result that is not a plain number, such as `<0.5` or
  `negative`, is kept as written.
- **Unit**, **Range from**, **Range to**: the unit and the reference range as the lab printed them. Labs differ in both,
  so every result keeps its own.

Picking a marker fills an empty unit and range from that marker's last result, or with the marker's usual unit when it
has no result yet. A value below its range gets a red ↓, a value above it a red ↑.

**Add a result** adds a row; the × at the end of a row removes it. A row without a value is left out when you **Save**.
**Delete** moves the report to the [Trash](trash.md).

## Reading a report from files

**Read a report** opens a dialog. Add the lab's report with **Add photos or PDF**: a PDF, or photos of its pages. You can
also paste a picture. Use **Description** for anything the model should know, such as which of several reports to read.
Then press **Read the report**.

The model transcribes the report:

- the day the blood was taken (not the day the report was printed), the time and the lab;
- every test with its value, unit and range, matched to nomd's markers whatever language the report is in.

A test nomd has no marker for keeps the name the report printed, and becomes one of your own markers when you save.

The report opens in the editor **unsaved**, with the files you gave it under **The lab's report**. Check it against the lab's report, correct what needs it, and **Save**.

The model only copies what the report prints; it never fills in a value. A PDF with text works with any model with tool
calls. Photos and scanned PDFs need a **Multimodal** model.

## Your markers

**Your markers** lists the markers you added: by typing a name nomd does not know, by reading a report, or with **Add a
marker** here. You can give each one a name, a unit (the one a new result starts with) and a category. Save the
changes with **Save**.

The bin removes a marker at once, but only when no report uses it. To remove a marker that is in use, remove its results
from those reports first.
