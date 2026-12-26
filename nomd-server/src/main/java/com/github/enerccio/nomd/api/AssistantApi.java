package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The language model in the API, the same turns as the web's dialogs (each call is one turn: the app keeps the
 * conversation and sends it whole): logging food from words and photos (a proposal the user accepts), foods from label
 * photos, the recipe assistant, a piece of kitchenware from a photo, a question about the diary, and the evaluation of a
 * day. A message is {@code {"role": "user"|"assistant", "text": ..., "images": [base64 JPEG...], "documents":
 * [{"name": ..., "data": base64 PDF}...]}}: a PDF goes to the model as its text (a scan as pictures of its pages). The
 * model is the user's for the task (Settings → Language models), else their default; 409 when there is none, or when
 * photos go to a model that is not multimodal.
 */
public class AssistantApi implements NomdApi.Area {

    /** A turn that has not answered in this long is given up (the app waits as long). */
    private static final int MAX_IMAGES = 8;
    /** The most documents in one conversation. */
    private static final int MAX_DOCUMENTS = 8;

    @Autowired
    private ApiViews views;

    @Autowired
    private InventoryViews stock;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private DiaryApi diaryApi;

    @Autowired
    private FoodService foodService;

    @Autowired
    private RecipeChatService recipeChatService;

    @Autowired
    private SettingService settingService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Assistant")
                .post("/assistant/log", "Logging food from words and photos: the model's answer and its proposal",
                        this::log)
                .post("/assistant/log/accept", "Logs a proposal on a day", this::accept)
                .post("/assistant/foods", "Foods from label photos: the model finds or creates them", this::foods)
                .post("/assistant/find", "A turn of finding the user's own foods from a description: the model's "
                        + "answer or question, and the foods it shows", this::find)
                .post("/assistant/recipe", "A turn of the recipe assistant: the recipe as the model changed it",
                        this::recipe)
                .get("/assistant/recipe/chat/{recipe}", "The kept conversation with the recipe assistant about a recipe "
                        + "(recipe: its id, or new for a recipe not saved yet)", this::recipeChat)
                .delete("/assistant/recipe/chat/{recipe}", "Forgets the kept conversation about a recipe",
                        this::clearRecipeChat)
                .post("/assistant/frying", "Estimates a deep-fried recipe's crumbs left in the oil and the oil lost "
                        + "otherwise, from photos and the recipe; nothing is saved", this::frying)
                .post("/assistant/eat", "What should I eat? The model's suggestions of the food at home, for a day; nothing is "
                        + "logged", this::eat)
                .post("/assistant/cook", "What can I cook? The user's recipes the model picks for the food at home, with what "
                        + "covers what is missing", this::cook)
                .post("/assistant/cookware", "A piece of kitchenware from photos and its weights in words",
                        this::cookware)
                .post("/assistant/chat", "A question about the diary of a day", this::chat)
                .post("/days/{day}/evaluate", "The model's evaluation of a day (kept as the day's note)", this::evaluate)
                .list();
    }

    // --- the model and the conversation ---

    AI model(AssistantTask task, boolean images) throws Exception {
        AI ai = assistantService.model(task);
        if (ai == null) {
            throw new ApiException(409, "No language model is set up: an administrator adds one in the web");
        }
        if (images && !ai.isMultimodal()) {
            throw new ApiException(409, "The model " + ai.getName() + " does not take photos (it is not marked multimodal)");
        }
        return ai;
    }

    /** The messages of a body, with their photos (scaled as the web scales them). */
    static List<LLMChatMessage> conversation(JsonObject body) {
        List<LLMChatMessage> conversation = new ArrayList<>();
        int images = 0;
        int documents = 0;
        for (JsonObject item : ApiJson.objects(body, "messages")) {
            String role = ApiJson.string(item, "role");
            String text = ApiJson.string(item, "text");
            boolean user = role == null || role.equalsIgnoreCase("user");
            List<String> photos = ApiJson.strings(item, "images");
            List<JsonObject> pdfs = ApiJson.objects(item, "documents");
            if (text == null) {
                text = !photos.isEmpty() ? "(Photos only.)" : !pdfs.isEmpty() ? Documents.ONLY : "";
            }
            LLMChatMessage message = LLMChatMessage.of(user ? LLMRole.USER : LLMRole.ASSISTANT, text);
            for (String photo : photos) {
                if (++images > MAX_IMAGES * 4) {
                    throw new IllegalArgumentException("Too many photos in one conversation");
                }
                byte[] data;
                try {
                    data = java.util.Base64.getDecoder().decode(photo);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("A photo is not base64");
                }
                message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "photo-" + images + ".jpg",
                        Photos.scaled(data)));
            }
            List<Documents.Document> read = new ArrayList<>();
            for (JsonObject pdf : pdfs) {
                if (++documents > MAX_DOCUMENTS) {
                    throw new IllegalArgumentException("Too many documents in one conversation");
                }
                String name = ApiJson.string(pdf, "name");
                name = name == null || name.isBlank() ? "document-" + documents + ".pdf" : name.strip();
                byte[] data;
                try {
                    data = ApiJson.bytes(pdf, "data");
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("A document is not base64");
                }
                try {
                    read.add(Documents.read(name, data));
                } catch (java.io.IOException e) {
                    throw new IllegalArgumentException(name + " can't be read as a PDF");
                }
            }
            Documents.addTo(message, read);
            conversation.add(message);
        }
        if (conversation.isEmpty() || conversation.getLast().getRole() != LLMRole.USER) {
            throw new IllegalArgumentException("messages ends with the user's message");
        }
        return conversation;
    }

    static boolean hasImages(List<LLMChatMessage> conversation) {
        return conversation.stream().anyMatch(m -> m.getAttachments() != null && !m.getAttachments().isEmpty());
    }

    private static final DiaryAssistantService.Progress QUIET = (name, arguments) -> { };

    // --- logging ---

    private JsonObject proposed(DiaryAssistantService.Proposed proposed) throws Exception {
        JsonObject json = new JsonObject();
        json.add("food", views.foodSummary(proposed.food()));
        json.addProperty("amount", ApiJson.round(proposed.amount()));
        ApiJson.put(json, "portion", proposed.portionKey());
        ApiJson.put(json, "amountText", proposed.amountText());
        ApiJson.put(json, "grams", proposed.grams());
        ApiJson.put(json, "energy", proposed.values().get(Nutrient.ENERGY));
        ApiJson.put(json, "protein", proposed.values().get(Nutrient.PROTEIN));
        ApiJson.put(json, "carbs", proposed.values().get(Nutrient.CARBS));
        ApiJson.put(json, "fat", proposed.values().get(Nutrient.FAT));
        ApiJson.put(json, "note", proposed.note());
        return json;
    }

    /** The proposal of a body: the entries as the app shows them, the food and amount the user may have changed. */
    private List<DiaryAssistantService.Proposed> proposal(JsonObject body) throws Exception {
        List<DiaryAssistantService.Proposed> list = new ArrayList<>();
        for (JsonObject item : ApiJson.objects(body, "proposal")) {
            Food food = views.food(ApiJson.requiredString(item, "food"));
            double amount = ApiJson.requiredNumber(item, "amount");
            String portion = ApiJson.string(item, "portion");
            Amounts.Resolved resolved = Amounts.resolve(food, amount, portion);
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            foodService.getNutrients(food).forEach((nutrient, value) -> values.put(nutrient, value * resolved.factor()));
            Portion named = portion == null ? null : food.getPortion(portion);
            String text = ApiJson.string(item, "amountText");
            if (text == null) {
                text = named == null ? ApiJson.round(amount) + (food.isPerUnit() ? "" : " g")
                        : ApiJson.round(amount) + " × " + named.name();
            }
            list.add(new DiaryAssistantService.Proposed(food, amount, portion, text, resolved.grams(), values,
                    ApiJson.string(item, "note")));
        }
        return list;
    }

    private JsonArray created(List<Food> foods) throws Exception {
        return ApiJson.array(foods, views::foodSummary);
    }

    private ApiResponse log(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        LocalDate day = ApiJson.day(ApiJson.requiredString(body, "day"));
        List<LLMChatMessage> conversation = conversation(body);
        AI ai = model(AssistantTask.FOOD_LOG, hasImages(conversation));
        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, day, conversation, proposal(body),
                QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("proposal", ApiJson.array(answer.proposal(), this::proposed));
        json.add("created", created(answer.created()));
        return ApiJson.ok(json);
    }

    private ApiResponse accept(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        LocalDate day = ApiJson.day(ApiJson.requiredString(body, "day"));
        String group = ApiJson.string(body, "mealGroup");
        if (group != null) {
            group = MealGroup.resolve(settingService.getOrCreate(UserSetting.class).getMealGroups(), group);
        }
        String time = ApiJson.string(body, "time");
        List<DiaryEntry> entries = assistantService.logProposal(day, group, proposal(body),
                Boolean.TRUE.equals(ApiJson.bool(body, "planned")), time == null ? null : DiaryApi.time(time));
        return ApiJson.ok(diaryApi.logged(diaryApi.reload(entries)));
    }

    private ApiResponse foods(ApiCall call) throws Exception {
        List<LLMChatMessage> conversation = conversation(ApiJson.body(call));
        AI ai = model(AssistantTask.FOOD_LABELS, hasImages(conversation));
        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, conversation, QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("created", created(answer.created()));
        return ApiJson.ok(json);
    }

    private ApiResponse find(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        java.util.Set<FoodKind> kinds = java.util.EnumSet.noneOf(FoodKind.class);
        if (body.has("kinds") && body.get("kinds").isJsonArray()) {
            for (var kind : body.getAsJsonArray("kinds")) {
                kinds.add(ApiJson.enumOf(FoodKind.class, kind.getAsString()));
            }
        }
        List<LLMChatMessage> conversation = conversation(body);
        DiaryAssistantService.FindAnswer answer = assistantService.findFoods(
                model(AssistantTask.FOOD_FINDER, hasImages(conversation)), kinds,
                conversation, QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("foods", ApiJson.array(answer.foods(), views::foodSummary));
        return ApiJson.ok(json);
    }

    // --- recipes ---

    private ApiResponse recipe(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Food recipe = ApiJson.string(body, "recipe") == null ? null : views.ownFood(ApiJson.string(body, "recipe"));
        DiaryAssistantService.RecipeDraft draft = recipeDraft(body);
        List<LLMChatMessage> conversation = conversation(body);
        AI ai = model(AssistantTask.RECIPE, hasImages(conversation));
        DiaryAssistantService.RecipeAnswer answer = assistantService.recipeTurn(ai, recipe, draft, conversation, QUIET,
                () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("draft", draft(answer.draft()));
        json.add("created", created(answer.created()));
        json.add("changes", ApiJson.array(answer.changes(), stock::proposal));
        return ApiJson.ok(json);
    }

    /** The body's {@code draft}: a recipe as it stands in the app's editor. */
    private DiaryAssistantService.RecipeDraft recipeDraft(JsonObject body) throws Exception {
        JsonObject draftJson = ApiJson.has(body, "draft") ? body.getAsJsonObject("draft") : new JsonObject();
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (JsonObject item : ApiJson.objects(draftJson, "ingredients")) {
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(views.food(ApiJson.requiredString(item, "food")));
            ingredient.setAmount(ApiJson.requiredNumber(item, "amount"));
            ingredient.setPortion(ApiJson.string(item, "portion"));
            ingredient.setPosition(ingredients.size());
            ingredients.add(ingredient);
        }
        Double weight = ApiJson.number(draftJson, "finalWeight");
        return new DiaryAssistantService.RecipeDraft(ApiJson.string(draftJson, "name"), ingredients,
                weight != null && weight > 0 ? weight : null, ApiJson.portions(draftJson, "portions"));
    }

    private ApiResponse frying(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        DiaryAssistantService.RecipeDraft draft = recipeDraft(body);
        if (!ApiJson.has(body, "frying") || !ApiJson.has(body, "message")) {
            throw new IllegalArgumentException("frying and message are required");
        }
        JsonObject fryingJson = body.getAsJsonObject("frying");
        String oil = ApiJson.string(fryingJson, "oil");
        DiaryAssistantService.FryingDraft frying = new DiaryAssistantService.FryingDraft(
                oil == null || oil.isBlank() ? null : views.food(oil), ApiJson.number(fryingJson, "before"),
                ApiJson.number(fryingJson, "after"), ApiJson.number(fryingJson, "crumbs"),
                ApiJson.number(fryingJson, "loss"));
        JsonObject wrapped = new JsonObject();
        JsonArray messages = new JsonArray();
        messages.add(body.getAsJsonObject("message"));
        wrapped.add("messages", messages);
        List<LLMChatMessage> conversation = conversation(wrapped);
        AI ai = model(AssistantTask.FRYING, hasImages(conversation));
        DiaryAssistantService.FryingEstimate estimate = assistantService.estimateFrying(ai, draft, frying,
                conversation.getLast(), QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", estimate.text() == null ? "" : estimate.text());
        ApiJson.put(json, "crumbs", estimate.crumbs());
        ApiJson.put(json, "loss", estimate.loss());
        if (estimate.reason() != null) {
            json.addProperty("reason", estimate.reason());
        }
        return ApiJson.ok(json);
    }

    private ApiResponse recipeChat(ApiCall call) throws Exception {
        JsonArray messages = new JsonArray();
        for (RecipeChat.Message kept : recipeChatService.load(call.parameter("recipe"))) {
            JsonObject json = new JsonObject();
            json.addProperty("role", kept.role());
            json.addProperty("text", kept.text() == null ? "" : kept.text());
            json.addProperty("photos", kept.photos());
            json.addProperty("at", kept.at());
            messages.add(json);
        }
        JsonObject json = new JsonObject();
        json.add("messages", messages);
        return ApiJson.ok(json);
    }

    private ApiResponse clearRecipeChat(ApiCall call) throws Exception {
        recipeChatService.clear(call.parameter("recipe"));
        return ApiJson.done();
    }

    private JsonObject draft(DiaryAssistantService.RecipeDraft draft) throws Exception {
        JsonObject json = new JsonObject();
        ApiJson.put(json, "name", draft.name());
        json.add("ingredients", ApiJson.array(draft.ingredients(), views::ingredient));
        ApiJson.put(json, "finalWeight", draft.cookedWeight());
        json.add("portions", ApiJson.portions(draft.portions()));
        double raw = 0;
        for (RecipeIngredient ingredient : draft.ingredients()) {
            try {
                Double grams = Amounts.resolve(ingredient.getFood(), ingredient.getAmount() == null ? 0 : ingredient.getAmount(),
                        ingredient.getPortion()).grams();
                raw += grams == null ? 0 : grams;
            } catch (IllegalArgumentException e) {
                // an ingredient without weight counts nothing
            }
        }
        json.addProperty("rawWeight", ApiJson.round(raw));
        return json;
    }

    // --- kitchenware ---

    private ApiResponse cookware(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        // photo (one) or photos: with the lid and without, say
        List<byte[]> sent = new ArrayList<>();
        byte[] photo = ApiJson.bytes(body, "photo");
        if (photo != null) {
            sent.add(photo);
        }
        sent.addAll(ApiJson.bytesList(body, "photos"));
        if (sent.isEmpty()) {
            throw new IllegalArgumentException("photo is missing");
        }
        String text = ApiJson.string(body, "text");
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text == null ? "(Photos only.)" : text);
        java.util.LinkedHashMap<String, byte[]> photos = new java.util.LinkedHashMap<>();
        for (byte[] each : sent) {
            String name = "piece-" + (photos.size() + 1) + ".jpg";
            byte[] scaled = Photos.scaled(each);
            photos.put(name, scaled);
            message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", name, scaled));
        }
        DiaryAssistantService.CookwareAnswer answer = assistantService.cookwareFromPhotos(
                model(AssistantTask.COOKWARE, true), message, photos,
                QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("saved", ApiJson.array(answer.saved(), ApiViews::cookware));
        return ApiJson.ok(json);
    }

    // --- what to eat and what to cook ---

    /** The model of the suggestions, {@code null} when there is nothing at home to ask it about. */
    private AI suggesting(boolean food) throws Exception {
        return food ? model(AssistantTask.SUGGESTIONS, false) : null;
    }

    private ApiResponse eat(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        LocalDate day = ApiJson.day(ApiJson.requiredString(body, "day"));
        LocalDate today = stockService.today();
        if (day.isBefore(today)) {
            day = today;
        }
        AI ai = suggesting(advisorService.state(day) == StockState.FOOD);
        DiaryAssistantService.MealsAnswer answer = assistantService.suggestMeals(ai, day, ApiJson.string(body, "wish"),
                ApiJson.strings(body, "without"), QUIET, () -> false);
        JsonObject json = new JsonObject();
        InventoryViews.day(json, "day", day);
        json.addProperty("state", ApiJson.enumName(answer.state()));
        ApiJson.put(json, "text", answer.text());
        ApiJson.put(json, "left", answer.left());
        json.add("ideas", ApiJson.array(answer.ideas(), this::idea));
        return ApiJson.ok(json);
    }

    private JsonObject idea(DiaryAssistantService.MealIdea idea) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("title", idea.title());
        ApiJson.put(json, "why", idea.why());
        ApiJson.put(json, "mealGroup", idea.mealGroup());
        json.add("foods", ApiJson.array(idea.foods(), food -> {
            JsonObject one = new JsonObject();
            one.add("entry", proposed(food.entry()));
            StockItem item = food.lot() == null ? null : food.lot().item();
            if (item != null) {
                one.addProperty("item", item.getUuid());
                ApiJson.put(one, "place", item.isWaiting() ? null : item.getPlace().getName());
            }
            InventoryViews.day(one, "until", food.until());
            if (food.until() != null) {
                one.addProperty("dateKind", ApiJson.enumName(item == null ? StockDateKind.ESTIMATED : item.getUntilKind()));
            }
            one.addProperty("past", food.past());
            one.addProperty("leftover", food.leftover() != null);
            return one;
        }));
        json.addProperty("energy", ApiJson.round(idea.value(Nutrient.ENERGY)));
        json.addProperty("protein", ApiJson.round(idea.value(Nutrient.PROTEIN)));
        json.addProperty("carbs", ApiJson.round(idea.value(Nutrient.CARBS)));
        json.addProperty("fat", ApiJson.round(idea.value(Nutrient.FAT)));
        return json;
    }

    private ApiResponse cook(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        DiaryAssistantService.CookAnswer answer = assistantService.suggestCooking(
                suggesting(!advisorService.cookable(stockService.today()).isEmpty()), ApiJson.string(body, "wish"), QUIET,
                () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("state", ApiJson.enumName(answer.state()));
        ApiJson.put(json, "text", answer.text());
        json.add("ideas", ApiJson.array(answer.ideas(), idea -> {
            JsonObject one = new JsonObject();
            one.add("recipe", stock.match(idea.match()));
            ApiJson.put(one, "why", idea.why());
            one.add("covers", ApiJson.array(idea.covers(), stock::cover));
            return one;
        }));
        return ApiJson.ok(json);
    }

    // --- questions and the evaluation ---

    private ApiResponse chat(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        LocalDate day = ApiJson.day(ApiJson.requiredString(body, "day"));
        List<LLMChatMessage> conversation = conversation(body);
        DiaryAssistantService.ChatAnswer answer = assistantService.chat(model(AssistantTask.CHAT, hasImages(conversation)),
                day, List.of(), conversation, QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("changes", ApiJson.array(answer.changes(), stock::proposal));
        return ApiJson.ok(json);
    }

    private ApiResponse evaluate(ApiCall call) throws Exception {
        LocalDate day = ApiJson.day(call.parameter("day"));
        assistantService.evaluate(model(AssistantTask.EVALUATION, false), day, List.of(), QUIET, () -> false);
        DiaryDay saved = dayService.findDay(day);
        JsonObject json = new JsonObject();
        json.addProperty("text", saved == null || saved.getAiNote() == null ? "" : saved.getAiNote());
        return ApiJson.ok(json);
    }
}
