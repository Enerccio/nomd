---
label: Language model
icon: comment-discussion
order: 730
covers:
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/assistant
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/DiaryAssistantService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/DiaryAssistantServiceImpl.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/diary/DiaryChat.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/diary/PhotoLogDialog.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/foods/RecipeAssistantDialog.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/parts/KitchenwarePhotoDialog.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/parts/ReviewsPanel.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/ReviewService.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/domain/DiaryAssistantTest.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/web
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/WebSearchService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/WebSearchServiceImpl.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/parts/admin/WebSearchPanel.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/domain/WebSearchTest.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/domain/PhotoLogTest.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/foods/NutrientEstimateDialog.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/NutrientEstimateService.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/domain/service/impl/NutrientEstimateServiceImpl.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/domain/NutrientEstimateTest.java
  - nomd-server/src/main/java/com/github/enerccio/nomd/ui/workspace/foods/MicroEstimateDialog.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/domain/MicroEstimateTest.java
  - nomd-server/src/test/java/com/github/enerccio/nomd/domain/WaterEstimateTest.java
verified: d234179
---

# Language model

nomd uses language models for a few things and keeps them on a short leash. The models are the platform's **AIs**: the user (or an
administrator) sets up connections in Models (OpenAI-compatible APIs, and the providers that extensions add, see
[Extensions](extensions.md)), and nomd asks `InferenceServices.forAIOrThrow(ai)` for the service of one. The platform handles
limits and usage records.

## The principle

**The model never invents a nutrient value.** It maps words and pictures to foods of the database and to amounts; the numbers come
from the database. Three exceptions, stated where they happen and shown as such: transcribing a label photo (the model *reads*
numbers, it does not guess them), estimating grams ("a handful of almonds"), which is always shown as an editable amount, and
estimating the **water, fiber or sugars** a food lacks (`NutrientEstimateService.ESTIMABLE`; labels often leave them out), from
the food's own values and similar foods of the databases, each number checked against the food's values
(`NutrientEstimateService.check`), shown to the user and kept only when the user saves it, marked `ai-estimate`
(`NutrientEstimateService.AI_VALUE_SOURCE`). The **vitamins and minerals** a food lacks are not estimated but copied: the
model only picks measured foods of the databases (`propose_references`, a mix by shares), nomd computes the values
(`NutrientEstimateService.referenceValues`), the user saves the ones they check, marked `ai-reference: <references>`.
Everything the model proposes is confirmed or changed by the user. The tools enforce this: a proposal is checked against the foods,
an unknown food or portion is answered with the error (and proposes nothing) so the model corrects itself, and the values of an
entry are the food's own for the amount.

## What is built

