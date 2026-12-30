---
label: The iPhone app
icon: device-mobile
order: 300
---

# The iPhone app

The iPhone app does everything you do day to day in the web: the diary, foods, recipes, supplements, kitchenware, statistics and your body settings. It adds what a
phone is good for: the barcode scanner, the camera, the weighing calculator on the kitchen counter, and your measurements, sleep and workouts from
[Apple Health](apple-health.md). It needs **iOS 17** or newer and runs on every iPhone that has it.

What it leaves to the web: the prompts of the language models, nutrition label templates, the meal groups of the diary, the nutrient targets (it shows them), and the administration
(users, models, food databases, backups). A line at the bottom of **More** says so.

The app shows the language of the phone, in the languages of the web (English, German, French, Spanish, Italian, Czech, Slovak, Japanese and Korean). The names of nutrients,
measurements and foods come from the server and follow the language you set in the web.

A number field takes a calculation as in the web: type *144/30* or *3×60* and it becomes the result when you leave the field.
Above the number pad a row has **+**, **−**, **×**, **÷** and the parentheses; a decimal comma works too. Text that is neither a
number nor a calculation turns red and is not saved as a value.

## Installing it

The app is distributed through Apple's **TestFlight**. Whoever provides the app to you invites you, by your Apple ID's email address or with a link, and then:

1. Install **TestFlight** from the App Store.
2. Open the invitation (the email or the link) on the phone and press **Accept** and **Install**.
3. The app **nomd** appears on the home screen. TestFlight tells you when there is a newer build, and builds stop working after 90 days, so update when it asks.

## Connecting it to your server

On first start the app asks for the server. The server has to be reachable from the phone: the address of the computer on your network (`192.168.1.5:8080`), a VPN, or a public
address. An address you type without `https://` is taken as `http://`: type the whole `https://nomd.example.com` for a server behind TLS. A plain `http` server on your home network works.

There are three ways to log in.

![The login screen of the app](../../images/ios-login.png)

