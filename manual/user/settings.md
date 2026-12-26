---
label: Settings
icon: gear
order: 740
---

# Settings

The **Settings** tab is yours alone: your body and calorie limit, the groups and warnings of the diary, the labels your foods are
drawn by, your nutrient targets and the keys for programs and devices. It has these tabs:

| Tab | What it holds |
|---|---|
| **General Settings** | the default unit, your day, [your body and daily energy](#general) |
| **Language models** | [which model answers what](#language-models) |
| **Nutrition labels** | [the labels foods are shown and entered by](#nutrition-labels) |
| **Diary** | [the diary's groups, its warnings and the prompts of its language model](#diary) |
| **Nutrient targets** | [the minimum, the maximum and the upper limit of each nutrient](#nutrient-targets) |
| **Extension Settings** | what the installed extensions let you set, a folded panel each (the [prompt history](../developer/extensions.md) extension adds **Prompt history** here, with the button **Show prompt history**: the last 20 requests sent to the models in your session, with the answers). Empty when none has settings |
| **API keys** | [keys for programs and devices](#api-keys-and-pairing-a-device) |
| **Webhooks** | [addresses told about your diary as it happens](#webhooks) |

The title has **Discard Changes** and **Save**. Nothing is stored until you press **Save**, and while you have unsaved changes the rest of
the workspace waits: *Unsaved changes - save or discard them to leave the tab.* **Discard Changes** loads what is saved again. The
**API keys** and **Webhooks** tabs are the exception: their changes happen at once.

## General

The tab **General Settings** starts with these defaults.

| Field | Meaning |
|---|---|
| **Default unit of foods** | what a food without a default portion of its own is offered in first: **Grams**, or **First portion**. It is used by the diary and by recipes |
| **Day starts at** | when your day turns over, 04:00 unless you change it: what you log before it belongs to the day before. An open diary on today and the dashboard move to the new day at that time, on the web and on the phone. |
| **Tracking starts on** | a fresh start: statistics, targets, measurements and the assistant begin on this day, and nothing before it can be changed. The diary (on the web and the phone) and its search still show the days before it as they were, closed like a finished day, so you can look up what you ate or cooked then. Clear it to count everything again |

![The General Settings tab](../images/settings-general.png)

### Body and daily energy

The **User** section tells nomd who you are, so that it can work out how much you may eat in a day.

| Field | Meaning |
|---|---|
| **Age** | in years. It grows by itself with the years that pass |
| **Sex** | **Male** or **Female**, for the equations of the basal rate |
| **Height** | in centimetres, or in feet and inches: pick the unit at the end of the field and the number is converted |
| **Weight** | read only: your latest weight and the day it was measured. The weight is not a setting but a [measurement](diary/biometrics.md), so **Enter weight** opens a small dialog (**Weight**, **Body fat**, **Save**) that records a new one |
| **Body fat** | read only, your latest measurement, if you have one |
| **Target weight** | the weight you aim for, in kg or lb (pick at the end of the field) |
| **Country of residence** | where you live. The [diary assistant](diary/chat.md#what-the-model-knows-and-what-it-never-makes-up) thinks of its foods and the way meals go there; a day spent elsewhere gets [its own country](diary/index.md#the-country-of-a-day) in the diary. The [cooking planner](inventory.md#cooking-planner) replaces what its shops do not have |
| **Lean body mass** | your own, from a DEXA scan for example; leave it empty to have it from your latest body fat or estimated. The [diary assistant](diary/chat.md#what-the-model-knows-and-what-it-never-makes-up) counts protein per kg on it when you are obese |

The **Energy** section sets the calories:

| Field | Meaning |
|---|---|
| **BMR equation** | how the basal metabolic rate (what you burn at rest) is estimated: **Mifflin-St Jeor** (the default), the original and the revised **Harris-Benedict**, **Katch-McArdle**, its **hybrid** and **Cunningham**, **Average of the equations**, or **Enter your own**. The three that work from lean body mass say *needs body fat* until you have a body fat measurement |
| **Your BMR** | your own number in kcal, for **Enter your own** |
| **Compute TDEE** | tick it to get the total daily energy expenditure: the BMR times an **Activity level**. The list goes from *Completely immobile* (×1.0) through *Sedentary* (×1.2) and *Moderately active* (×1.55) to *Extremely active* (×1.9) |
| **Activity level** | how active you are, with the factor in brackets. Above *Sedentary* it already counts your usual exercise; at *Sedentary* or below it assumes next to none, so the exercise you log is extra |
| **Exercise does not count for the calorie budget** | shown while logged exercise is extra (**Compute TDEE** off, or an activity level of *Sedentary* or below): logged exercise then does not add to what you may eat, it only adds to the deficit |
| **Automatic** | tick it to have the daily limit worked out from the target weight, see below |
| **Daily calorie limit** | the most you aim to eat, in kcal, when you set it by hand |
| **Desired deficit** or **Desired surplus** | with **Automatic**: how many kcal a day below (or above, when the target is higher than your weight) your daily energy the limit is, from 100 kcal up |

A line under the fields says what logged exercise does to your day. With **Compute TDEE** and an activity level above *Sedentary* it is *not added: the activity level already counts it*.
Otherwise exercise *is added to the day's energy*, or is *extra burn* when you ticked the box above.

The numbers are computed while you edit and nothing computed is stored, so an automatic limit always follows your latest weight:

- **BMR**, **TDEE** and **Daily calorie limit** are shown under the fields.
- **Target weight reached** says on which day you reach the target weight at this limit (*about 3 May 2027 (in 140 days)*), uses 7,700 kcal
  per kilogram, and says *not with this limit* when the limit leads away from the target. It needs a weight and a target.
- A chart shows your weight over the last year, the **Projection** to the target at this limit, and the target. A second chart,
  **BMR by equation (kcal/day)**, shows the result of every equation that can be computed, with yours marked.

![The energy section with its charts](../images/settings-energy.png)

An automatic limit needs your age, sex, height and weight, or a BMR of your own, and says so when it does not have them.
It stays ticked meanwhile, and the **Daily calorie limit** you type in holds until they are there again.

## Language models

The tab **Language models** says which [language model](language-models.md) does what for you, on the web and on the phone.

| Field | Meaning |
|---|---|
| **Default Model** | the model your requests go to. Leave it empty to use your only model, when you have just one |
| **Model for the web** | shown when you may use the [web search](administration/index.md#web-search): the model that searches the web and reads the pages when your model asks it to. Empty: your model does it itself |

Under them each feature can have a model of its own; an empty one shows the default model, which then answers:

| Field | What asks it |
|---|---|
| **Diary assistant** | the [chat about your diary](diary/chat.md) |
| **Evaluation of a day** | **Evaluate** in the diary |
| **Reviews** | the review of a week, a month or a range of days |
| **Logging from photos and words** | [Add from photos](diary/photos.md) in the diary |
| **Foods from photos** | foods made from their labels in the food lists |
| **Finding your foods** | **Find with AI** in your foods and recipes |
| **Recipe assistant** | the assistant of a [recipe](foods/recipes.md) |
| **Frying oil** | the estimate of a deep-fried recipe's crumbs and lost oil |
| **Storage of recipes** | **Gauge with AI**, how long a stored recipe keeps |
| **Estimate missing values** | the estimates of water, fiber, sugars, vitamins and minerals |
| **What to eat and cook** | [What should I eat?](inventory.md#what-should-i-eat) and [What can I cook?](inventory.md#what-can-i-cook) |
| **Cooking planner** | the [cooking planner](inventory.md#cooking-planner) |
| **Kitchenware** | pieces read from photos |
| **Bloodwork** | blood test reports read from files |

A small or local model can do the simple things and a stronger one the recipes. To give a feature the same model with other
settings (another reasoning effort, another prompt caching), **clone** the model in **Inference Providers** and change the copy.
A model that is deleted or no longer shared with you leaves its place to the default one.

## Nutrition labels

A food is drawn and entered by a **nutrition label**: the lines it has and how they are drawn. Two are built in, **Europe** (energy in kJ and kcal,
fat, saturates, carbohydrate, sugars, fibre, protein, salt) and **USA** (*Nutrition Facts*). You can change them, reset them and make labels
of your own with any nutrients. Which one a food is shown by is picked on the food itself,
see [Custom foods](foods/custom-foods.md#the-nutrition-label).

![The Nutrition labels tab](../images/settings-labels.png)

- **Nutrition label** picks the label to edit. **New label** makes a copy of the one shown, named *New label*, to be changed.
- **Name** and **Drawn as** (**Europe** or **USA**) belong to a label of yours. A built-in label has a fixed name and style.
- Each line is a nutrient. Pick it in the line's list, **indent** it (*part of the line above*, drawn under it as *of which sugars*) or **outdent** it,
  move it up or down, or remove it. **Add line** adds the first nutrient the label does not have yet.
- Next to the lines is a **preview** of the label.
- **Delete** removes a label of yours. **Reset to default** brings a changed built-in label back.

Salt is a line of its own and is stored as sodium. Only the labels you changed or made are stored.

## Diary

![The Diary tab](../images/settings-diary.png)

**Diary groups** are the groups of the [diary](diary/index.md) in the order they are shown: *Breakfast*, *Lunch*... Rename one by typing, move it
with the arrows, remove it with the bin, and **Add a group** adds a new one. **Biometrics** is always first and **Other** always last. The entries of a
group you remove show in **Other**, and renaming a group keeps its entries.

**Warnings** make the diary's bars warn: the **Energy** as a percentage of the day's budget, then the macronutrients. In **Warn below**
and **Warn above** type a limit; leave a field empty for no limit.

With **Macronutrient targets from the energy budget** ticked (the default), **Protein**, **Carbohydrates** and **Fat** are shares of
the day's budget in percent (20, 50 and 30 to begin with); they must add up to 100 %, and the line under them says what they make.
**Tolerance ±** (5 points) is how far a day may be off: with protein at 20 % a bar warns above 25 % of the budget, and below 15 %
once the day is finished. Fiber is 14 g per 1000 kcal. Unticked, you set **Protein**, **Carbs**, **Fat** and **Fiber** in grams
instead, without a target.

**Water** has the **Water goal** in millilitres a day and the **Size of a glass** the diary's water button adds (250 ml if empty). Leave the goal
empty and it is recommended from your body, as the grey number in the field shows: 33 ml for each kilogram of your latest weight, from your height when
you have no weight, else from your sex. Type a number to set your own. See [Water](diary/index.md#water).

**Language model** starts with **Your instructions to the assistant**: what the model should always know or do, in your own words
(for example *I am vegetarian*, *I train for a marathon*, *answer briefly*). They are added to the system prompt of the diary (the
chat and the evaluation) and of the reviews, after nomd's rules, so they can't override those rules (for example, nomd never
invents nutrient values). They are kept apart from the prompts, so they stay when a new version of nomd brings new built-in
prompts. Leave the field empty for none.

![The Language model part of Settings → Diary: your instructions to the assistant above the prompts](../images/settings-diary-assistant.png)

Below them are the prompts of the language model that works on your diary. Leave a field empty to use the built-in prompt,
shown grey in the field:

| Prompt | What it is |
|---|---|
| **System prompt** | describes your day to the model: you, the day's totals, its food, measurements and exercise, your targets |
| **Evaluation prompt** | what the **Evaluate** button asks the model |
| **Prompt of logging from photos** | for [logging from photos](diary/photos.md) |
| **Prompt of foods from photos** | for [foods from photos](foods/custom-foods.md#foods-from-photos) |
| **System prompt of reviews** | describes you and the period to the model writing a [review](statistics.md#reviews) |
| **Review request prompt** | what **Review** asks the model, with the period and your question |
| **"What should I eat?" prompt** | the day and the food at home, for [suggestions of meals](inventory.md#what-should-i-eat) |
| **"What can I cook?" prompt** | your recipes against the food at home, for [picking one](inventory.md#what-can-i-cook) |
| **Cooking planner's prompt** | how the [cooking planner](inventory.md#cooking-planner) works with you |

A prompt is a template with `{{variables}}` that are filled in from your day, for example `{{weight}}`, `{{water}}` or `{{dayOverview}}`. The hint of each field lists the variables and
can write the built-in text into the field for you to change. `{{customInstructions}}` is your instructions: a prompt of your own
includes them only where it says so. A prompt that is not a valid template is not saved: *A prompt of the diary's language model is
not a valid template: see Diary.*

## Nutrient targets

The minimum and the maximum you aim for every day for each nutrient, and the tolerable **upper limit** of it. Energy is not here: its budget is the
[daily calorie limit](#body-and-daily-energy).

![The Nutrient targets tab](../images/settings-targets.png)

Type in the field **Nutrient** to find one, tick **Only those set** to show what you have already filled in. Each line has a
**Minimum**, a **Maximum** and an **Upper limit**, in the nutrient's unit. The diary shows your totals against them, and it warns
*Above the upper limit* when your food and [supplements](supplements.md#upper-limits) together pass an upper limit. nomd does not fill in recommended
intakes for you: enter the ones that are right for you.

### My nutrients

Above the targets, **My nutrients** holds the nutrients you track for yourself that nomd's list lacks: hyaluronic acid, collagen
or whatever your supplements list. **Add a nutrient** asks for its **Name**, its **Unit** (g, mg, µg or IU; it cannot be changed
once the nutrient exists) and, if you like, a **Minimum**, a **Maximum** and an **Upper limit**. The pencil changes one, the bin
moves it to the [trash](trash.md): its values stay on your foods and count again when you restore it. Nobody else sees your
nutrients.

A nutrient of yours appears at the end of **Other nutrients** on your foods and supplements, where you fill in its value
([Other nutrients](foods/custom-foods.md#other-nutrients)). The diary sums it like any other, shows a bar for it when it has a
minimum or a maximum, and warns when the day passes its upper limit. The values belong to your own foods: a food of the database
gets one once you make your [own version](foods/food-database.md) of it. A recipe sums them from its ingredients.

## API keys and pairing a device

Programs, scripts and the [phone app](phone/index.md) use nomd through its HTTP API, as you. This tab is where you give them access.

![The API keys tab](../images/settings-api-keys.png)

- **New API key** makes a key for a program. Give it a **Name**, pick its **Access** (**Read**, **Write**, and for administrators the installation updates and the extensions) and
  how long it lives in **Expires after (days)**; empty means never. The key is shown **once**: copy it at once, it cannot be shown again.
  A program sends it as the header `Authorization: Bearer <key>`.
- **Pair a device** logs the [iPhone app](phone/ios.md) in without typing: it shows a QR code that the phone's camera, or the app's own scanner, reads.
  Keep the window open until it says the device is connected.
- **Connect a device** is the same for a device that shows a code (like `WDJB-MJHT`): type it and approve.
- An AI agent's app that you [connect](agents.md) is listed here too, by its name.
- The table lists your keys and devices with their **Name**, a start of the **Key**, the **Access**, and when each was **Created**, **Expires** and was **Last used**.
  The pencil changes a key, **Revoke** (the bin) takes access away from a key or a device.

![The Pair a device dialog](../images/settings-pair-device.png)

In **Pair a device**, the field **Address of this server for the device** is what the phone will connect to: an address it can reach, on your network
(`http://192.168.1.5:8080`) or from outside. An address of this computer's own (`localhost`) cannot be reached from a phone, and the dialog says so.

An administrator decides whether keys and the device login are offered at all, and who may use the API (see [Administration](administration/index.md#api-access)); when they
are not, this tab says it instead of the buttons.

## Webhooks

A webhook tells another program what happens in your diary as it happens, instead of that program asking nomd again and again: an
assistant such as Joi, a notification service, a script of yours. nomd sends each event to the webhook's address as a short JSON
message, signed with the webhook's secret, whether you logged the food on the web, on the phone, through the API or through an
agent.

- **Add webhook** asks for a **Name**, the **Address (URL)** (`http://` or `https://`), whether it is **On**, and the **Events** it
  wants. The secret is shown **once** after saving: copy it into the receiving program, which uses it to check that a message
  really comes from your nomd.
- The events: a food logged, an entry changed or deleted, the day finished, the evaluation of a finished day written, the evaluation of a day not finished yet written, the calorie budget
  passed (once a day), the macronutrients and the water (drunk and in your food, as in the diary) still below their targets at an hour you set (20:00 unless you change it), nothing logged
  yet at an hour you set (14:00), a measurement recorded (a private body photo never, and never a photo itself), a summary of
  the week before once your week starts (with its cheat meals), and a [cheat meal](diary/index.md#a-cheat-meal) set, taken
  back or repaid early. The food of a cheat meal's day says so, and the finished day and the passed budget carry the cheat
  meal that concerns the day: a receiver can tell eating over the budget on purpose from a lapse.
- In the table, the paper plane is **Send test** (a test message, sent at once, and you are told whether it arrived), the pencil
  changes a webhook, the key gives it a **New secret** (the old one stops working at once) and the bin deletes it.
- **Recent deliveries** shows the selected webhook's last messages: when, which event, whether it was **Delivered**, is still
  **Waiting** or **Failed**, the answer's code, the attempts and the problem. A receiver that is down gets the message again after
  1 minute, 5 and 30 minutes, 2 and 12 hours; after that it is given up.

A message about a change made through the API or by an agent says which key made it. A program that logs food with its own key
(Joi does) can use that to ignore its own changes and hear only of the others'. Give such a program a key of its own in **API keys**:
a device's login changes its key every time it is renewed.

Webhooks need the administrator's permission for messages to your addresses (see [Administration](administration/index.md)); without
it the tab says so. Addresses on the server's own machine or your home network (`192.168.…`, `localhost`) are called only when that
permission allows local addresses; otherwise only addresses on the internet are. The message format is in the
[developer guide](../developer/api.md#webhooks).
