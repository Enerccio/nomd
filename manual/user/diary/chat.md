---
label: Chat and evaluation
icon: comment-discussion
order: 880
---

# Chat and evaluation

With a language model connected, the diary can do two things with your day: **evaluate** it, and **answer questions** about it in
a chat. Both are on the Diary page. Neither needs any setup beyond a model.

!!!info The chat answers, it does not log
The **Diary assistant** reads your diary and talks about it. It does not add, change or delete entries. To log food from words (a
description such as "half a pizza margherita and a can of cola"), or from photos, use **Add from photos**: see
[Logging from photos](photos.md). It can propose changes of your [inventory](../inventory.md#telling-the-assistant), which you confirm. That window takes a description without any photo, shows the entries the model proposes, and
adds them only when you say so.
!!!

## Which model answers

The chat asks the model of **Diary assistant** and the evaluation the model of **Evaluation of a day** in
[Settings → Language models](../settings.md#language-models); without one, your **Default Model** there, or your only model when
you have just one. Models are added in the **Inference Providers** tab, see [Language models](../language-models.md). Without a model
the chat's input is off and says `No model to ask: add one in AI providers, or choose your default model in Settings.`; the
**Evaluate** button gives the same message.

## What the model knows, and what it never makes up

For each question the model is given:

- **you**: your sex, age, height, weight, body fat, target weight, BMR, TDEE and daily calorie limit, and your country (the
  day's own when you spent it [elsewhere](index.md#the-country-of-a-day)), as far as you entered them
  (`unknown` where you did not), and your lean body mass: your own from the settings, else from your latest body fat, else
  estimated from your sex, height and weight (the Janmahasatian equation, which holds for very heavy bodies too). Advice per kilogram of body weight (such as 0.8 or 1.6 g of protein per kg) is counted on your weight,
  but with obesity (a BMI of 30 or more, or body fat over 25 % for men and 32 % for women, measured or left by your lean body
  mass) on the weight your lean body mass
  would have at a healthy share of fat (20 % for men, 30 % for women), as your whole weight would give far too much;
- **how your energy is set up**: whether your daily energy is the BMR or the TDEE (with its activity level), whether the
  limit is automatic (and how far below or above the daily energy) or set by hand, and what logged exercise does: it adds to
  the day's budget, it is extra burn that only deepens the deficit, or it is already counted in the TDEE's activity level.
  So the model does not tell you to eat back exercise your limit already counts;
- **when it is**: today (your [diary's day](index.md#the-day), which starts at your hour) and the time now, so it can tell
  what is still ahead of the day;
- **the day shown**: what you ate and its budget, whether it has a [cheat meal](index.md#a-cheat-meal) or a cheat meal before lowers its budget (and by how much), whether you [saved calories](index.md#saving-calories-for-the-next-day) that raise its budget or moved some of its own to the next day, whether it is a [holiday](index.md#a-holiday), the foods of each group with their time, amount, calories and macronutrients
  (and your [description](../foods/custom-foods.md#description-for-the-ai) of a food when you wrote one, which the model
  goes by rather than the name),
  your measurements and exercise, and the day's nutrients against your minimum and maximum targets, with the
  targets of protein, carbohydrates, fat and fiber that the diary's bars show;
- **the rows you selected** in the table.

It can also look things up while it answers: a food or a recipe by its id (its portions, every known nutrient and, for a recipe,
its ingredients, which it can go down into), a search of your foods and the databases, any other day, a week (Monday to Sunday)
or a range of days (up to 92 at a time) with each day's totals and the averages, the history of a measurement, which foods
gave you the most of a nutrient in a range, a [search of the diary](index.md#searching-the-diary) (when you last ate
something, how often, which meals had much of a nutrient), your [inventory](../inventory.md) and which of your recipes it is enough for, and the evaluations written with **Evaluate** and your notes of the days (the
day shown and any other), so you can ask about an evaluation or follow up on it. It can make up to 40 rounds of such lookups for one answer.

The model is told never to invent a nutrient value: every number comes from your diary or from a lookup, and a value nobody knows
is *unknown*. It is also told it is not a doctor. It answers in the language of your interface, in Markdown.

!!!warning A model can still be wrong
Read an answer as an assistant's reading of your own numbers, not as advice. If a number matters, look at the diary: the model
only reports what it was shown.
!!!

## The Diary assistant

![The Diary assistant, answering a question about the day](../../images/diary-chat.png)

The chat is on the right of the diary, under the calendar. Its header says **Diary assistant**, and `Answers with <model>`.

- Type a question under the list and press **Enter** or **Send**. The conversation starts with a welcome message that suggests
  what to ask: the day shown, the rows you selected, a food or a recipe, or your weeks.
- While it works, its message says `Thinking…` and then what it looks up (`Looking up …`). The answer appears
  when it is whole.
- The square button (**Stop**) ends the answer between two lookups; the eraser (**Clear**) starts the conversation over.
- If the model fails, the question is taken back and the message says `No answer: ...` with the reason.

Examples of questions:

- "Why was my protein low this week?"
- "Which foods gave me most of my sodium in November?"
- "I selected the lunch rows. Is that a lot of saturated fat?"
- "How is my weight trending since I started?"
- "Is this day fine for someone who wants to lose weight?"
- "What do I have at home that ends this week?"
- "I threw the salad away and we ran out of milk."

For a meal from what is at home there is a button of its own above the chat, **What should I eat?**, see
[Inventory](../inventory.md#what-should-i-eat).

The question is always about **the day shown when you ask it**: you can switch days with the arrows or the calendar and ask about
the next one in the same conversation. Selecting rows in the table changes what "this" means in the next question.

The conversation lasts as long as the page: it is not stored, and a reload or another login starts a fresh one. The last 20
messages of the conversation go along with each question, so it can follow what you said before.

## The evaluation

The **AI evaluation** box in the [information panel](index.md#the-information-panel) holds the model's comment on the day.
**Evaluate** (the button with the circling arrows) asks for one. By default it asks the model how the calories and the
macronutrients look against your budget and target weight, which nutrients are low or over their targets and which foods gave the
most of them, what would round the day off when it is not finished, whether the [planned food](index.md#planned-food) fits
with what you have eaten (or what to change in it), and for two or three concrete suggestions, in under 250 words. The model
sees planned entries marked as such in the day, and the meals you [skipped or mean to skip](index.md#skipping-a-meal).

While it works, the box says `Evaluating the day…` and what the model is looking up. Closing the page cancels it.
When it is done the comment (Markdown) is shown with `Evaluated <date and time>`.

**My opinion**, beside **Evaluate**, is where you talk back to the evaluator: why you ate what you did, how you felt, or that you
disagree with the last evaluation. **Save** keeps it on the day, **Save and evaluate** also asks for a new evaluation at once. The
box shows it above the evaluation (*Your opinion: ...*), and every evaluation of that day reads it, together with the evaluation
before, until you change it or empty the field. It changes no numbers of the diary: food you only mention there is not logged. The
chat and the reviews can look it up too.

- The evaluation is **kept on the day**: it is there whenever you show the day again, until you ask for a new one, which replaces
  it. A [finished day](index.md#finishing-a-day) can be evaluated again too.
- Only one evaluation runs at a time. If it fails, a message says `The evaluation failed: ...` and the old one stays.
- Before the first one the box says `No evaluation of the day yet. The language model will read the day and comment on it here.`

## Your own prompts

**Settings → Diary**, under **Language model**, has **Your instructions to the assistant** first: what the model should always
know or do, in your words. They go into the system prompts of the chat, the evaluation and the reviews, and stay when nomd's
built-in prompts change, so for a standing wish (*I am vegetarian*, *answer briefly*) they are simpler than a prompt of your own.

Below them are the prompts behind all of this:

| Prompt | What it is |
|---|---|
| **System prompt** | what the model is told about you and the day, for the chat and the evaluation |
| **Evaluation prompt** | what **Evaluate** asks |
| **Prompt of logging from photos** | the instructions of [Add from photos](photos.md) |
| **Prompt of foods from photos** | the instructions of **Foods from photos** in the Custom foods section |
| **System prompt of reviews** | what the model writing a [review](../statistics.md#reviews) is told: you, the period day by day, the earlier reviews |
| **Review request prompt** | what **Review** asks; `{{reviewPeriod}}`, `{{reviewFrom}}`, `{{reviewTo}}` and `{{reviewQuestion}}` are the period and your question |

Leave a prompt **empty** to use the built-in one, which the field shows as its placeholder. The hint beside the field lists the
template variables (`{{username}}`, `{{weight}}`, `{{dayOverview}}`, `{{selection}}`...) that are filled in with your day, and
**Insert Default Template** puts the built-in text into the field for you to change. A prompt that is not a valid template is not
saved: the settings say `The prompt is not a valid template: ...`. The settings page is explained in [Settings](../settings.md).