- **Scan the server's QR code** (the best way, nothing to type). In the web open **Settings → API keys → Pair a device**; the app's **Scan the server's QR code** reads the code and logs in by
  itself. The phone's own camera app can open the code too and hands it to nomd. If the code does not carry an address the phone can reach, the app asks for the server first, and **Pair with this
  server** finishes it. See [API keys and pairing a device](../settings.md#api-keys-and-pairing-a-device).
- **Server, Login and Password**: type the server and your account's login and password, and press **Log in**.
- **API key**: press *Log in with an API key*, give the server and a key made in **Settings → API keys**, and press **Log in with the key**.

The session is kept in the phone's keychain and renewed by itself, so you do not log in again. **More → Log out** forgets it; to cut a phone off at the server, revoke
its entry in the web's **Settings → API keys**.

## The tabs

The app has five tabs: **Diary**, **Foods**, **Inventory**, **Statistics** and **More**. The number on **Inventory** is what waits to be put away.

## Diary

![The Diary tab](../../images/ios-diary.png)

The diary of a day, as a list. The arrows at the top move a day back and forward. A tap on the day's name between them and the magnifying glass opens the calendar, where you pick any day; **Today** there brings you back. The magnifying glass searches the diary as [on the web](../diary/index.md#searching-the-diary): words of the food's name, the first and last day, the meal, an amount of energy or a macronutrient, forward or back in time, sorted by the closest day or by name; tap an entry found to show its day. On a small iPhone with a zoomed display, **Search the diary** is in the menu at the top right instead. The **+** menu offers **Add food**,
**Log by words or photos**, **Add exercise** and **Add a measurement**. Pull the list down to reload it.

- The first block is the **budget**: **Eaten**, **Burned** and **Budget**, with bars, as in the web's [diary](../diary/index.md), and *Finished* when the day is finished.
  A line under it tells what a [cheat meal](../diary/index.md#a-cheat-meal) does: on its day what it is over the budget and what
  that takes off each of the next 7 days, on those days what it takes off this one. Another tells the calories
  [saved](../diary/index.md#saving-calories-for-the-next-day) for the day or for the next.
  Each macronutrient shows its grams, and with a target (from the budget, see [Settings](../settings.md)) `of 100 g` and a bar toward it; orange outside its limits.
- Under it the **water**: the millilitres against the day's goal with a bar, as in the web's
  [diary](../diary/index.md): the water drunk in full color, the water in your food and drinks lighter (lightest where it is
  estimated for foods without a water value), and a line under the bar with both. Then a button for a glass more (`+250 ml`), one to take a glass off and a pencil to type the
  amount. The arrow beside the glass adds another size (100, 200, 330, 500, 750 or 1000 ml), **Add another amount…** or
  **Remove another amount…** (as many millilitres as you type). The goal is recommended from your body unless you set your own under **More → Body and daily energy → Water** (leave it empty for the recommended one, which is shown there); a finished day takes no water.
- Then each **meal group** of the day, its name with the weight of its foods (`460 g`) and its calories, with its entries and its **Add food** row. Tap an entry to change it: its amount (grams or a portion), the meal group and the time. The same
  screen has **Copy to another day or meal**, **Copy to today** and **Copy to today, as planned** (on another day: a menu of the meals, the entry is copied into the one you pick and you stay on the day), **Replace food…** (pick another food: the entry keeps its weight, group and time, as [on the web](../diary/index.md#the-right-click-menu)) and **Delete**; swiping an entry to the left shows **Delete** and **Move**, which
  lists the day's other meals and puts the entry at the end of the one you pick.
  Hold an entry and drag it to put it elsewhere in its meal or into another meal: over the upper half of a row it goes
  before that row, over the lower half after it, and a line shows where. Dropped on a meal's name or its **Add food** row, it
  goes to the end of that meal (so an empty meal takes it too).
  Swiping an entry to the right shows **Copy**: pick a day (this one at first) and a meal (its own at first, for a second helping),
  and tick **Planned** to copy it as [planned](../diary/index.md#planned-food) food.
  A [planned](../diary/index.md#planned-food) entry is in italics with **Planned** under its name; swiping it to the right shows
  **Eaten** too (at the time now), and its screen has **Planned** to untick (the time becomes now on today). **Log** has
  **Planned** as well, ticked and fixed on a day after today.
  **Groups of foods** (as in the web's [diary](../diary/index.md#groups-of-foods)): swiping an entry to the right shows **Group**,
  which lists the meal's foods to tick (that one ticked) and a name (*Salad*, optional). The group is a row with its name, the
  weight and calories of its foods, its foods under it; tap it to rename it, change its foods or **Disband the group**, swipe it to the right for
  **Copy** and **Disband** and to the left for **Move** (the whole group into another meal), hold it to drag it whole. A food dropped among a group's foods (under its row, or between two of
  them) joins the group there. Swiping a food of a group to the right shows **Remove from group**.
  The **…** button beside a meal's name copies the whole meal into a meal of the same day, into one of its meals as planned (**This day, as planned**, on today and earlier days), into a meal of today at once (**Copy to today**, and **Copy to today, as planned** for food you mean to eat today, on any other day: the day shown stays, so you can copy one meal after another), or to **Another day…** (a day, a meal and **Planned**).
  On an empty meal the **…** button has **Skip the meal**, **Plan to skip the meal** and **Don't skip the meal**, see
  [Skipping a meal](../diary/index.md#skipping-a-meal); the meal's name then has *Skipped* or *Planned to skip* beside it.
- **Supplements** has a switch for each supplement stack planned that day. Turn it on to log the stack, off to take it out. Stacks that log themselves show *logs itself*.
- **Exercise** and **Measurements** list the day's, each with **Add exercise** and **Add a measurement**. An exercise is an activity you search for (*running, cycling...*), the
  **Minutes**, an optional **Energy** (leave it empty to have it counted from the activity, the minutes and your weight) and the time. A measurement is picked by name, with
  its value; a body photo is a measurement too, taken with the camera. A body photo shows as a small picture in the list and opens
  large; a **Private** one shows a closed eye and asks before it shows the photo.

When the day starts (**Day starts at** in the web's [settings](../settings.md#general)), a diary on today moves on to the new day,
also when you come back to the app after the night.
- **Notes**: **Write a note** for the day, **Evaluate the day** (and **Evaluate again**) for the language model's evaluation, **My opinion for the evaluator** to tell it how you see the day (**Save**, or **Save and evaluate**; see [The evaluation](../diary/chat.md#the-evaluation)), **Ask about the diary**, a chat about your diary, and **What should I eat?**, [suggestions from the food at home](../inventory.md#what-should-i-eat). What the chat [proposes to change in the inventory](../inventory.md#telling-the-assistant) stands under its answer, with a switch for each change.
- **Holiday** (and **Take back the holiday**) marks the day as a [holiday](../diary/index.md#a-holiday): its budget rises to what
  you burn in a day, and the first block says by how much. It is off when your limit is not below that.
- **Cheat meal** (and **Take back the cheat meal**) above it marks the day as a [cheat meal](../diary/index.md#a-cheat-meal):
  what it eats over its budget comes off the next 7 days. It is off while another cheat meal is in the way; the line under it
  names that one. On a day that pays for a cheat meal, **Repay early** takes more kcal off the day, as on the
  [web](../diary/index.md#repaying-early).
- **Save calories**, on a finished today or yesterday with calories left in its budget, moves them to the next day, as on the
  [web](../diary/index.md#saving-calories-for-the-next-day). It is off when the day before or after saved some.
- **Finish the day** (and **Reopen the day**) at the end. A finished day cannot be changed until it is reopened, and the **+** menu is off.

### Adding food

**Add food** opens a search of your foods and the food databases. Type a name, or pick from **Logged before**, the foods you logged recently. The barcode button opens the
scanner: point the camera at the code of a product and the food comes up. If no food has the barcode, the app says so (*No food has the barcode 5901234123457. Make it from photos of its label in Foods,
or search by its name.*). Pick the food, then the **Amount** in grams or in one of its portions, the meal group and the time, and press **Log**.

For a food in your [inventory](../inventory.md#eating) the packages are offered as amounts (**½ package**, **1 package**, **the rest**), and **Take from the
inventory** takes what you log off it. When that was the last one, the app says so for a moment.

A [stored recipe](../foods/recipes.md#storage) past its use-by day, eaten up or thrown away, is left out of the search; **Show
expired and eaten-up recipes** under the results brings it back. A stored recipe shows where it is and what is left, in red when it is past its use-by
day. **Weigh what is left** logs it by the scale instead of the amount: type what **The scale shows** (or **What is left** without a
container), tick **With the lid** when it is on, and the footer says *Left 520 g, so 120 g eaten*; **Log** logs the difference. This
needs the connection: the server works out the difference.

### Logging by words or photos

**Log by words or photos** opens a chat with the language model. Write what you ate (*2 eggs, a coffee with milk...*), or add photos of the plate, the package or the kitchen scale, then send. The model
finds the foods (it can make one from a label photo) and replies with a **Proposal**: the entries with their amounts and calories. Tap a row to **Change the amount** or **Remove** it, write to the
model to fix something, and press **Log N on the diary** when it is right. **Nothing is logged before that.** It needs a [language model](../language-models.md); photos need one marked **Multimodal**.
The document button beside the camera picks PDFs from Files (a restaurant's nutrition table): the model
gets their text, in this chat, in **Foods from label photos** and in the recipe assistant alike (see
[Foods from a PDF](../foods/custom-foods.md#foods-from-a-pdf)). **Paste** in the camera button's menu adds a picture or a PDF you copied
(from Safari, Photos, Files or a screenshot), and is grey while the clipboard holds neither; every photo button of the app has it (a food's or a pot's photo takes the
first picture). In a chat with the model, **Paste** in the text field (touch and hold it, or ⌘V) does the same: a copied
picture or PDF joins the message instead of going into the text. iOS asks once whether nomd may paste from the other app.

## Foods

![The Foods tab](../../images/ios-foods.png)

The tab **Foods** has three kinds under a switch: **Foods**, **Recipes** and **Supplements**, your own. Type in the search field to filter. The **magnifying glass** at the top left opens **All
foods**: a search of everything, the food databases too. The **search menu** beside it searches your own foods of the kind shown:
**Advanced search** (words of the name, brand, category or note, the category, the days made, a macronutrient's amount
per 100 g, with a note only, back or forward, the newest first or by name) and **Find with AI** (describe what you are
looking for and the model lists what fits, or asks; see [Searching your foods](../foods/index.md#searching-your-foods)). A food found opens on a tap. The **+** menu makes a **New food**, a **New recipe**, a **New supplement**, or **Foods from label photos** (the model makes foods from photos of a
package and its label, like [in the web](../foods/custom-foods.md#foods-from-photos)). Swipe a row to the left to delete the food: it goes to the [trash](../trash.md).
The arrows beside **+** sort the list: by **Name**, **Brand**, **Category**, **Energy**, **Created** or **Last modified**, and which
way (*A to Z*, *Highest first*, *Newest first*...). Each kind keeps its own sort on the phone, also after the app is closed. **All foods**
has the same menu, with **Best match** (the order of the search) first.

A food opens to its page: the name, brand and category, the macronutrients, the **Ingredients** (of a recipe, each opening in turn) with the raw and **Final weight**, the **Portions**, the **Nutrients**
(the main ones, then **All nutrients**), notes, barcodes and where the values come from. The **+** at the top, and **Log** at the bottom, log it (to the day the diary is on: today, or the day
you left the diary on, so you can log tomorrow's meals ahead). A product of Open Food Facts shows its photo in the lists, larger when you pick it and on its page, there with its nutrition table when there is one (a tap opens it large; see [Photos of products](../foods/food-database.md#photos-of-products)). Also at the bottom: **Change** (a food of yours), **Edit for me** on a food of a database
(**My version** once you have one; see [Edit for me](../foods/food-database.md#edit-for-me)), which makes your own version and opens its
editor, **Back to the original** on that version, **Duplicate** (**Copy as my own** for a food of a database), **Share…** (a food of yours, see [Sharing](#sharing)) and **Delete**, which asks first (the food goes to the [trash](../trash.md)).

- **A food's editor** has **Name**, **Brand**, **Category**, **Unit** and **Weight of one unit** (supplements), **Barcodes**, the **Photos** (the first is the food's photo; **Add photos** adds the label or the ingredients, the cross takes one off; the food's page shows them all, a tap opens one large), the **Portions** (a name and its grams, a count for a dish, or for a supplement how many units it is; **Add a portion**, a row left empty is not saved; the default),
  and the **Values per 100 g** (per unit for a supplement), with **All nutrients** for the rest. Write the label's values; an empty field is not known, which is not 0. **Label** (Europe or USA, remembered) says how the carbohydrates are typed: on a European label they are without fiber, as the package prints them, and nomd adds the fiber (see [Entering the values](../foods/custom-foods.md#entering-the-values)); on a US label they are the total. A food whose European carbohydrates still lack the fiber says so under its nutrients.
  [Your own nutrients](../settings.md#my-nutrients) come last among **All nutrients** (you add them in the web). Where a nutrient has more units (g, mg or µg, IU), its unit beside the field is a menu that switches it; the choice is kept on the phone, and touching and holding a nutrient on a food's page switches it there too. Vitamin A is shown in µg even when it is typed in IU, since the IU counts the carotenes of plants as far too little.
- **A recipe's editor** has the **Name**, **Category**, the **Ingredients** (a tap on one changes its amount, swiping it to the left takes it out; **Add an ingredient**; an ingredient you don't have yet is made
  right there with **New food**, or with **New food from label photos** and **Use** on the food the model made: it is saved among your foods and goes in the recipe), the **Final weight**, **Deep fried** (the frying oil, its weight before and after frying, the crumbs left in it and the oil lost otherwise, and **Estimate with AI** from photos and words; see [Deep frying](../foods/recipes.md#deep-frying)), the computed **Values** and **Notes**. **Weighed in a pot** takes
  a weight from the [calculator](../kitchenware.md#in-the-iphone-app) and puts it in the final weight. **Assistant** (the sparkles in the corner) opens the
  [recipe assistant](../foods/recipes.md#the-recipe-assistant): tell it what goes in, or send a photo of the scale; it changes the recipe, and you press **Save**. The conversation is kept
  on the server with the recipe (**Clear** in the assistant starts it over), so it is there after the app was closed.
- **A recipe's page** lists its ingredients; a tap on one opens that ingredient's food (its own page, where **Delete** would delete the food itself),
  and **Change the ingredients** under them opens the recipe's editor.
- **A recipe's page** (your own) also has **Storage**, as [in the web](../foods/recipes.md#storage): **Store**, then what is left and the
  use-by day, the **Container**, **Kept in**, **Made on** and **Keeps for** (saved as you change them), **Gauge with AI** (the chat
  opens asking how long it keeps; tell it how it was cooked or that it went into the freezer), **Weigh what is left**
  and **Thrown away**. The switch **Eaten up** at the top of the page marks the recipe [eaten up](../foods/recipes.md#eaten-up), stored or not.

## Inventory

The tab **Inventory** is the [inventory](../inventory.md) of the web: your food by place or by date, **To put away** with the number of what waits, a page for each food with
**Open a package**, **Take some**, **Move**, **Estimate with AI**, **Change**, **Ran out** and **Throw away**. The funnel filters and sorts the list (**Used up** is there too), a swipe to the left on a food also says
**Ran out** (its menu on Android), **+** adds one thing, and the menu has your
**Places** and the **Inventory settings**.

[What should I eat?](../inventory.md#what-should-i-eat) and [What can I cook?](../inventory.md#what-can-i-cook) are above the list, and so is the [Cooking planner](../inventory.md#cooking-planner), which is also on the shopping list and in the **+** menu of your recipes. They need the server. The planner's answer goes on when you leave the app.

A recipe's page in **Foods** has the section **At home** with **Cooked**, as in the web: see [Cooking](../inventory.md#cooking). It needs the server too.

### The shopping list

**Shopping list** in the Inventory tab is the [shopping list](../inventory.md#shopping-list) of the web, with the number of what is to be bought. Tap a row to tick it; its menu changes or removes it.
The share button sends the list as text. **Plan to cook** plans a recipe, as on the recipe's page, and the plans stand under **To cook** here and on their day in the diary; a plan's menu opens the recipe, changes or cancels it. **Shopping done** under **In the basket** ends the shopping.

Ticks need no connection: they stay on the phone and are sent in their order when the server can be reached. Adding, changing and planning need the server.

### Shopping

**Shopping** keeps the camera open: point it at one product after another. Each barcode adds a package with a buzz and shows the name; the same product again counts
one more, once it was out of sight. Below the camera are the last product with **Undo** and the basket with **−** and **+**. Nothing else is asked in the shop.

- **Nobody knows a barcode?** nomd says so at once, with another buzz, and the same camera takes the photos: **Front**, **Nutrition table**, **Date**. Take
  any of them, or go on with **Without photos**. The [language model](../language-models.md) reads them while you shop, and you confirm the product at home.
- **To buy** is the shopping list: scanning a product ticks its row, a tap ticks loose goods and puts them into the basket. When you scanned another brand, **It is this one in the basket** in the row's menu says so.
- **Loose goods** lists what you bought without a barcode before; type a new name for others. Their weight can wait.
- **No signal?** The codes and photos stay on the phone and are sent later, also when you closed the app. The line under the camera says how many wait.
- The basket is on the server, so you can close the app and go on, on another device too.
- **Shopping done** puts the basket into **To put away**; what is not ticked stays on the list. **Drop the trip** throws it away.

A phone without a camera scanner has a field for the barcode instead.

### Putting away

**To put away** lists what waits, chilled and frozen food first. Pick the **Place**, set the **Date** if there is one, and tap **Put away**; or **Read dates from photos** and check
them. **Check and confirm** shows what was read of an unknown product.

### Receipts

**Receipts** in the Inventory tab is what [Receipts](../inventory.md#receipts) is in the web; the number beside it says how many wait to be checked. **Add a receipt** takes photos with the camera or from
your photos, a long receipt part by part, or a PDF from your files. The arrows put the parts in order, from top to bottom. **Send**, and go on: the server reads it, also when the app is closed.

- **No connection?** The receipt is kept under **Only on this phone** and sent by itself when the server can be reached. If the server refuses it, the reason is there, and you can try again or delete it.
- Tap a receipt to check it: tap a line to change it, the circle before it to leave it out, then **Add to the inventory**.
- The menu at the top reads it again, removes its photos or deletes it. **Remembered texts** is in the list of receipts, with **What stands for what** under it.

### Reminders

**Remind me** (offered once, later under **Inventory settings → Reminders on this phone**) lets the app send notifications: in the morning when the date of a food comes near, and
when chilled food still waits to be put away two hours after the shopping. The phone plans them from the inventory it last loaded.

## Sharing

**More → Sharing** has the foods, recipes and meals other users of the server offer you, and those you offered; the number of offers
waiting is on **More**. A tap on an offer shows its values and foods, then **Accept** (a meal: the **Day**, the **Meal**,
**Planned** and **Add to the diary**), **Update mine** or **Add as new** for a newer version of what you have, or **Decline**. Swipe
something you shared to the left to **Withdraw** or **Remove** it; **Send update** is on what you changed since.

To offer one, **Share…** is at the bottom of a food's or recipe's page, and in the **…** menu of a meal of the diary. See
[Sharing](../sharing.md).

## Statistics

The tab **Statistics** has a **Range** (**Week**, **Month**, **3 months**, **Year**), your streaks (days in a row, the longest run, days finished), a chart of any **Nutrient**
you pick with the average of the days logged (the energy with your limit drawn), the [weight trend](../statistics.md#weight-trend)
and the exercise. **Weight trend** draws your weigh-ins and their trend over the range, then the **Trend** with the day you last
weighed yourself, the **Change per week**, the **Daily energy from the trend** (from your finished days) beside the one **by the
equation**, and what eating your limit does to your weight; **Weeks** opens the weeks of the range, the latest first. The weights
are in kilograms.

**Nutrient gaps** at its top opens the [nutrient gaps](../statistics.md#nutrient-gaps) of the last **Week**, **2 weeks** or
**Month**. Each gap shows what you ate a day on average against the minimum, with the foods you already eat that would close
it. A gap opens where that nutrient came from, food by food, with each food's share.

**Thrown away** at the end lists the food of the inventory you threw away in the range.

**Reviews** at its top opens the language model's [reviews](../statistics.md#reviews): pick **Week**, **Month** or **Days**, a day of
the week or the month (or **From** and **To**), write what to look at if you like, and press **Review**. It can take a few minutes;
when it is done the review opens. A review the app stops waiting for (you left the app, or the connection dropped) is still written on
the server and appears in **Reviews written** when you pull the list down. Tap a review to read it; the trash button or a swipe to the
left moves it to the trash.

## More

![The More tab](../../images/ios-more.png)

| Row | What it is |
|---|---|
| **Supplements** | your [supplement stacks](../supplements.md): add a stack (a name, its supplements with doses, the days, the time, **Logs itself**), change or delete it |
| **Kitchenware** | your [pots and boxes](../kitchenware.md) with their weights, **New piece**, **From a photo** |
| **Weighing calculator** | what the food in a pot weighs: pick the **Pot** (the list shows their photos; the picked pot's photo opens large on a tap), type what **The scale shows**, tick **With the lid**; **What is left of** and **Set what is left** move a stored recipe into that pot with that much left |
| **Stored food** | your [stored recipes](../foods/recipes.md#storage): where each is, what is left and the use-by day (in red once it is past); a tap opens the recipe |
| **Bloodwork** | your [blood tests](../bloodwork.md), described [below](#bloodwork) |
| **Body and energy** | your [body and daily energy](../settings.md#body-and-daily-energy): sex, age, height, target weight, lean body mass, the BMR equation, the activity level, the calorie limit (manual or from the target weight); **Record the weight**; the computed BMR, TDEE and limit |
| **Nutrient targets** | your minimums, maximums and upper limits, read only: *Targets are set in the web* |
| **Apple Health** | the sync with [Apple Health](apple-health.md), on iPhones that have Health |
| **Server** | the server you are logged in to |
| **Log out** | leaves the server, after asking |

### Bloodwork

**Bloodwork** lists your reports, the newest first, each with its lab, how many results it has and how many were out of
range (in red). Under them, **Markers** lists every marker you have results for; a tap shows its history: a graph of
its values with the latest reference range as dashed lines (a value outside its range is a red dot), then each report's
value and range.

A tap on a report opens it: the day and time, the lab, the note, the **Results** (a value outside its range in red; a tap
opens that marker's history) and the **Files** kept with it. A tap on a file opens it; swipe it to take it off the report
(it goes to the [Trash](../trash.md)). The **⋯** button has **Edit** and **Delete**.

The **+** button has two ways to add a report:

- **Enter by hand** opens an empty report: the **Day**, **Time of the draw** when you know it, the **Lab**, a **Note**,
  and the results. **Add a result** adds one; a tap on a result opens it: the **Marker** (picked from nomd's list,
  searchable), the **Name on the report**, the **Value** or a text such as *negative*, the **Unit** and the **Reference
  range**. With no marker picked, the name becomes [one of your own markers](../bloodwork.md#your-markers). Swipe a
  result to remove it; a result without a value or a text is left out when you **Save**.
- **Read from photos or a PDF** takes photos of the report's pages (camera, library or paste) or the lab's PDF, and a
  note for the model if you want one. **Read the report** sends them to the [language model](../language-models.md),
  which can take a few minutes. The report it read opens in the same editor, **unsaved**: check it, correct it and
  **Save**. The photos and PDFs are saved with it.

## Without a connection

When the server can't be reached (no signal, the server is off), the **Diary** keeps working. A box over the day says
**No connection to the server** and shows the day as it was last loaded on this iPhone; a day never opened here is empty, with your meals and
your water goal. These changes are kept on the iPhone and shown on the day at once, with their calories and macronutrients:

- logging a food, changing an entry (amount, portion, meal, time) and removing it;
- marking planned food as eaten, and planning it;
- skipping a meal, or planning to;
- the water, the day's note, finishing the day, and ticking a supplement stack;
- logging exercise and a measurement.

An entry not on the server yet carries a crossed-out cloud. The box counts the **Changes waiting**. They are sent in the order you made them as
soon as the server answers again: when the network comes back, when you open the app, every minute while some are waiting, or with
**Try again**. Then the diary loads the day from the server, with all its nutrients. If the server refuses a change (the day was finished
on another device meanwhile, the entry was removed there), the app tells you why and drops that change.

The **Inventory** shows the food as it was last loaded, [Shopping](#shopping) and the ticks of the [shopping list](#the-shopping-list) work without a connection, and a new [receipt](#receipts) waits on the phone; other changes of the inventory need it.

**Add food** finds only the foods logged before while there is no connection: searching the databases, the barcode scanner and the
assistant need the server. Foods, recipes, statistics and the other screens show what was loaded last where they can; changing them
needs the connection. Logging out removes what the iPhone kept, changes still waiting included.

## Leaving the app while the model works

You can switch to another app while the model answers (in **Log by words**, **Ask**, **Find with AI**, the recipe
assistant and the others). iOS cuts the app's connection in the background, but the server finishes the answer and keeps
it for a quarter of an hour: when you come back the app asks for it again and shows it. Only when you stay away longer,
or the server cannot be reached, does it say so; then send the message again.

## Unsaved changes

iOS may close the app in the background at any time, for instance while you look up a label in another app. What you
are writing is kept on the iPhone as you type, so none of it is lost: a food, a recipe, a supplement stack, a piece of
kitchenware, a diary entry, the day's note, exercise and a measurement, the conversations of **Log by words**, **Ask**
and **Find with AI** (with the proposal or the foods found), and any message written and not sent yet. Photos added and
not saved are not kept.

Open the same thing again and it comes back as you left it, under **Restored where you left off**; **Discard** throws the
changes away. A new food, supplement or recipe, and one you were changing, is also listed under **Not saved** at the
top of **Foods**: a tap continues it, a swipe to the left throws it away. **Save** and **Cancel** (or **Close**) end the
draft. When the food changed on the server meanwhile (on the web, say), its old draft does not come back over it.
Logging out removes the drafts.

## Not in the app yet

Voice logging.
