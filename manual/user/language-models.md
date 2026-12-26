---
label: Language models
icon: cpu
order: 730
---

# Language models

nomd works without a language model: you can log, weigh, cook and read your statistics with none. A model adds the things that are
easier said than clicked: it evaluates your day, answers questions about your diary, logs a meal from a photo or a description, makes
a food from the photo of its label, and builds a recipe from what you tell it.

One principle holds everywhere: **a model never gives nutrient values.** It finds foods in your foods and the databases and
estimates an amount, and every number comes from the food. What a model proposes (diary entries, a recipe) waits for you to confirm it.
Foods made from a label are the one place where a model writes values, and it copies what the label says; you check them.

## What nomd uses a model for

| Feature | Where | Needs |
|---|---|---|
| **Evaluate** the day: a written evaluation that is kept with the day | the diary's information panel | tool calls |
| The **diary chat**: questions about your diary, answered from it | the diary | tool calls |
| **Add from photos**: meals logged from a photo and/or a description | the diary | tool calls, and **Multimodal** for photos |
| **Foods from photos**: foods made from packages and labels | [Custom foods](foods/custom-foods.md#foods-from-photos) | tool calls and **Multimodal** |
| The **recipe assistant** | [a recipe](foods/recipes.md#the-recipe-assistant) | tool calls, **Multimodal** for photos |
| **From photos** for kitchenware | [Kitchenware](kitchenware.md#from-photos) | tool calls and **Multimodal** |
| **Read a report** of a blood test | [Bloodwork](bloodwork.md#reading-a-report-from-files) | tool calls, **Multimodal** for photos and scanned PDFs |
| **Receipts**: what you bought, read from photos or a PDF | [Inventory](inventory.md#receipts) | tool calls, **Multimodal** for photos and scanned PDFs |
| **What should I eat?** and **What can I cook?** | [Inventory](inventory.md#what-should-i-eat), the diary | tool calls |
| The **cooking planner** | [Inventory](inventory.md#cooking-planner) | tool calls; the [web search](administration/index.md#web-search) to find recipes |
| **Translating the names** of the food databases | Admin → [Food databases](administration/food-databases.md#translated-names) | structured output; a small, cheap model does it well |

The same features are in the [iPhone app](phone/ios.md) and go through your server and the same model.

"Tool calls" means that the model can call functions: it looks foods up, reads a day or a week of your diary, and in a recipe edits it. A
model that does not call functions answers badly or not at all here. Most current chat models do, local ones included.

## Adding a model

Models are kept in the tab **Inference Providers** (the name the platform gives them). Press **Add Inference Provider**. The button is only
there when an administrator allowed you to make models of your own (the permission *Create own models*, see
[Administration](administration/index.md#users)); otherwise you use the models an administrator shared with everybody, and the list shows them.

![The Inference Providers tab](../images/models-list.png)

The dialog **New Inference Provider** has the name and the type at the top, then two tabs.

![The dialog of an OpenAI compatible model](../images/models-dialog.png)

| Field | Meaning |
|---|---|
| **Name** | what you call it in lists |
| **Type** | **OpenAI Compatible**: any server that speaks the OpenAI chat protocol, which is nearly all of them: llama.cpp, Ollama, LM Studio, vLLM, LiteLLM, and the hosted services. **Extension**: a provider an [extension](administration/index.md#extensions) brings, such as Anthropic, Google or xAI, offered once it is loaded. Cannot be changed afterwards |
| **Shared with all users** | for administrators: everybody on the server may use the model |

The tab **Per Type Settings** is where the server is:

| Field | Meaning |
|---|---|
| **OpenAI URL (ends with /v1)** | the address of the server, for example `http://localhost:8080/v1` |
| **Api Key** | the key, if the server needs one. It is stored protected and never shown again; **Reset Api Key** lets you type another |
| **Model** | the model's id on that server. **Refresh** reads the list from the server and offers it |
| **Timeout (seconds)**, **Retries** | how long to wait for an answer, and how often to try again. A thinking model may need minutes before its first word |
| **Tokenizer** | how tokens are counted. **Automatic** is fine |
| **Test Connection** | asks the server and says whether it works: *Connection works: 12 models available and the model answered.* |

The tab **General Settings** holds the limits and what the model can do:

| Field | Meaning |
|---|---|
| **Max Context Size**, **Max Response Tokens** | the model's limits. The context is the prompt and the answer together |
| **Enable Reasoning**, **Reasoning Effort**, **Send the thinking back** | for models that think before they answer. Most want the last one off. A *Custom* effort sends the text of **Custom Reasoning Effort** as written (`xhigh`, `off`...), for a model that takes other values |
| **Connections** | how many requests may be on the way at once, of all users and all kinds. 1 for a server with a single slot. A request beyond it waits its turn |
| **GPU lock** | the lock the model runs under, when models share a GPU with other things; set up by an administrator |
| **Multimodal (accepts images)** | tick it for a model with vision. The photo features need it: without it nomd tells you *The model X does not take images: mark it Multimodal* |
| **Merge subsequent roles**, the function and image placement | for models that are fussy about the form of a request; leave as they are unless a model asks for them |

Press **OK** to save. The pencil of a model in the list edits it, the bin deletes it (to the [trash](trash.md)); the list also shows how many tokens
each model got and generated for you.

The **clone** button (two sheets, next to the pencil) makes a copy of one of your models under a new name, with its API key and every setting
(not its sharing, its limits or its usage). That is the way to a second model on the same service: many services show a key only once, so you
could not type it into a new provider. Change the copy's **Model** and save. The button is there when you may make models of your own.

## Which model nomd asks

Each feature asks the model you chose for it in [Settings → Language models](settings.md#language-models), else your **Default Model** there. When you
have chosen neither and have only one model, that one is used. With several models and no default, the features say *No model to ask: add one in AI providers, or choose your default model in Settings.*
In the iPhone app the same shows as *No language model is set up*.

When your model needs something from the web and you may use the [web search](administration/index.md#web-search), it asks
the **Model for the web** of your settings (else itself) and waits for its answer: that model searches, reads the pages and PDFs and
answers with the addresses it used. The feature shows what it looks up while it works. Both models are told the country you set
in [Settings](settings.md), or where you spent the day, so they look for that country's products and menus.

Translating the names of the food databases is the administrator's, with a model of their own choosing in **Admin → Food databases**, not your default.

## What a model sees

A model receives what the feature needs and no more. The evaluation and the chat get a description of the day shown (you: age, sex, height, weight; the
day's food, measurements and exercise; your targets) and can look up other days and foods. The photo features get the photos you send (they are
shrunk to 1568 pixels on the long side) and the foods they look up. Translating the names sends only names, never values. A web search
sends its question to the search source (DuckDuckGo, Google…), never your diary.

Whether any of it leaves your network depends on the model you choose. A model that runs on your own machine keeps all of it at home; a hosted
service gets what is sent to it. If that matters to you, run a local model.