| Feature | Where | Service method |
|---|---|---|
| the diary's **chat** and the **evaluation** of a day | `DiaryChat`, the Evaluate box of `DiaryInfoPanel`; the API's `/assistant/chat` and `/days/{day}/evaluate` | `DiaryAssistantService.evaluate`, and the chat's own call |
| the **review** of a week, a month or days | `ReviewsPanel` (Statistics → Reviews); `/reviews` | `review` (`ReviewTools` with the `DiaryTools`; kept by `ReviewService`) |
| **logging from photos** (meal, package, label) | `PhotoLogDialog`; `/assistant/log` | `logFromPhotos`, `logProposal` |
| **foods from label photos** (Foods section) | `PhotoLogDialog` without a day; `/assistant/foods` | `foodsFromPhotos` |
| the **recipe assistant** | `RecipeAssistantDialog`; `/assistant/recipe`, `/assistant/recipe/chat/{recipe}` (kept conversation) | `recipeTurn` (stores the conversation through `RecipeChatService`) |
| **cookware from photos** | `KitchenwarePhotoDialog`; `/assistant/cookware` | `cookwareFromPhotos` |
| **how long a stored recipe keeps** (Gauge with AI) | `StorageGaugeDialog` (a recipe's Storage); `/assistant/storage` | `gaugeStorage` (`StorageTools`: `set_keeps_for` with days, place and the reason, kept as the storage's note; `DiaryPrompts.STORAGE` with the recipe's details and its storage after it); a recipe not stored yet is stored first |
| **how long food at home keeps** | `KeepingDialog` (a food of the Inventory); `/inventory/items/{item}/estimate` | `estimateKeeping` (`KeepTools`), the prompt of the task `STORAGE`; the date is marked as an estimate |
| **an unknown product** from its photos | by itself as they arrive (`StockScanService`), or a button | `readProduct` (`ProductTools` with `LabelTools`): a `ProductDraft` on the lot; the food is made when the user confirms it |
| **dates of packages** from photos | `StockDatesDialog`; `/inventory/dates` | `readDates` (`DateTools`): which waiting lot, which date; nothing is changed |
| **a shop's receipt** from photos or a PDF | in the background (`ReceiptReadingService`), added in `ReceiptsDialog` or by `POST /receipts` | `readReceipt` (`ReceiptTools`: `fill_receipt` transcribes it and answers with the remembered foods, what was scanned that day and foods that may be the others; `match_lines` says which they are; `search_foods`), `DiaryPrompts.RECEIPT`; `ReceiptPictures` cuts a long picture into overlapping pieces; a draft, the user confirms it |
| **what to eat** from the food at home | `EatDialog` (diary, Inventory); `/assistant/eat` | `suggestMeals` (`MealTools`: `suggest_meals`, with `food`; `DiaryPrompts.MEALS`); the server checks each food (at home, not past its use by, enough of it) and computes the nutrients; `logProposal` puts one into the diary |
| **what to cook** from the food at home | `CookDialog` (Inventory); `/assistant/cook` | `suggestCooking` (`CookTools`: `pick_recipes`; `DiaryPrompts.COOKING`) over `StockAdvisorService.cookable`; a cover is `same_kind` (a guess) or `replacement` |
| **the cooking planner** | `PlannerDialog` (Inventory, shopping list, recipes); `/assistant/planner` | `plannerTurn` (`PlannerTools`), run in the background by `CookingPlannerService`; see [below](#the-cooking-planner) |
| **a blood test report** from a PDF or photos | `BloodworkFilesDialog` (the Bloodwork tab) | `labReportFromDocuments` (`LabTools`: `fill_report`; `DiaryPrompts.LAB_REPORT` with the list of markers after it); the report comes back unsaved, the user saves it |
| **missing water, fiber and sugars** | `NutrientEstimateDialog` (the water bar's menu, the Foods section, a food's page) | `estimateNutrients` (`EstimateTools`: `search_foods`, `food`, `propose_value`; `DiaryPrompts.ESTIMATE`, at most `ESTIMATE_CHUNK` foods a request); stored by `NutrientEstimateService.save` |
| **missing vitamins and minerals** | `MicroEstimateDialog` (the water bar's menu, the Foods section, a food's page), a conversation per food | `microTurn` (`MicroTools`: `search_foods`, `food`, `propose_references`; `DiaryPrompts.MICRO`); values by `NutrientEstimateService.referenceValues`, stored by `saveReferenced` |
| translating names of food databases and activities | Admin → Food databases | `NameTranslationService` (see [Food databases](food-databases.md)) |

The recipe assistant's requests are append-only, for prompt caches (Anthropic's, a local server's): the system prompt holds only
what stays (the instructions, the containers), the recipe follows the user's words (`withRecipe`), and earlier messages are sent
with the recipe they had then, which `RecipeChatService.recipes` reads from the kept conversation. A page or an app sends the
conversation without the recipes. A conversation that is not the one kept goes without the earlier ones. Photos are
resources linked to `RecipeChat` (`Message.images`): `RecipeChatService.withPhotos` puts them back into the messages of a conversation opened again
(at most `MAX_PHOTOS`, the newest messages first), whether or not the page or the app sends them, and `ChatPhotoExpiry` moves them to the trash after `PHOTO_DAYS`. `numbered` tells each message
the numbers of its photos, counted over the whole conversation, which `create_food` and `correct_food` take.

**The inventory in the chats.** The diary's chat, the recipe assistant and MCP have `InventoryTools` (`inventory`, `cookable_recipes`, `shopping_list`) and `InventoryChangeTools` (`inventory_add`, `inventory_take`,
`inventory_move`, `recipe_cooked`, `shopping_add`, `plan_recipe`), answered by `StockAdvisorService` in short lines. The stock is not in the system prompt, so the prefix stays the same for prompt caches. In a chat a change is a
`StockProposal` in `ChatAnswer.changes` (and the recipe assistant's answer): the page or the app keeps the waiting ones, drops an earlier one that a new one `replaces`, and applies the ticked ones together
(`StockAdvisorService.apply`, `POST /inventory/proposals`; all or none). Within one answer the later of *ran out* and another taking of the same food counts, and the later of two cookings of the same recipe (`excludes`). Over MCP a change is done at once. The model names
a lot by its number (`#12`), looked up only among the user's own lots. `StockAdvisorService.state` says when the inventory is empty, not used or only spoiled: *what to eat* and *what to cook* then answer without asking a model.

### The cooking planner

`CookingPlannerService` keeps the conversations (`RecipeChat` with the key `plan:<uuid>`, the 30 newest) and runs each answer on a virtual thread, one at a time per conversation; `watch` tells an open page of a change, the apps ask again every 1.5 seconds.
Stopped or failed, the user's message stays unanswered: an empty text asks it again, a new one is sent together with it. `DiaryPrompts.PLANNER` has only what stays for a conversation; the day and the dishes on the screen follow the user's words and are kept in
`RecipeChat.Message.recipe` as they were sent, so the prefix stays the same for prompt caches.

`PlannerTools`: `find_ingredients` (all ingredients at once, `english|local` names; what is at home, the user's foods, then the databases, an exact name first), `ask_user`, `propose_dish`, `drop_dish` and `food`, beside `inventory`, `cookable_recipes`, `shopping_list` and the web's tools.
The server checks what the model gives: a `source` has to be a page read in this conversation, an answer's `url` one the search gave, and a recipe without either says who wrote it (`DishOrigin`). `DishService.card` computes a dish against the stock less what other plans
reserve, its nutrients and the day's budget. `DishService.confirm` locks the user and saves the recipe, its new foods, the links and the plan in one transaction; a dish confirmed before answers what it saved. MCP's `save_recipe` (`RecipeSaveTools`) goes through the same `check` and `save`.

Tests: `CookingPlannerTest`, `PlannerDialogTest`, `NomdApiTest`, `NomdMcpToolsTest`.

PDFs go with the photos to logging, foods from photos and the recipe assistant (the web's upload takes `.pdf`, the API's
message has `documents`, the iPhone picks them from Files). `domain.assistant.Documents` reads one with PDFBox: its text
(sorted by position, so a table's rows stay rows; at most 80,000 characters) is put after the user's words in a
`<document name="…">` block, so any model takes it; a PDF with (almost) no text is a scan, sent as JPEG pictures of its first
8 pages, which needs a multimodal model. The recipe assistant keeps only the document's name (`Documents.withoutTexts`). The
built-in prompts and `create_food` treat a document like a label: an item's row as printed, per serving with the serving's
weight.

Not built yet: splitting a typed phrase into items and matching them ("two eggs and a slice of rye bread" as a one-step log), the
aliases learned from corrections, recipe import from a URL, voice logging, plate photos, lab results. `DiaryEntry` already has
fields for them (`phrase`, `matchMethod`).

Photo features need a model marked **Multimodal** in Models (`AI.isMultimodal()`); the dialogs say so otherwise (API: 409).

## The pieces

**The model** of a request is `DiaryAssistantService.model(AssistantTask)`: the user's own for the task (`UserSetting.getTaskModel`, chosen in
`ModelsSection`), else the default one, else their only one. A new feature that asks a model gets its `AssistantTask`, whose name is stored.

**Prompts** are Handlebars templates rendered by the platform's `TemplateService` with the variables of `DiaryTemplateData`
(`{{username}}`, `{{weight}}`, `{{dayOverview}}`, `{{selection}}`, ...). Every value is text, "unknown" when it is not known, so a
prompt can say `Weight: {{weight}}` without conditions. `NomdTemplateDescription` gives each variable its description (an `NM_L` key)
for the hints of the prompt field. The built-in prompts are `DiaryPrompts` (system, evaluation, photos, foods from photos, the review's
system prompt and request); the user can replace each in Settings → Diary → Language model (`UserSetting.diarySystemPrompt`,
`diaryEvaluationPrompt`, `diaryPhotoPrompt`, `foodPhotoPrompt`, `reviewSystemPrompt`, `reviewPrompt`; empty means the built-in
one). The review's variables (`reviewPeriod`, `reviewFrom`, `reviewTo`, `reviewDays`, `reviewQuestion`, `pastReviews`) are empty
in the other prompts. `customInstructions` is the user's own instructions (`UserSetting.customInstructions`, a text area above the
prompts, blank stored as `null`), empty when there are none: the built-in system prompts (`SYSTEM`, `REVIEW_SYSTEM`) put them
after the rules inside `{{#if customInstructions}}`, so they survive changes of the built-in prompts that a user's own copy of a
prompt would not. A prompt that is not a valid template is not saved. The
prompts of translating names are `TranslationPrompts`.

**Tools** are Java interfaces with `@LLMFunction` and `@LLMParam` annotations, bound with
`inferenceServices.getFunctionRegistry().bind(Interface.class, impl)`. The tool interfaces in `domain.assistant`:

| Interface | Tools |
|---|---|
| `DiaryTools` | `search_foods`, `selected_items`, `food`, `day`, `week`, `days` (up to 92), `biometrics`, `top_foods`, `search_diary` |
| `ReviewTools` | `usual_meals` (each meal group's days, averages and most frequent foods with their usual amount), `periods` (the averages of up to 26 weeks or 12 months, one line each), `reviews`, `review`, `evaluations` (the days' `aiNote` and note) |
| `FoodPhotoTools` | `get_photo` (one of a food's photos, by its number); every interface with `food` extends it |
| `LabelTools` | `search_foods`, `food`, `find_barcode`, `create_food`, `correct_food`, `rename_food`, `keep_photos` |
| `PhotoTools` (extends `LabelTools`) | `propose_entries` |
| `RecipeTools` (extends `LabelTools`) | `add_ingredient`, `change_ingredient`, `remove_ingredient`, `set_final_weight`, `set_portion`, `set_recipe_name` |
| `CookwareTools` | `save_cookware` |
| `FryingTools` | `set_frying_estimate` (the crumbs left in the oil and the oil lost otherwise of a deep-fried recipe, with the reason; prompt `DiaryPrompts.FRYING`) |
| `FoodFinderTools` | `search_my_foods` (the user's own foods of the kinds searched, `FoodService.searchOwn`), `categories`, `food`, `show_foods` (the list the user sees) |
| `StorageTools` | `set_keeps_for` |
| `LabTools` | `fill_report` |
| `WebTools` | `web_search` (a question), `read_web_page` (an address and a question); added to every tool set by `converse` when the user may use the web |
| `WebResearchTools` | `search`, `read_page` (a part of a long page, or `find`: the passages with given words): the tools of the model for the web |

A food is known to the model by its id: a number, or `source:sourceId` for a database food not used yet. `food` shows a recipe's
ingredients with their ids, so the model goes down a recipe in a recipe one call at a time.

**The tool loop is nomd's own** (`DiaryAssistantServiceImpl.converse`): one `InferenceService.round` at a time, so that a request
may make up to `MAX_TOOL_ROUNDS` = 40 rounds of calls (the platform's own loop stops at 10). The last round offers no tools, so the
model has to answer. The tools run on the calling thread, in its request scope (they need it). A failed tool call answers the model
with `Error: ...` so it can retry. A request is cancelled between rounds. Call the service off the page's thread; the UI uses a
background thread and shows what the model looks up (`Progress.toolCalled`).

**The chat** (`DiaryChat`) sends each question with the system prompt of the day shown then, the rows selected in the table, the last
20 messages (`MAX_CHAT_HISTORY`) and the same tools. The conversation lasts as long as the page and is not stored.

**The evaluation** sends the system prompt and the evaluation prompt as the user's message, followed by the day's opinion (`DiaryDay.opinion`, what the user tells the evaluator) with the evaluation before it when there is one, so it works with the user's own prompts too; the answer (Markdown) is kept on the day
(`DiaryDay.aiNote`, `aiNoteAt`).

**The review** of a period (`ReviewPeriod` WEEK, MONTH or DAYS, at most `MAX_REVIEW_DAYS` = 92 days) sends the review's system
prompt (the user as of the period's last day, the period day by day as `days` shows it, the latest five reviews by id) and the
review request as the user's message, with the `DiaryTools` and the `ReviewTools`. The answer is kept as a `Review` (an entity of
its own, table `reviews`: the days and the period as columns, the text, the question and the model's name as extended
attributes); a deleted one goes to the trash.

**Photos** are scaled to at most 1568 px on the longest side (`PhotoLogDialog.MAX_SIDE`) and sent as JPEG attachments
(`LLMAttachment`). A food created from a label (`create_food`) is the user's own, with the provenance *Label photo*: required are
energy, fat, carbs and protein; an unknown nutrient code refuses the whole food; fat, carbs and protein that do not add up to the
energy ask the model to check its reading; salt is kept as sodium; a barcode is kept only when its check digit fits; a product
that already exists (a barcode, a same name, the same label values) is refused and the existing food named. A supplement
(`supplement`) needs no energy or macronutrients; it takes `unitGrams` (else a portion's grams over its `units`), and its
portions must be counts of `units` (a portion without them is refused, naming what it lacks).
`correct_food` corrects a found food (not a recipe) from a label: the values given (every one the label prints, read as for
`create_food`, a European label's carbohydrates with the fiber) replace the food's, the rest stay, a missing barcode is
added; a database's food gets the user's own version (`FoodEditService.personalize`, a transient one cached first) and the
user's own food changes in place; the note records the change and the model is told each value that changed. The dialog
lists the corrected foods with the created ones (`PhotoAnswer.created`). The `food` tool says what a food's carbohydrates are (the total
with the fiber and without it, or that the fiber is unknown), so the model compares them rightly with a European label.

**A food's photos** (`Food.getPhotos()`: the main `photo` first, then `morePhotos`) are kept by `create_food` (`photo` the main
one, `morePhotos` the label's and the ingredients'), and `correct_food` adds `photos` to the user's own food. `food` says how many a
food has. `get_photo` shows the model one of them: tool results are text only, so the tool answers *Photo n of N … follows in the
next message* and queues the image in a thread-local (`SHOWN_PHOTOS`); after the round's tool results `converse` adds a user
message with the images. A model not marked multimodal is told it does not take images; at most `MAX_SHOWN_PHOTOS` = 6 photos a
request. For a food without photos of its own, `food` and `get_photo` offer Open Food Facts' (`OffPhotoService.find`: the package, the
nutrition table). `keep_photos` keeps the user's photos of a found product with it, without changing its values: a database's food
gets the user's own version, a photo the food has already (same name and bytes) is passed over. The prompts of logging from photos,
of foods from photos and of the recipe assistant ask the model to compare both and keep the user's when they show more of the
package. The prompt of vitamins and minerals asks the model to read the ingredients from them.

**The web search.** `converse(AI, …)` adds `WebTools` to any tool set when `WebSearchService.allowed()` (an administrator, or the
platform's permission `PermissionType.WEB_SEARCH`) and a search source is usable. `web_search` and `read_web_page` run a second
tool loop on the calling thread, which the calling model waits for: the user's model for the web (`UserSetting.webSearchAiId`, else the
model of the conversation) gets `DiaryPrompts.WEB_RESEARCH`, the question and `WebResearchTools` (`read_page` only for
`read_web_page`), within `maxSearches` searches and `maxPages` pages (a call over a limit is answered that it is over) and at most
`maxSearches + maxPages + 2` rounds; its answer is the tool's result. Its tool calls go to the same `Progress`.

The options are the administrators' (Admin → Web search, `WebSearchPanel`, `WebSourceDialog`), kept in `NomdAppSettings`:
`webSearch` (a `WebSearchConfig`: the sources, tried in order, and the limits), `webPages` (a `PageConfig`: read directly, or through
crawl4ai) and `webSecrets` (the sources' keys `source:<id>`, `proxy`, `token`, `pageProxy`, one JSON object encrypted with the
installation key, `Configuration.encrypt`). `domain.web` is Joi's search client: `WebSearchClient` (DuckDuckGo's HTML page, SearXNG,
Google, Brave, Tavily, Perplexity), `PageFetcher` (HTML to text with jsoup, a PDF through `PdfText` with PDFBox, page by page,
given in parts of `maxChars`, `part`, or for `find` the lines with the most of its words, with the top of their page of a PDF for the column headers) and `WebHttp`. With a crawl4ai reader an address ending in
`.pdf`, and a page the reader gives no text for, are read directly (crawl4ai gives no text for a PDF). The research prompt and the
photo prompts (`PHOTO`, `FOOD_PHOTO`) carry the user's country (`{{country}}`, the day's when abroad). A page read directly never reaches the server's own network (`OutboundAddressGuard`) unless
`allowPrivate`; the sources are set up by administrators and may be on it (a local SearXNG).

## Testing

`DiaryAssistantTest` and `PhotoLogTest` run against the platform's mock model server (`MockLLMServer`, `MockLLMResponse`), which
scripts the model's answers and tool calls, so no real model is needed. `DiaryChatTest`, `PhotoLogDialogTest` and
`FoodPhotoAndRecipeAssistantTest` test the dialogs without a browser. `WebSearchTest` runs a web search against a fake SearXNG and a
PDF on a local HTTP server. A prompt, a tool or a proposal check is changed together with
its test. See [Testing](testing.md).
