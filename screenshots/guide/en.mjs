// The English text of the printed guide to the iPhone app (guide/build.mjs explains the marks). guide/sk.mjs has the same pages in Slovak.
export default {
  title: 'nomd on the iPhone',
  subtitle: 'A guide to the app, step by step',
  edition: 'The people, foods and values in the pictures are made up.',
  contents: 'Contents',
  cover: ['foods', 'diary', 'inventory'],
  pages: [
    { chapter: 'First steps', title: 'What nomd is', layout: 'side', figs: [{ img: 'login', cap: 'The first screen: connecting to the server' }], text: `
      nomd is your food diary. You write down what you eat, and the app adds up the calories, protein, carbohydrates, fat, vitamins and minerals. It also keeps your recipes, the food you have at home and your measurements.
      Your data is kept on **your own server**, not in the phone. You see the same diary on the web, on a tablet and on the iPhone.
      ## Installing the app
      1. Install **TestFlight** from the App Store.
      2. Open the invitation you were sent and tap **Accept**, then **Install**.
      3. The app **nomd** appears on the home screen.
      TestFlight tells you about new versions. Turn on automatic updates there and you don't have to think about it.
      ## Logging in
      1. The easiest way is the QR code: on the computer open nomd, then **Settings → API keys → Pair a device**.
      2. On the phone tap {{Scan the server's QR code}} and point the camera at it.
      Without the code, fill in the {{Server}}, {{Login}} and {{Password}} and tap {{Log in}}. The phone remembers you, so you do this only once.` },
    { title: 'Finding your way around', layout: 'side', figs: [{ img: 'diary', marks: [[1, 17, 88.6], [2, 33, 88.6], [3, 49.5, 88.6], [4, 66.5, 88.6], [5, 83.3, 88.6], [6, 16.3, 14], [7, 49.5, 14], [8, 83.3, 14]] }], text: `
      The five buttons at the bottom switch between the parts of the app:
      - (1) {{Diary}}: what you ate today and on other days
      - (2) {{Foods}}: your foods, recipes and supplements
      - (3) {{Inventory}}: food at home, shopping and receipts
      - (4) {{Statistics}}: charts, averages and reviews
      - (5) {{More}}: kitchenware, blood tests, sharing and settings
      At the top of the diary:
      - (6) the arrows go to the day before and the day after
      - (7) tap the day's name to open the calendar
      - (8) the magnifying glass searches the diary, and **+** adds something
      ## Good to know
      - A red number on a button means something waits for you there.
      - Pull a list down with your finger to load it again.
      - Swipe a row to the left or right to see what you can do with it.
      - Where you type a number you can also type a calculation, such as *144/30* or *3×60*.` },
    { chapter: 'The diary', title: 'Your day at a glance', layout: 'side', figs: [{ img: 'diary', marks: [[1, 34, 22], [2, 53, 25], [3, 50, 39.2], [4, 50, 47.4], [5, 25.3, 59.3], [6, 45, 67.9]] }], text: `
      The first box says how the day is going:
      - (1) how many calories are **left** today
      - (2) what you have eaten, what you burned by exercise, and the day's budget
      - (3) protein, carbohydrates, fat and fiber against their targets; orange means outside the target
      ## Water
      - (4) what you drank against the day's goal; the lighter part of the bar is the water in your food
      - (5) tap **+250 ml** for each glass; **−** takes one off, the arrow offers other sizes, and the pencil sets the exact amount
      The goal is recommended for your body. You can set your own under {{More}} → {{Body and daily energy}}.
      ## Meals
      (6) Below are the day's meals, each with its weight and calories, and with its foods under it.
      ! A new day starts at four in the morning, so a late snack still belongs to the evening before.` },
    { title: 'Adding food', figs: [
      { img: 'diary-add', cap: '**1.** Tap {{Add food}} under a meal. Foods you had recently are listed first.' },
      { img: 'diary-add-search', cap: '**2.** Type a name. Your own foods come first, then the food databases.' },
      { img: 'diary-amount', cap: '**3.** Set the amount and the unit, then tap {{Log}}.' }], text: `
      This is what you will do most often. It takes three steps:`, after: `
      - **Amount and unit:** choose grams or a portion, such as *1 pot* or *1 slice*. The calories under it change as you type.
      - **Food at home:** if you have the food in the inventory, tap *½ package* or *1 package*. {{Take from the inventory}} then takes it off your supplies.
      - **Planned food:** turn on {{Planned}} for something you mean to eat later. On days to come it is always on.` },
    { title: 'Scanning a barcode', layout: 'side', figs: [{ img: 'diary-plus', cap: 'The **+** menu at the top of the diary' }], text: `
      For packaged food the barcode is quicker than typing.
      1. Tap {{Add food}}.
      2. Tap the barcode button beside the search field.
      3. Point the camera at the code. The food comes up by itself.
      4. Check the amount and tap {{Log}}.
      If nobody knows the code, the app says so. You can then search by name, or make the food from photos of its label (see *A new food*).
      ## The + menu
      The **+** at the top of the diary has everything you can add to the day:
      - {{Add food}}
      - {{Log by words or photos}}
      - {{Add exercise}}
      - {{Add a measurement}}
      ! The first time, the iPhone asks whether nomd may use the camera. Allow it: scanning and photos don't work without it.` },
    { title: 'Changing, moving and deleting', figs: [
      { img: 'diary-entry', cap: 'Tap a food in the diary to change it.' },
      { img: 'diary-swipe-left', cap: 'Swipe left: {{Move}} or {{Delete}}.' },
      { img: 'diary-swipe-right', cap: 'Swipe right: {{Copy}}, {{Group}}, and {{Eaten}} for planned food.' }], text: `
      Nothing is final: every row of the diary can be corrected later.`, after: `
      - **A tap** opens the entry: change the amount, the meal or the time, then {{Save}}. {{Replace food…}} puts another food in its place and keeps the weight.
      - **Hold a row** and drag it to put it elsewhere, also into another meal.
      - **Planned food** is written in italics. When you have eaten it, swipe right and tap {{Eaten}}.` },
    { title: 'Whole meals', layout: 'side', figs: [{ img: 'diary-meal-menu', cap: 'The menu of a meal' }], text: `
      The round button with three dots beside a meal's name works with the whole meal at once.
      - {{Copy the meal to}}: copies it into another meal or to another day ({{Another day…}}). Handy when you have the same breakfast every day.
      - {{Copy to today}}: on an older day, brings its meal to today.
      - {{Share…}}: offers the meal to another person on your server.
      ## Skipping a meal
      On an empty meal the same button has {{Skip the meal}} and {{Plan to skip the meal}}. nomd then knows you skipped it on purpose and did not just forget to write it down.
      ## Groups of foods
      Foods that belong together, such as a salad, can be one group:
      1. Swipe one of them to the right and tap {{Group}}.
      2. Tick the others and write a name, for example *Salad*.
      3. Tap {{Save}}.
      The group shows its own total. Tap it to rename it or to {{Disband the group}}.` },
    { title: 'Logging by words or photos', layout: 'side', figs: [{ img: 'diary-words', cap: 'A message and the proposal made from it' }], text: `
      Instead of searching, just say what you ate. An assistant (artificial intelligence) finds the foods for you.
      1. Tap **+** and {{Log by words or photos}}.
      2. Write, for example, *2 eggs, a slice of bread with butter and a coffee*, or take a photo of the plate, the package or the kitchen scale.
      3. Send it with the arrow.
      4. Look over the {{Proposal}}. Tap a row to {{Change the amount}} or {{Remove}} it.
      5. Tap the button under the proposal to log it.
      **Nothing is logged before you confirm it.** If something is wrong, write it to the assistant: *the coffee was without milk*.
      ! From a photo the assistant only estimates the amount. For an exact number put the food on a kitchen scale and photograph the display too.
      You can switch to another app while it thinks. The answer waits for you when you come back.` },
    { title: 'Supplements, exercise and measurements', figs: [
      { img: 'diary-lower', cap: 'Exercise and measurements of the day' },
      { img: 'diary-exercise', cap: 'Search for the activity by name.' },
      { img: 'diary-measurement', cap: 'Pick the measurement and type its value.' }], text: `
      They are in the diary below the meals. Scroll down to see them.`, after: `
      - **{{Supplements}}:** turn on the switch when you have taken them. You set up what belongs together under {{More}} → {{Supplements}}.
      - **{{Add exercise}}:** pick the activity and type the minutes. Leave the energy empty and it is worked out from your weight.
      - **{{Add a measurement}}:** weight, body fat, blood pressure and more. A photo of your body can be kept as a {{Private}} one.
      ! Do you have a watch or a smart scale? Turn on {{Apple Health}} under {{More}} and they come in by themselves.` },
    { title: 'Notes, evaluation and questions', figs: [
      { img: 'diary-notes', cap: 'The end of the diary' },
      { img: 'diary-evaluation', cap: 'An evaluated day' },
      { img: 'diary-ask', cap: 'A question about the diary' }], text: `
      At the end of the day's page you can write a note, or let the assistant look at the day.`, after: `
      - {{Write a note}}: anything you want to remember about the day.
      - {{Evaluate the day}}: a short assessment of what you ate, with suggestions.
      - {{My opinion for the evaluator}}: tell it what it should take into account, for example that you were ill.
      - {{Ask about the diary}}: ask in your own words, such as *What gives me the most protein today?*
      - {{What should I eat?}}: ideas from the food you have at home.
      ! The assistant can be wrong. It is no doctor: talk to one about your health.` },
    { title: 'Finishing a day, holiday and cheat meal', layout: 'side', figs: [{ img: 'diary-holiday', cap: 'A holiday: the budget rose to what you burn.' }], text: `
      These are the last buttons on the day's page.
      ## Finish the day
      {{Finish the day}} says that everything is written down. The day then cannot be changed by mistake; {{Reopen the day}} unlocks it. Averages and reviews are more exact with finished days.
      ## Holiday
      {{Holiday}} raises the day's budget to what you burn in a day, so you keep your weight instead of losing. Mark each day, also ahead. {{Take back the holiday}} cancels it.
      ## Cheat meal
      {{Cheat meal}} is for a birthday or a dinner out. What you eat over the budget is spread over the next 7 days, whose budgets are a little lower. {{Repay early}} takes more off one day.
      ## Save calories
      Calories left on a finished day? {{Save calories}} moves them to the next day. It works only for today and yesterday, and not two days in a row.` },
    { title: 'Finding an older day', figs: [
      { img: 'diary-calendar', cap: 'Tap the day at the top, pick another one and tap {{Open}}.' },
      { img: 'diary-search', cap: 'Search: when did I have it last?' }], text: `
      **By date:** tap the day's name at the top of the diary. {{Today}} in the calendar brings you back.
      **By food:** tap the magnifying glass and write a word from its name, then {{Search}}. You can narrow it down by date, meal or calories. Tap a result to open its day.` },
    { chapter: 'Foods and recipes', title: 'Your foods', figs: [
      { img: 'foods', cap: 'Your own foods' },
      { img: 'foods-page', cap: 'The page of a food' },
      { img: 'foods-all', cap: 'All foods, the databases too' }], text: `
      {{Foods}} has your own foods, {{Recipes}} and {{Supplements}}. The switch at the top changes between them. Pull the list down a little for a field that filters it.`, after: `
      - **Tap a food** for its page: all nutrients, portions, photos and notes. {{Log}} writes it into the diary.
      - **The magnifying glass at the top left** opens {{All foods}}, where you search the food databases as well.
      - **The search menu beside it** has {{Advanced search}} and {{Find with AI}}: describe what you are looking for.
      - **The arrows** sort the list, for example by name, energy or the newest.` },
    { title: 'A new food', figs: [
      { img: 'foods-plus', cap: 'The **+** menu in Foods' },
      { img: 'foods-new', cap: 'A food filled in by hand' }], text: `
      When a product is nowhere to be found, make it yourself: tap **+** in {{Foods}}.
      ## From photos of the label (easier)
      1. Choose {{Foods from label photos}}.
      2. Take a photo of the front and one of the nutrition table.
      3. Send them. The assistant fills the food in; compare the numbers with the package.
      ## By hand
      1. Choose {{New food}} and write its {{Name}}.
      2. Copy the values from the label. They are for 100 g.
      3. {{Add a portion}}, for example *1 slice* with its grams, and tap {{Save}}.
      ! Leave a value empty when the label does not have it. Empty means *not known*, which is not the same as 0.` },
    { title: 'Recipes', figs: [
      { img: 'recipes', cap: 'Your recipes' },
      { img: 'recipe-page', cap: 'The page of a recipe' },
      { img: 'recipe-edit', cap: 'Changing the ingredients' }], text: `
      A recipe adds up its ingredients, so you don't have to log each of them every time.`, after: `
      1. In {{Foods}} tap **+** and {{New recipe}}, and write its name.
      2. Tap {{Add an ingredient}}, find the food and set its amount. Repeat for the others.
      3. Weigh the finished dish and write it as the {{Final weight}}. Water boils off, so this makes your portions exact.
      4. Tap {{Save}}.
      {{Weighed in a pot}} takes the weight of the pot off for you. For fried food turn on {{Deep fried}}; the oil it took in is counted.` },
    { title: 'The recipe assistant', layout: 'side', figs: [{ img: 'recipe-assistant', cap: 'The assistant changed the recipe as asked.' }], text: `
      The assistant writes the recipe while you cook.
      1. Open a recipe, or a new one, and tap {{Assistant}} at the top.
      2. Write what goes in: *200 g of rice, 2 onions, a spoon of oil*. A photo of the kitchen scale or of a recipe in a book works too.
      3. It fills in the ingredients and says what it did.
      4. Tap {{Done}}, check the recipe and {{Save}} it.
      It changes only what you ask for, and nothing is kept until you save the recipe.
      ## What it can do
      - add, change and remove ingredients
      - set the final weight and the portions
      - use another recipe of yours as an ingredient
      - make a new food from a photo of its label` },
    { title: 'Storing what you cooked', figs: [
      { img: 'recipe-storage', cap: 'Storage on a recipe\'s page' },
      { img: 'more-stored', cap: 'All stored food, under {{More}}' }], text: `
      Did you cook for several days? Let nomd watch what is left and how long it keeps.
      1. Open the recipe, find {{Storage}} and tap {{Store}}.
      2. Choose the {{Container}} and where it is {{Kept in}}.
      3. Set how long it {{Keeps for}}, or ask with {{Gauge with AI}}.
      Each portion you log is taken off. {{Weigh what is left}} is for eating straight from the pot: put it on the scale, and nomd works out how much you ate.
      When it is gone, turn on {{Eaten up}} at the top of the recipe's page; when you had to throw it out, tap {{Thrown away}}. The recipe itself stays.` },
    { chapter: 'Food at home', title: 'The inventory', figs: [
      { img: 'inventory', cap: 'What you can do, and below it your food' },
      { img: 'inventory-list', cap: 'Food by place, with its dates' },
      { img: 'inventory-item', cap: 'The page of a food' }], text: `
      {{Inventory}} knows what you have in the fridge, the freezer and the pantry, and what should be eaten first.`, after: `
      - **Tap a food** for what you can do: {{Open a package}}, {{Take some}}, {{Move}}, {{Ran out}} or {{Throw away}}.
      - **+** adds one thing by hand. Shopping and receipts add everything at once (next pages).
      - **The button with three lines** filters and sorts the list, for example {{By date}}.
      - **{{Remind me}}** sends a notification in the morning when a food is about to end.
      It doesn't have to be perfect. Correct a food when you notice that it differs from what is on the shelf.` },
    { title: 'Shopping', figs: [
      { img: 'inventory-list-shop', cap: 'The shopping list' },
      { img: 'inventory-shopping', crop: [33.5, 100], cap: 'The basket while shopping. The camera\'s picture is above it.' }], text: `
      ## The shopping list
      {{Shopping list}} holds what you want to buy. **+** adds a food or just words. What is missing for a planned recipe comes there by itself. Tap a row to tick it; this works without a signal too.
      ## Scanning in the shop
      1. In {{Inventory}} tap {{Shopping}}. The camera opens.
      2. Point it at one product after another. The phone buzzes and the product is in the basket. The same product again counts one more.
      3. **−** and **+** correct the number. For fruit and vegetables use {{Loose goods}}.
      4. Tap {{Shopping done}}.
      When nobody knows a product, the app asks you to photograph its {{Front}}, {{Nutrition table}} and {{Date}}. The assistant reads them later.` },
    { title: 'Putting the shopping away', layout: 'side', figs: [{ img: 'inventory-put', cap: 'What waits to be put away' }], text: `
      After shopping, your food waits under {{To put away}}. The number beside it says how much there is. Chilled and frozen food is first.
      1. Open {{Inventory}} → {{To put away}}.
      2. Choose the {{Place}} of each food: fridge, freezer or pantry.
      3. Set the {{Date}} from the package, if there is one.
      4. Tap {{Put away}}.
      ## Quicker
      - {{Read dates from photos}}: photograph the dates of several packages at once, then check what was read.
      - {{Put away all with a place}}: when the places are already right.
      - {{Check and confirm}}: for a product read from your photos.
      nomd remembers where you put a food, and offers the same place the next time.` },
    { title: 'Receipts', figs: [
      { img: 'inventory-receipts', cap: 'Your receipts' },
      { img: 'inventory-receipt', cap: 'What was read from one' }], text: `
      Didn't scan in the shop? A photo of the receipt will do.
      1. Tap {{Inventory}} → {{Receipts}} → {{Add a receipt}}.
      2. Take a photo of it. A long receipt can have several photos, from top to bottom.
      3. Tap {{Send}}. It is read on the server, so you can close the app.
      4. Open it and look over the lines. Tap a line to correct it, or the circle before it to leave it out.
      5. Tap {{Add to the inventory}}.
      Food you scanned in the shop is not added twice: it only gets its price. When you correct what a line means, nomd remembers it for the next receipt.` },
    { title: 'What to eat and what to cook', figs: [
      { img: 'inventory-eat', cap: '{{What should I eat?}}' },
      { img: 'inventory-cook', cap: '{{What can I cook?}}' },
      { img: 'inventory-planner', cap: '{{Cooking planner}}' }], text: `
      Three helpers at the top of the inventory start from the food you have at home.`, after: `
      - **{{What should I eat?}}** suggests something for now, first what ends soonest. {{Plan it}} or {{Eaten}} puts it into the diary.
      - **{{What can I cook?}}** goes through your recipes and shows how many of their ingredients you have.
      - **{{Cooking planner}}** is a conversation. Say what you feel like, tap the answers to its questions, and look at the dish it proposes. {{Confirm}} plans it and puts what is missing on the shopping list.` },
    { title: 'You cooked it', figs: [
      { img: 'recipe-home', cap: 'What of the recipe is at home' },
      { img: 'recipe-cooked', cap: 'What cooking takes off the inventory' }], text: `
      On a recipe's page the section {{At home}} says which ingredients you have, which are {{Missing}}, and of which there is not enough.
      1. When you have cooked the dish, tap {{Cooked}}.
      2. Look over what will be taken off the inventory. Used something else instead? Choose it with {{Something else at home}}.
      3. Tap {{Cooked}} at the top. The food is taken off.
      {{Plan to cook}} is for a dish on another day: it shows on that day in the diary, and what is missing goes on the shopping list.
      Did you tap it by mistake? {{Undo}} on the recipe's page puts everything back.` },
    { chapter: 'How you are doing', title: 'Statistics', figs: [
      { img: 'statistics', cap: 'Streaks and the chart of a nutrient' },
      { img: 'statistics-trend', cap: 'Your weight and its trend' },
      { img: 'statistics-gaps', cap: 'What you eat too little of' }], text: `
      {{Statistics}} shows the {{Week}}, {{Month}}, {{3 months}} or {{Year}}. Choose at the top.`, after: `
      - **The chart** shows energy, or any other {{Nutrient}} you pick, with your daily average.
      - **{{Weight trend}}** smooths out the daily ups and downs. Follow the trend, not a single weighing.
      - **{{Nutrient gaps}}** lists the vitamins and minerals you were short of, and which of the foods you already eat would help.
      - **{{Thrown away}}** at the end says what food went to waste.` },
    { title: 'Reviews', layout: 'side', figs: [{ img: 'statistics-review', cap: 'A review of a week' }], text: `
      A review is a longer assessment of a week, a month or any days you choose, written by the assistant.
      1. In {{Statistics}} tap {{Reviews}}.
      2. Pick the {{Period}}, and a day in it.
      3. You can add what it should look at, for example *Do I eat enough vegetables?*
      4. Tap {{Review}}.
      It takes a few minutes. You can leave the app; the review is then under {{Reviews written}}. Pull the list down if you don't see it.
      ## What is in it
      - how the days went against your budget
      - your usual meals
      - how it compares with the weeks before
      - goals for the next week
      ! Reviews are only as good as the diary. Days with a missing meal make the averages too low.` },
    { chapter: 'More', title: 'The More tab', layout: 'side', figs: [{ img: 'more' }], text: `
      What you need less often is under {{More}}:
      - {{Supplements}}: what you take together, and when
      - {{Kitchenware}}: your pots and boxes with their weights
      - {{Weighing calculator}}: food weighed in a pot
      - {{Stored food}}: what you cooked and stored
      - {{Bloodwork}}: results of your blood tests
      - {{Sharing}}: foods and recipes from others, and yours for them
      - {{Body and daily energy}}: height, target weight, activity and the calorie limit
      - {{Nutrient targets}}: your minimums and maximums
      - {{Apple Health}}: measurements from a watch or a scale
      - {{Log out}}: disconnects this phone from the server
      Some things are set up only on the web: the nutrient targets, the names of the meals, and the assistant.` },
    { title: 'Supplements you take regularly', figs: [
      { img: 'more-stacks', cap: 'Your supplements by time' },
      { img: 'more-stack', cap: 'What is in one, and when' }], text: `
      Vitamins and other supplements you take together are one item, for example *Morning*. In the diary you then turn on a single switch.
      1. First make the supplements in {{Foods}}: **+** → {{New supplement}}. Copy the values from the package.
      2. Open {{More}} → {{Supplements}} and tap **+**.
      3. Write a name, add the supplements and set how many of each.
      4. Choose the {{Days}} and the {{Time}}, and tap {{Save}}.
      With {{Logs itself}} on, it is written into the diary every such day without you. Use it only for what you never forget.` },
    { title: 'Kitchenware and weighing', figs: [
      { img: 'more-kitchenware', cap: 'Your pots and boxes' },
      { img: 'more-piece', cap: 'One pot: its weight and its lid' },
      { img: 'more-weighing', cap: 'The calculator takes the pot off.' }], text: `
      Save the weights of your empty pots once, and you never have to empty one to weigh what is in it.`, after: `
      1. Open {{More}} → {{Kitchenware}}, tap **+** and {{New piece}}. Write its name, its {{Empty weight}} and its {{Lid weight}}.
      2. To weigh food, open the {{Weighing calculator}} and pick the {{Pot}}.
      3. Put the pot with the food on the scale and type what {{The scale shows}}. Turn on {{With the lid}} if the lid is on.
      The app shows how much the food itself weighs. The same calculator is in the recipe editor under {{Weighed in a pot}}.` },
    { title: 'Blood tests', figs: [
      { img: 'more-bloodwork', cap: 'Reports and markers' },
      { img: 'more-marker', cap: 'How one marker changed' }], text: `
      {{Bloodwork}} keeps your lab results together. Values outside the lab's range are red.
      1. Tap **+**.
      2. {{Read from photos or a PDF}}: photograph the report or pick the lab's PDF. Compare what was read with the paper, then {{Save}}.
      3. Or {{Enter by hand}}: the day, the lab, and {{Add a result}} for each value.
      Tap a marker to see all its values in a chart. The dashed lines are the lab's range.
      ! nomd only keeps the results. What they mean is for your doctor to say.` },
    { title: 'Sharing with others', figs: [
      { img: 'more-sharing', cap: 'Offers for you, and what you shared' },
      { img: 'more-offer', cap: 'An offer from another person' },
      { img: 'more-share', cap: 'Offering a food of yours' }], text: `
      People on the same server can give each other foods, recipes and meals.`, after: `
      - **To offer something,** open the food or recipe and tap {{Share…}} at the bottom. Write the other person's login name and tap {{Offer}}.
      - **When someone offers you something,** a number shows on {{More}}. Open {{Sharing}}, tap the offer, and choose {{Accept}} or {{Decline}}.
      - **What you accept is your own copy.** Change it as you like; the other person's stays as it was.
      - **When they improve it,** they can send an update. {{Update mine}} replaces your copy, {{Add as new}} keeps both.` },
    { title: 'Your body and calorie limit', figs: [
      { img: 'more-body', cap: 'What nomd knows about you' },
      { img: 'more-body-limit', cap: 'What it works out from it' }], text: `
      The day's budget comes from these numbers, so fill them in first: {{More}} → {{Body and daily energy}}.
      1. Set {{Sex}}, {{Age}} and {{Height}}, and tap {{Record the weight}}.
      2. Choose the {{Activity}} that fits an ordinary day.
      3. Write your {{Target weight}} and turn on {{Limit from the target weight}}, or type your own {{Daily limit}}.
      4. Tap {{Save}}.
      Under {{Computed}} is what your body burns at rest ({{BMR}}), what it burns in a whole day ({{TDEE}}), your limit, and when you would reach the target.` },
    { title: 'Targets and Apple Health', figs: [
      { img: 'more-targets', cap: 'Your nutrient targets' },
      { img: 'more-health', cap: 'The sync with Apple Health' }], text: `
      **{{Nutrient targets}}** shows your minimums and maximums for the day. You change them on the web.
      **{{Apple Health}}** brings in weight, sleep, heart rate and workouts, also from a watch or a scale that writes to the Health app.
      1. Open {{More}} → {{Apple Health}} and turn on {{Sync with Apple Health}}.
      2. The iPhone asks what nomd may read. Allow what you want in the diary.
      3. {{Sync now}} loads it at once; later it happens by itself.
      {{Write nutrition to Health}} works the other way: other apps can then see what you ate.` },
    { chapter: 'When something goes wrong', title: 'Without a signal, and other help', layout: 'text', text: `
      ## No connection to the server
      The diary keeps working. A box at the top says {{No connection to the server}}, and what you write is kept in the phone and sent later. You can log foods you had before, water, exercise, measurements and notes. The shopping list and scanning in the shop work too.
      Searching the food databases, the assistant, and changing foods and recipes need the connection. **Do not log out while changes are waiting:** they would be lost.
      ## The app was closed while I was writing
      Open the same thing again. Your text is there, marked {{Restored where you left off}}. Unfinished foods and recipes are also at the top of {{Foods}} under {{Not saved}}. Photos you had not sent yet are not kept.
      ## I deleted something by mistake
      Deleted foods and entries go to the trash. You can bring them back on the web, under **Trash**.
      ## The day cannot be changed
      It is finished. Tap {{Reopen the day}} at the end of its page.
      ## A food shows no calories
      Its values are not known. Open it, tap {{Change}} and fill them in from the package, or use another food.
      ## The assistant does not answer
      It needs the server and the connection. Try {{Try again}}, or log the food by searching for it. If it lasts, tell the person who runs your server.
      ## I have a new phone
      Install the app through TestFlight and log in again. Your diary is on the server, so nothing is lost.
      ## The camera does not work
      Open the iPhone's **Settings → Apps → nomd** and turn on **Camera**.` },
  ],
};
