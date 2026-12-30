---
label: The diary
icon: book
order: 950
expanded: true
---

# The diary

The **Diary** tab is where you spend most of your time: one page per day with what you ate, your measurements, your exercise and
the day's totals against your budget.

![The diary of a day](../../images/diary-day.png)

The page has two columns. On the left, from the top:

1. the **header**: the day, the arrows to the days around it, **Today**, **Holiday**, **Cheat meal**, **Save calories** (on a finished day that may), the globe of the day's country and **Finish the day**;
2. the **table** of the day: measurements, exercise and your meal groups with what you ate;
3. the **information panel**: energy eaten, burned, the budget and what is left, bars of the energy, the macronutrients and the water, a
   summary, the language model's evaluation, and rings of where the energy came from;
4. the **nutrition label** and the other nutrients of what you selected in the table, or of the whole day;
5. **Your data**, folded away: export and import of your diary, see [Your data](import-export.md).

On the right, in view while the day scrolls: the **calendar**, **What should I eat?**
([suggestions from the food at home](../inventory.md#what-should-i-eat)) and the **Diary assistant**, a chat about your diary, see
[Chat and evaluation](chat.md).

More about the parts of the day: [Measurements](biometrics.md), [Exercise](exercise.md), [Logging from photos and
words](photos.md). [The dashboard](../dashboard.md) has buttons that add to today without opening the diary.

## The day

The header shows the date of the day, with an arrow to the previous and to the next day (**Previous day**, **Next day**) and
**Today**, which brings you back. The calendar shows the month of the day shown; a click on a day shows it. The diary stays on
the day you left it on while you are logged in: leave it on tomorrow, and a food's **Log** (on its page under Foods) goes to
tomorrow, to plan the day ahead. Left on today, it follows today when the day turns.

A day starts at 04:00: until then, nomd still calls it yesterday, so a snack at half past one at night belongs to the evening
before. Change the time with **Day starts at** in [Settings → General](../settings.md#general).

When the day starts, a diary left open on today moves on to the new day by itself; one that shows another day stays there
(**Today** then leads to the new one).

What you log elsewhere, on the iPhone, through the language model in another tab or by an agent, shows in an open diary and on
the dashboard within a second, without reloading the page.

### The calendar

The calendar has arrows to page through the months. Each day with something logged has a dot (**Logged**), each [finished
day](#finishing-a-day) another (**Finished**), and a day with a [recipe to cook](#recipes-to-cook) a third (**To cook**); today and the day shown are marked. Weeks start on the day your language's
calendar starts them.

### Searching the diary

The magnifying glass in the diary's header (**Search the diary**) opens a window that finds the food you logged on any
day. Fill in what you know, leave the rest empty, then **Search** (or **Enter** in a field):

| Field | What it does |
|---|---|
| **Food** | words that must all be in the food's name, its brand or its group of foods' name, in any order; capitals and accents do not matter (`olympos yogurt`) |
| **From**, **To** | the first and last day searched |
| **Group** | one meal group, **Other** (food of no group) or **Any** |
| **Amount of**, **At least**, **At most** | the energy or a macronutrient (protein, carbs, fat, fiber, sugars) of the entry as eaten, between the two amounts: `Protein` at least `30` finds the entries that gave 30 g of protein or more |
| **Sort by** | **Closest day** (the day closest to today first) or **Name** |
| **Search forward** | off: the search goes back in time from **To** (else today); on: forward from **From** (else today), which finds planned food ahead |

The results list each entry's day, group, food (with its brand, and *Planned* for planned food), amount, calories and
protein · carbs · fat. A search shows at most 200 entries, the first ones in the direction searched, and says so when
there are more; narrow it with the days or the words. Click an entry to show its day in the diary.

The [Diary assistant](chat.md) searches the diary the same way when you ask it when you last ate something.

## The table

The table has the columns **Name**, **Time**, **Calories** and **Protein · Carbs · Fat** (in grams), and buttons at the end of a
row. Its rows, from the top:

| Row | What it holds |
|---|---|
| **Biometrics** | the day's measurements: weight, body fat, waist, sleep, heart rate... See [Measurements](biometrics.md) |
| **Exercise** | the day's exercise, with its calories as a negative number. See [Exercise](exercise.md) |
| your groups | **Breakfast**, **Lunch**, **Dinner** and **Snacks** at first, with the entries you logged in each. A group's row shows how many entries it has, the weight of its foods (`460 g`, foods logged per unit not counted), and its calories and macronutrients |
| **Other** | always there: entries without a group, and entries of a group you later removed |
| **Supplements** | there only when a [supplement stack](../supplements.md) is planned for the day or was taken on it |

You rename, add, remove and reorder the groups in **Settings → Diary** ([Settings](../settings.md)); renaming a group keeps its
entries.

An entry shows the food's name, and under it the amount as you logged it: `126 g`, `1.5 × slice (45 g)` (a portion and its
weight), `2 tablet`. Hover for the whole name when it is cut. A food from a database is copied into nomd the first time you log
it. When the administrator later uploads a newer release of that database, the copy is refreshed, so your entries follow the
corrections of the new release.

### Adding a food

The **+** (**Add food**) at the end of a group's row adds a food to that group. The **camera** next to it, **Add from photos**,
logs from photos and descriptions instead: see [Logging from photos](photos.md).

![Adding a food: the search, the amount and the rings](../../images/diary-add-food.png)

The window **Add food** has:

- **Food**: type a name; the list shows first the foods the name is about: yours (and the database foods you have logged),
  then the five best such foods of the databases. So `egg` finds *Egg, whole, raw* before *Egg spread* or a recipe with an egg in its
  name, and `egg` does not mean *Eggplant*. Then come the rest of yours and the rest of the databases. Each shows its brand, its calories
  (kcal per 100 g, per unit of a supplement), which tell apart foods of one name without a brand, and where it comes from (a
  database's name, or **Recipe**). Among yours, a name that is what you typed comes first, then one that is about it
  (*Egg, whole*), then one that starts with it (*Egg spread*), then the rest; among matches as good, the one you used last comes
  first: logged last, or made last (a recipe of a newer date in its name comes before the older ones). The same order is in
  **Add an ingredient** of a recipe, in supplements and on the phone. Every word you type has to start a word of the name, brand or aliases of
  the food, so `sunk` finds `Šunka`, accents do not matter and a plural finds the singular (`pancakes`, `Pancake`); when no food has them all, the foods with all but one (else any)
are offered, and a mistyped word is corrected first (`chese` finds `cheese`). A barcode (8 to 14 digits) finds its product. Names are searched in your language when the administrator translated the
  database. A [stored recipe](../foods/recipes.md#storage) past its use-by day, eaten up or thrown away, is left out; tick **Show
  expired and eaten-up recipes** under the field to find it. Found that way it says *expired* (or *eaten up*) in the list. A
  recipe never stored is always offered, and one you cook again shows once you store it again.
- For a stored recipe, a line under the food says where it is and what is left: *Fridge · Blue pot · 640 g left · use by Dec 14,
  2026*, in red when it is past its use-by day. Logging it takes the amount from what is left.
- **Group**: the meal the food goes to, with **Other** last. Opened from a meal's row it is that meal; opened from a food's page
  (**Log**), the Dashboard or the weighing calculator it is **Other** until you pick one.
- **Amount** and **Unit**: grams, or one of the food's portions (`slice`, `cup`), or `tablet` for a supplement. A food is offered
  in the amount you logged it in last time (your own foods), else in its default portion, else in 100 g. Switching the unit keeps
  the weight: 100 g becomes `2 × slice` when a slice is 50 g. Under the fields the weight in grams of the portions you typed,
  after an `=`.
- **Time**, now when the day is today, otherwise empty. The time only orders and shows the entry; it does not change the day.
- Under them two **rings** for the amount you entered: the macronutrients' share of the energy (**Carbs**, **Fat**, **Protein**,
  and **Alcohol** when the food has some), with the grams and percentage in the legend and the amount in the hole; and **the
  amount's share of your daily limit**, with its calories in the hole. The second ring is full and in a warning colour when the
  amount alone is more than your whole limit, and says **no daily limit** when you have not set one in [Settings](../settings.md).

- **Planned**: tick it for food you mean to eat later, a meal you plan ahead (see [Planned food](#planned-food)). On a day after
  today it is ticked and cannot be unticked.

**Save** adds the entry at the end of the group picked, **Cancel** closes the window. The window asks you to **Pick a food first** when
there is none.

#### Food at home

For a food in your [inventory](../inventory.md) the window shows **At home** with what there is, and offers its packages as amounts: **½ package**,
**1 package**, **the rest**. With **Take from the inventory** ticked, logging takes the food off (and says when that was the last one); untick it when you ate it elsewhere. The entry gets a small
mark, and opening it says what it took.

#### Weighing what is left

A stored recipe whose remaining weight is known can be logged by weighing what is left instead of what you took: you eat from the
pot or the box and put it back on the scale. Tick **Weigh what is left**; the amount becomes **What is left**, what the scale
shows (with the container on it, tick **With lid** when its lid is on). Under it nomd writes *Left 520 g, so 120 g eaten*, and the
rings show the 120 g. **Save** logs the difference and sets what is left to the new weight. It refuses a weight that is not less
than what was left.

A food of a database that has no value for a nutrient counts as unknown, never as zero: its calories and macronutrients show as
`–` where the database has none.

### Changing an entry

Double-click an entry, or right-click it and choose **Edit**: the window **Change the entry** has the amount, the unit, the
time and **Planned**. The food and the group are not changed there: move an entry to another group by dragging it (below); to change the food,
delete the entry and add another.

### Recipes to cook

A recipe [planned to cook](../inventory.md#recipes-planned-to-cook) stands above the day's meals under **To cook**, with **Cooked**, **Change** and **Cancel the plan**. It is not an
entry: the day counts nothing of it. Plan or log what you eat of it as any food.

![A day with a recipe to cook](../../images/diary-to-cook.png)

### Planned food

A planned entry is food you mean to eat and have not eaten yet: tomorrow's lunch, the dinner you have in mind. Everything you
log on a day after today is planned; on today or an earlier day, tick **Planned** when you add it. In the table a planned
entry is in italics with a **Planned** mark beside its name.

The day counts planned food in its totals, its bars and its budget, as the plan, and the summary says how much of it is
planned: `2 of them planned (640 kcal), not eaten yet.` The [evaluation](chat.md#the-evaluation) weighs the plan against
what you have eaten and your targets and says whether it fits or what to change. Webhooks and the HTTP API mark the entry
`planned`.

When you have eaten it:

- the **check mark** at the end of its row, or **Mark as eaten** in the right-click menu (for every selected planned entry),
  makes it an ordinary entry at the time now (on today; on an earlier day it keeps its time);
- or open it with **Edit**, untick **Planned** and change the amount or the time to what you really ate: unticking it on today
  puts the time to now.

**Finishing the day** makes all its planned entries ordinary ones: what was planned and not changed counts as eaten. Delete a
plan you did not eat before you finish. A planned entry copied to today or later stays planned; copied to an earlier day it is
eaten there.

### Moving entries

- The **arrows** at the end of an entry's row move it one place **up** or **down** in its group.
- **Drag** an entry by its row and drop it on another group's row (it goes to the group's end) or between two entries, in the same
  group or another one. Dropped onto an entry, it takes that entry's place: in the same group an entry dragged up goes before
  it and one dragged down after it. Several selected entries move together.
- The entries of a supplement stack are not dragged or moved: see [Supplements](../supplements.md).

### Groups of foods

Foods of one meal that you eat as one dish (chopped vegetables and a sauce: a salad) can be **grouped**. Select them (Ctrl-click or
the checkboxes) and choose **Group together** in the right-click menu; nomd asks for a name (*Salad*), which you may leave
empty. The group is a row of its own in the meal, with its foods under it and their weight, calories and macronutrients summed, at the
place of its first food.

- A group moves as one: its **arrows**, or **drag** its row into another place or another meal. The arrows of a food in the group
  move it within the group; a food dragged alone into another meal leaves the group.
- A food **dragged into a group** joins it: dropped onto the group's row (it goes to the group's end), just under it (to its
  start) or above, below or onto one of its foods (in that place). A group dragged into another group joins it too. To put
  a food after a group without joining it, drop it above the food that follows the group.
- **Group together** with a group selected (or one of its foods) and other foods adds them to that group; it keeps its name.
- **Rename group** (or a double-click on the group's row) changes its name; **Disband group** leaves its foods in the meal as
  they are; **Remove from group** takes the selected foods out. A group left with one food is no group.
- **Copy** of a group's row copies its foods, and pasted they are a group again, with its name; deleting the row deletes its foods.
- The [chat and the evaluation](chat.md) see the groups: each with its name, as one dish, and its foods under it.

A group is only in the diary: the foods stay as they are (to keep a dish with its recipe, make it a
[recipe](../foods/recipes.md)). Supplements of a stack are not grouped.

### Selecting

A click selects a row; Ctrl-click (⌘-click on a Mac) adds a row to the selection or takes it away; the checkboxes select several
rows too. The checkbox of a meal, of a group of foods, of Biometrics, Exercise or Supplements, or of a supplement stack ticks
everything in it, and unticking it unticks all of it; unticking one food unticks the meal or group it is in. What you select is counted in the [nutrition label](#what-you-selected) under the panel and is told to the
[chat](chat.md).

### Recipes in the diary

An entry of a **recipe** opens into its ingredients (the arrow at the start of the row), in the share you ate: half of a pot of
soup shows half of every ingredient. A recipe in a recipe opens down to six levels. The ingredient rows are selectable, so you
can see what one ingredient of a dish gave.

**Break down into ingredients** (right-click menu) replaces the recipe's entry by its ingredients in the right proportions, so
you can then change one of them: you ate the soup without the cream. nomd asks first, because the water the cooking took in or
gave off is lost in the process.

### The right-click menu

Right-click a row (it is selected first) for:

| Item | What it does |
|---|---|
| **Open** *name* | on a food, a recipe or one of a recipe's ingredients: shows it on its page in its section (Recipes, Custom foods or Food database), also on a finished day. When that section has a food with changes not saved, it stays there and nomd says so |
| **Add food** | opens **Add food** for the meal of the row you right-clicked (a meal, one of its foods or a group of foods; **Other** for any other row), as the meal's **+** does |
| **Edit** | changes the entry, measurement or exercise, as a double-click |
| **Mark as eaten** | on planned entries: makes them ordinary entries, see [Planned food](#planned-food) |
| **Copy** | copies the selected entries. nomd says `N entries copied: paste them into a group from the right-click menu` |
| **Copy to today** | a menu of your meals (and **Other**): copies the selected entries into that meal of today at once, as a copy and paste would, while the diary stays on the day shown, so you can copy one meal after another from an old day. nomd says `N entries copied to today's Lunch.` |
| **Copy to today, as planned** | the same, as [planned](#planned-food) food in today's meal: what you mean to eat today, not eaten yet |
| **Paste** | pastes the copied entries into the group of the row you right-clicked (**Other** for a row that is not in a group), at its end |
| **Paste as planned** | pastes them the same way as [planned](#planned-food) food: what you mean to eat, not eaten yet (not offered on a later day, where everything is planned) |
| **Group together** | groups the selected foods of one meal as one dish, see [Groups of foods](#groups-of-foods) |
| **Rename group**, **Disband group** | on a group or one of its foods |
| **Remove from group** | takes the selected foods out of their group |
| **Break down into ingredients** | on an entry of a recipe, see above; in a group its ingredients stay in the group |
| **Replace food…** | gives the selected entries (a meal or a group of foods counts all of its) another food: pick it in the window, **Replace**. Each entry keeps its weight, its group, its time and its place: in the same portion when the new food has one of the same weight (`2 × slice`), else in grams. A supplement by the piece keeps its number of pieces. When a weight cannot be kept (grams into a supplement that does not say what one piece weighs) nothing is changed and nomd says why |
| **Delete selected** | deletes the selected entries, measurements and exercise, after a question |

**Copy** works on entries of food, not on measurements or exercise. Paste keeps the amount, the unit and the time of each, and works across days: copy, go to
another day with the arrows or the calendar, right-click a group and choose **Paste**. That is how you log "the same as
yesterday", and **Paste as planned** is how you plan today's dinner from a dinner you had before.

Deleted entries go to the [Trash](../trash.md), from where you can restore them until an administrator cleans it up. Deleting
the entries of a supplement stack also records that the stack is skipped that day.

## Sharing a meal

**Share…** in the menu of a meal, or of the entries selected, offers them to another user of the server, who logs them in their own
diary; see [Sharing](../sharing.md).

## Skipping a meal

A meal you leave out on purpose can be marked, so that it is not taken for one you forgot to log. The button with the crossed circle in
the row of an empty meal has:

- **Skip the meal**: you did not eat it. The meal shows **Skipped** (today and earlier days);
- **Plan to skip the meal**: you mean not to eat it. The meal shows **Planned to skip** (today and later days);
- **Don't skip the meal**: takes the mark back.

A plan becomes **Skipped** by itself when its day is over or [finished](#finishing-a-day). A meal with food in it is not skipped: log
something into a skipped meal and the mark is gone, remove the food and it is back. Your own meals can be skipped, **Other** cannot, and a
finished day has to be opened again first.

Skipping changes no totals and no budget. The [evaluation](chat.md#the-evaluation), the diary assistant and the
[reviews](../statistics.md#reviews) are told which meals you skipped or mean to skip.

## The country of a day

The globe in the header sets the country you spent the day in, when it is not the one you live in (**Country of residence**
in the [settings](../settings.md)): a holiday, a business trip. The globe then shows the country's name. Leave the field
empty for where you live. The [diary assistant](chat.md#what-the-model-knows-and-what-it-never-makes-up) is told the day's
country, and a [review](../statistics.md#reviews) lists the days spent elsewhere.

## A cheat meal

**Cheat meal** in the header marks the day as one where you mean to eat more than your budget: a birthday, a dinner out.
What the day eats over its budget is not lost: it is taken off the budgets of the **7 days after it**, in equal parts. With a
budget of 2,000 kcal and 2,700 kcal eaten on the cheat meal's day, each of the next 7 days has a budget of 1,900 kcal. The cheat
meal's own day keeps its whole budget, and the amount follows what you log on it: an entry added later counts too.

The button is highlighted while the day has a cheat meal; click it again to take the cheat meal back, and the budgets of the days
after it are whole again. A day can have a cheat meal only while no other is still being paid off: not within 7 days after a cheat
meal whose debt is left, and not within 7 days before another cheat meal. The button is then off, and its hint names the other
cheat meal. A [finished](#finishing-a-day) day cannot be marked or unmarked.

### Repaying early

On a day that pays for a cheat meal, **Repay early** in the header takes more off that day's budget than its share: the kcal you
type, on top of it. It offers all of the debt that is left, so one click pays it off. The days after it share what is left, or pay
nothing once the debt is paid off, and a new cheat meal may then come right away. With 700 kcal to pay, 200 kcal more on the first
day takes 300 kcal off it, and each of the six days after it 67 kcal. Repay 0 to go back to the plain share. Taking the cheat meal
back takes back what was repaid of it too.

The summary of the [information panel](#the-information-panel) says what the cheat meal does: on its day `Cheat meal: 700 kcal over
the budget so far, taken off the next 7 days (100 kcal a day, until 17 Sept 2026).`, on the days after it `Cheat meal of 10 Sept
2026: 100 kcal off this day's budget (until 17 Sept 2026).` (with what you repaid early on the day, or `paid off.` once nothing is
left). Everything that uses the day's budget uses the lowered one: the
**Budget** and **Left** tiles, the energy bar, the macronutrient targets from the budget, the [dashboard](../dashboard.md), the
phone app, the HTTP API and the webhooks. The [diary assistant](chat.md) and the [reviews](../statistics.md#reviews) are told
which day is a cheat meal and which budgets it lowers, so they do not count the cheat meal as a lapse and judge the days after
it by their lower budget.

## Saving calories for the next day

The reverse of a cheat meal: when you [finish](#finishing-a-day) a day with calories left in its budget, **Save calories** in the
header moves them to the next day. The dialog offers all that is left; type less to move a part of it. With 1,600 kcal eaten of
a budget of 2,000 kcal, the next day has a budget of up to 2,400 kcal. The day that saved keeps its own budget.

- Only **today and yesterday** can save, not earlier days, and only until the next day is finished.
- **Not two days in a row**: a day that got calories from the day before cannot save any itself. The button is then off, and its
  hint names the other day.
- The button is highlighted while the day has calories saved. Click it again to change the amount, or type 0 to take it back.
- When you open the day again, its saved calories do not count until you finish it, and then at most what it leaves.

The summary of the [information panel](#the-information-panel) says it on both days: `400 kcal saved for 11 Sept 2026.` and
`400 kcal saved on 10 Sept 2026 are added to this day's budget.` Everything that uses the day's budget uses the raised one, and the
[diary assistant](chat.md) and the [reviews](../statistics.md#reviews) are told that you raised it, so they judge the day by it.
A [cheat meal](#a-cheat-meal) on the raised day takes off the next days only what it eats over the raised budget.

## A holiday

**Holiday** in the header marks the day as one on which you mean to keep your weight instead of losing: its calorie limit rises to
what you burn in a day (the **TDEE** of your [profile](../settings.md)). With a limit of 1,600 kcal and a TDEE of 2,100 kcal, the
day has a budget of 2,100 kcal; the targets that come from the budget rise with it. Mark each day of the holiday, also days to come.
Click the button again to take it back.

- Logged exercise adds to it only when your activity level does not count it already (sedentary or below) and you eat exercise back.
- A holiday never lowers a budget. When your limit is not below what you burn, or what you burn or your limit is not known, the
  button is off and its hint says so.
- A holiday pays nothing for a [cheat meal](#a-cheat-meal) before it: the other days of the seven pay its share.
- A [finished](#finishing-a-day) day cannot be marked or unmarked.

The summary of the [information panel](#the-information-panel) says how much it adds, and the [diary assistant](chat.md) and the
[reviews](../statistics.md#reviews) are told, so they judge the day by the raised budget and ask for no deficit on it.

## Finishing a day

**Finish the day** marks the day as complete: you are saying that everything you ate is in. The header shows a **Finished**
badge, the calendar a mark, and the button becomes **Open the day again**.

![A finished day](../../images/diary-finished-day.png)

Finishing the day makes its [planned](#planned-food) entries ordinary ones. A finished day cannot be changed by you: the **+** and camera buttons, the move arrows of the entries, **Paste** and **Delete
selected** are off, and **Edit** answers `The day is finished: open it again to change it.` Open the day again to change it. Two things still reach a
finished day: a change of a food's values or portion weights (when you save the food, your diary entries that use it follow
it), and importing a data file that has the day. The evaluation of the day can also be asked again on a finished day.

Finishing is how you tell a day that was fully logged from one you never got round to: the calendar marks finished days
separately, and the [dashboard](../dashboard.md) counts them and the runs of them.

## The information panel

The panel under the table is for the whole day.

A total that is the sum of its parts counts those parts when a food does not give the total itself: omega-3 (ALA, EPA,
DHA), omega-6 (LA, AA), polyunsaturated fat (omega-3 and omega-6), fiber (soluble and insoluble) and sugars (sucrose,
glucose, fructose, lactose, maltose, galactose). A fish-oil capsule that lists only EPA and DHA counts in the day's omega-3
that way, in the table's rows, the statistics and a recipe's values too. A total the food gives stays as it is, and the
food's own page shows only the values it was given. Carbohydrates, fat and protein are never counted from their parts,
which are not all of them.

![The information panel](../../images/diary-info-panel.png)

**Tiles** in kcal:

| Tile | What it shows |
|---|---|
| **Eaten** | the energy of all the entries of the day |
| **Burned** | the energy of the day's exercise |
| **Budget** | the day's allowance: your daily calorie limit (on a [holiday](#a-holiday) what you burn in a day), plus the exercise when your profile says exercise is eaten back, less what a [cheat meal](#a-cheat-meal) of the 7 days before takes off, plus the calories the day before [saved](#saving-calories-for-the-next-day). `–` (hover: **no daily limit**) when you have set no limit |
| **Left** | the budget minus what you ate; negative and in a warning colour when you are over |
| **Deficit** or **Surplus** | only when exercise does not add to your budget: about how much less (or more) you ate than you spent, marked `≈`. What you spent is your daily energy (BMR, or TDEE when it is computed) plus the logged exercise, unless the TDEE's activity level (above *Sedentary*) already counts it. About 7,700 kcal is a kilogram of body fat. Until the day is over it counts the whole day's energy |

Your limit, and whether exercise adds to the budget, are in **Settings → General Settings**, see [Settings](../settings.md).

**Bars** compare an amount with its limits. **Energy** has a bar against the day's budget. **Protein**, **Carbs**, **Fat** and **Fiber**
have targets from the budget unless you change that: protein 20 %, carbohydrates 50 % and fat 30 % of the day's energy, in grams
(4 kcal a gram of protein and carbohydrates, 9 of fat), and 14 g of fiber per 1000 kcal. So with a budget of 2,000 kcal protein
shows `0 g / 100 g`. A line marks each limit (the share ± 5 points); outside the limits the bar changes to a warning colour, with a
warning icon and `below 1,500 kcal` or `above 125 g`. The lower limit of a target from the budget warns only once the day is
[finished](#finishing-a-day): in the morning everything is still below. Without a budget there are no targets. You set all of it in
**Settings → Diary**, under **Warnings**: the energy as a percentage of the day's budget (it warns above 100 % unless you change it),
and the macronutrients as shares of the budget or, with **Macronutrient targets from the energy budget** unticked, as limits in
grams (those bars share one scale, so they compare with each other). Under the bars a line `Above the upper limit: ...` names every nutrient where food and supplements
together passed its upper limit, with the amount and the limit; those limits are in **Settings → Nutrient targets**.
Each of [your own nutrients](../settings.md#my-nutrients) with a minimum or a maximum gets a bar of its own, and its upper limit
warns the same way.

### Water

Under the macronutrients' bars is a **Water** bar: the millilitres you drank on the day against the day's **water goal**. The three buttons
under it add a glass (`+250 ml`, the size is yours to set), take a glass off, open more sizes and **Set the amount drunk** to type the total of the day.
The bar also counts the **water in the food and drinks** you log: a litre of cola is about a litre of water. The bar holds both, the water you logged in the full color and the water of the food lightened behind it, with a line in words under it (`500 ml logged + 1,800 ml in food and drinks`), so you see how much was plain water. The arrow next to the glass button opens more sizes (100, 200, 330, 500, 750 and 1,000 ml), **Add another amount…** to type one, and **Remove another amount…** to take off a wrong one (up to what you logged). The goal is **recommended from your body** unless you set
your own: 33 ml for each kilogram of your latest weight (rounded to 50 ml, between 1,500 and 4,500 ml), from your height at a body mass index
of 22 when you have no weight, and from your sex only (2,500 ml for men, 2,000 ml for women, else 2,000 ml) when there is no height either.
Hover over the bar to see whether the goal is the recommended one. As with the macronutrients' targets, a goal not reached warns only once
the day is [finished](#finishing-a-day); a finished day takes no water until you open it again. The water is part of the
[Diary assistant's](chat.md) picture of the day, so **Evaluate** and the chat tell you whether you drank enough (counting, as the bar does, the water in your food and drinks and the estimated part), and it is on the
dashboard's today panel too. You set the goal and the glass in **Settings → Diary → Water**.

#### Foods without a water value

Many foods have no water value: a product label does not print it, so foods made from labels (and most branded products
imported from Cronometer) leave it out. Their water is not lost: the bar counts it **by difference**, 100 g minus the
protein, fat, carbohydrates, alcohol and ash (or salt) of each 100 g, and shows that part hatched, with the words
`2,000 ml logged + 430 ml in food and drinks, 400 ml of it estimated`. A recipe is followed down to its foods, and the
water its cooking took in or boiled off counts too. A food with no values at all adds nothing.

#### Estimating missing values

Labels often leave out water, fiber and sugars too, so the day's totals of them come out short. The language model can
estimate them. **Estimate the missing values of the day's foods…** in the menu of the arrow beside the glass button lists
the day's foods lacking one of them (a recipe's ingredients, down to its foods); the Foods section's **Estimate missing
values** button lists those of everything you ever logged, and a food's (or recipe's) page has one for itself. That
button opens a menu: **Water, fiber and sugars…** is this dialog, **Vitamins and minerals…** the one
[below](#vitamins-and-minerals-from-similar-foods). Each row
has a column for water, fiber and sugars: a value the food has is shown as it is, a missing one is to fill. **Ask AI**
sends the foods a few at a time; the model looks up similar foods of the databases, which have these values measured,
and proposes numbers with what they rest on (before it answers, the row shows the water by difference). When a food's
name does not say enough (a name like `Onion` for dried onion flakes), type what it is in its **Description for the AI**
under the name before you ask: the model goes by the description rather than the name. The field shows the food's
[description](../foods/custom-foods.md#description-for-the-ai) you saved, and **Save checked** saves the ones you changed
(of any row, also a database's food). Describing a row the model already answered lets **Ask AI** ask about it again. A
number must
fit the food's own values: fiber not more than 100 g minus its protein and fat, sugars not more than its carbohydrates.
A food whose carbohydrates came from a European label without fiber gets the saved fiber added to them (see
[Entering the values](../foods/custom-foods.md#entering-the-values)). Correct a number if you like, uncheck a row you do
not want, and **Save checked**. The saved values are marked as
**estimated by AI** on the food's page (until you type your own), and the recipes using the food are computed again. A
food of a database is changed by an administrator only.

Under the nutrition label, a line such as `Estimated by AI: Water 120 g, Fiber 3.4 g, Iron 1.2 mg` says how much of the
selection (or of the day) rests on such estimates, the vitamins and minerals copied from similar foods included.

#### Vitamins and minerals from similar foods

A food made from a label or by hand (minced beef from the shop, canned beans) has its energy and macronutrients but
rarely its vitamins and minerals, so the day's totals of them come out short. The same food measured in a laboratory is
usually in the food databases, and its values can be copied, caffeine with them (from a reference that is the same
kind of drink or food: coffee from coffee, never to a decaffeinated product or over a label's own value). **Estimate the vitamins and minerals of the day's foods…**
in the menu of the arrow beside the glass button, **Estimate missing values → Vitamins and minerals…** in the Foods
section (everything you ever logged) and on a food's page open the dialog for it. The lists hold the foods lacking most
vitamins and minerals (a recipe's ingredients, down to their foods); on a food's page the food itself, whatever it lacks.
With several foods, **Food** at the top switches between them.

The dialog is a conversation with the language model beside its proposal. **Find the matching food** asks it to look; you
can also tell it what the food is (*it's 15 % fat beef*, *drained*). The model searches the databases for the measured food
that is the same (the kind, the cut, raw or cooked, canned, drained) or for a mix of several by shares (*80 % pork
shoulder, 20 % pork fat* for a sausage), and asks when the answer changes the values and it can't tell: whether the
product is fortified (plant milks, breakfast cereals), drained or with the liquid, which cut. It never writes a number:
nomd copies the values of the foods it chose, only for the vitamins and minerals your food lacks and that every chosen
food knows (an unknown value is not taken as zero). A product that may be fortified gets its fortified nutrients left
out until you say it is not. When no fair match exists (a ready meal of many unknown ingredients), the model says so.

The proposal shows `Copied from: Beans, kidney, canned, drained (100 %)` and the values per 100 g. Correct a number,
uncheck what you don't want and press **Save checked**. The values are kept marked: the food's page says
`Iron, Zinc copied from …; enter a value to replace one.`, and a value you type replaces the copy. A value the food
already has (from its label or typed) is never changed. The recipes using the food are computed again. The conversation
stays with the food until you **Clear** it. A food of a database is changed by an administrator only.

!!!info Minimum and maximum targets
The minimum and maximum of a nutrient that you set in **Settings → Nutrient targets** are not drawn in the diary. They go to the
language model, which uses them when it evaluates your day or answers a question. Only the upper limit warns.
!!!

**Summary** in words: `12 foods logged, the day is not finished.`, `1,820 of 2,100 kcal eaten (87 %).` (when you have a limit) and
`Energy from protein 22 %, carbohydrates 45 %, fat 33 %, alcohol 0 %.`, and with [planned food](#planned-food)
`2 of them planned (640 kcal), not eaten yet.`

**AI evaluation**: the language model's comment on the day, with **Evaluate**; see [Chat and evaluation](chat.md).

**Rings**: **Energy by group** (each group's share of the day's energy) and **Energy by food category** (the largest seven
categories, the rest folded into **Other categories**; foods without a category are **Uncategorized**; a recipe is counted by
the categories of its ingredients). The legend gives the kcal and the percentage of each slice.

### What you selected

![The nutrition label of a selection](../../images/diary-selection-label.png)

Under the panel, **Calories and macronutrients · <what>** shows the nutrition label of what is selected in the table: the name of
the row, or `3 selected items`, or **Whole day** when nothing is selected. A group counts its entries; a row inside a selected
recipe is not counted twice. The label is in the style you chose in **Settings → Nutrition labels** (Europe or USA, or your own).
Under it **Other nutrients (N entered)** unfolds every other nutrient with a value: vitamins, minerals, amino acids and so on.
A nutrient no food of the selection has a value for is not shown.

Double-click one of these nutrients, or a line of the nutrition label (energy, fat, carbs, protein and so on; salt opens sodium; a European label's carbs line opens the total carbs, fiber included), to see where it comes from. A window lists the foods of the selection (or of the whole
day) that have some of it, the largest first, each with its amount and its share of the total. Unfold a recipe to see its
ingredients in the share you ate. An ingredient without a value for the nutrient shows a dash. When the recipe has more
than its ingredients account for (its values came with an import, or an ingredient has no value), the difference is a line
**Not accounted for by the ingredients**. Under the list, the total and how many foods have no value for the nutrient, so the real amount may be higher.

**Export for an LLM**, beside the title, shows the selection (or the whole day) as text to paste into a chat with a language
model: every food fully expanded, a meal with its foods under it and a recipe with its ingredients in the share you ate, each
with all the nutrients it has for the amount eaten, then the **Total**. **Copy** puts the text on the clipboard. Measurements
and exercise are left out.

## The day's note

The phone app has a **Notes** field for a day. The web page does not show or edit it. What the web page keeps on the day is the
language model's evaluation (**AI evaluation** in the panel).

## Next

- [Measurements](biometrics.md)
- [Exercise](exercise.md)
- [Chat and evaluation](chat.md)
- [Logging from photos](photos.md)
- [Your data](import-export.md)
