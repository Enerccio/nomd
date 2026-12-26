package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.planner.DishLine;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.service.CookingPlannerService;
import com.github.enerccio.nomd.domain.service.CookingPlannerService.State;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DishService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.ui.workspace.inventory.StockTexts;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * The conversations with the cooking planner. The model answers in the background: a message is answered at once with the
 * conversation, which is read again while it is {@code working}.
 */
public class PlannerApi implements NomdApi.Area {

    @Autowired
    private ApiViews views;

    @Autowired
    private InventoryViews inventoryViews;

    @Autowired
    private Localization loc;

    @Autowired
    private CookingPlannerService plannerService;

    @Autowired
    private DishService dishService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private WebSearchService webSearchService;

    @Autowired
    private SettingService settingService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Assistant")
                .get("/assistant/planner", "The cooking planner: the conversations kept, and what it can use", this::home)
                .post("/assistant/planner", "Begins a conversation with the cooking planner; the model answers in the background",
                        this::begin)
                .get("/assistant/planner/{chat}", "A conversation with the cooking planner, with what the model does now",
                        this::chat)
                .post("/assistant/planner/{chat}", "Says something in a conversation, or asks the last message again; the model "
                        + "answers in the background", this::say)
                .delete("/assistant/planner/{chat}", "Forgets a conversation with the cooking planner; what was confirmed in it "
                        + "stays", this::forget)
                .post("/assistant/planner/{chat}/stop", "Stops the answer; the message stays without one", this::stop)
                .put("/assistant/planner/{chat}/dishes/{dish}", "Changes how much of a proposed dish is cooked, when, and what at "
                        + "home stands for its ingredients", this::change)
                .delete("/assistant/planner/{chat}/dishes/{dish}", "Takes a proposed dish off the conversation", this::drop)
                .post("/assistant/planner/{chat}/dishes/{dish}/confirm", "Confirms a dish: saves its recipe, plans it and lets "
                        + "the shopping list follow, all of it or nothing; confirmed again it does nothing more", this::confirm)
                .list();
    }

    private ApiResponse home(ApiCall call) throws Exception {
        JsonObject json = new JsonObject();
        json.add("chats", ApiJson.array(plannerService.chats(), state -> {
            JsonObject one = new JsonObject();
            one.addProperty("id", state.id());
            one.addProperty("title", state.chat().getTitle());
            one.addProperty("at", state.chat().getMessages().getLast().at());
            one.addProperty("working", state.working());
            return one;
        }));
        ApiJson.put(json, "country", settingService.getOrCreate(UserSetting.class).getCountry());
        ApiJson.put(json, "proposedCountry", Countries.proposed(loc.getLocale()));
        json.addProperty("webSearch", webSearchService.allowed() && webSearchService.searchable());
        json.addProperty("model", assistantService.model(AssistantTask.PLANNER) != null);
        return ApiJson.ok(json);
    }

    /** The conversation of the path; not the user's or gone: 404. */
    private String id(ApiCall call) throws Exception {
        String id = call.parameter("chat");
        try {
            return plannerService.chat(id).id();
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
    }

    private static int dish(ApiCall call) {
        try {
            return Integer.parseInt(call.parameter("dish"));
        } catch (NumberFormatException e) {
            throw new ApiException(404, "No dish " + call.parameter("dish"));
        }
    }

    private void needsModel() throws Exception {
        if (assistantService.model(AssistantTask.PLANNER) == null) {
            throw new ApiException(409, "No language model is set up: an administrator adds one in the web");
        }
    }

    private ApiResponse begin(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        needsModel();
        return answer(plannerService.say(ApiJson.string(body, "id"), ApiJson.requiredString(body, "text")));
    }

    private ApiResponse say(ApiCall call) throws Exception {
        String id = id(call);
        needsModel();
        return answer(plannerService.say(id, ApiJson.string(ApiJson.body(call), "text")));
    }

    private ApiResponse chat(ApiCall call) throws Exception {
        return answer(plannerService.chat(id(call)));
    }

    private ApiResponse stop(ApiCall call) throws Exception {
        return answer(plannerService.stop(id(call)));
    }

    private ApiResponse forget(ApiCall call) throws Exception {
        plannerService.remove(id(call));
        return ApiJson.done();
    }

    private ApiResponse change(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String id = id(call);
        int number = dish(call);
        LocalDate day = ApiJson.dayOrNull(body, "day");
        if (day == null && !Boolean.TRUE.equals(ApiJson.bool(body, "someDay"))) {
            for (PlannedDish dish : plannerService.chat(id).chat().getDishes()) {
                day = dish.number() == number && dish.day() != null ? LocalDate.parse(dish.day()) : day;
            }
        }
        return answer(plannerService.change(id, number, ApiJson.number(body, "portions"), day,
                body.has("standIns") ? new HashSet<>(ApiJson.strings(body, "standIns")) : null));
    }

    private ApiResponse drop(ApiCall call) throws Exception {
        return answer(plannerService.drop(id(call), dish(call)));
    }

    private ApiResponse confirm(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String id = id(call);
        plannerService.confirm(id, dish(call), !Boolean.FALSE.equals(ApiJson.bool(body, "plan")),
                !Boolean.FALSE.equals(ApiJson.bool(body, "shopping")));
        return answer(plannerService.chat(id));
    }

    // --- the conversation ---

    private ApiResponse answer(State state) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", state.id());
        json.addProperty("title", state.chat().getTitle());
        json.addProperty("working", state.working());
        ApiJson.put(json, "progress", state.progress());
        json.addProperty("unanswered", state.isUnanswered());
        ApiJson.put(json, "error", state.chat().getError());
        json.add("messages", ApiJson.array(state.chat().getMessages(), message -> {
            JsonObject one = new JsonObject();
            one.addProperty("role", message.role());
            one.addProperty("text", message.text());
            one.addProperty("photos", message.photos());
            one.addProperty("at", message.at());
            return one;
        }));
        json.add("questions", ApiJson.array(state.chat().getQuestions(), question -> {
            JsonObject one = new JsonObject();
            one.addProperty("question", question.question());
            one.add("choices", ApiJson.array(question.choices(), choice -> {
                JsonObject answer = new JsonObject();
                answer.addProperty("text", choice.text());
                ApiJson.put(answer, "detail", choice.detail());
                ApiJson.put(answer, "url", choice.url());
                return answer;
            }));
            one.addProperty("several", question.several());
            return one;
        }));
        json.add("dishes", ApiJson.array(state.chat().getDishes().stream().filter(dish -> dish.state() != DishState.DROPPED)
                .toList(), dish -> dish(dish)));
        return ApiJson.ok(json);
    }

    private JsonObject dish(PlannedDish dish) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("number", dish.number());
        json.addProperty("state", ApiJson.enumName(dish.state()));
        json.addProperty("name", dish.name());
        json.addProperty("origin", ApiJson.enumName(dish.origin()));
        ApiJson.put(json, "source", dish.source());
        Food recipe = dish.recipe() == null ? null : dishService.food(dish.recipe());
        if (recipe != null) {
            json.add("recipe", views.foodSummary(recipe));
        }
        json.addProperty("asItIs", dish.isAsItIs());
        Food saved = dish.saved() == null ? null : dishService.food(dish.saved());
        if (saved != null) {
            json.add("saved", views.foodSummary(saved));
        }
        json.addProperty("planned", dish.planned() != null);
        ApiJson.put(json, "servings", dish.servings());
        json.addProperty("portions", ApiJson.round(dish.portions()));
        if (!dish.isProposed()) {
            ApiJson.put(json, "day", dish.day());
            for (String none : List.of("items", "standIns", "unknown")) {
                json.add(none, new JsonArray());
            }
            return json;
        }
        DishService.Card card;
        try {
            card = dishService.card(dish);
        } catch (IllegalArgumentException e) {
            // a food of it was deleted since: it can still be dropped, or proposed again
            json.add("items", new JsonArray());
            json.add("standIns", new JsonArray());
            json.add("unknown", ApiJson.strings(List.of(e.getMessage()), text -> text));
            return json;
        }
        InventoryViews.day(json, "day", card.day());
        ApiJson.put(json, "steps", dish.steps() != null ? dish.steps() : dish.isAsItIs() && recipe != null ? recipe.getNotes()
                : null);
        for (Map.Entry<String, Nutrient> one : Map.of("energy", Nutrient.ENERGY, "protein", Nutrient.PROTEIN, "carbs",
                Nutrient.CARBS, "fat", Nutrient.FAT, "fiber", Nutrient.FIBER).entrySet()) {
            ApiJson.put(json, one.getKey(), card.portion().get(one.getValue()));
        }
        ApiJson.put(json, "left", card.left());
        Map<String, DishLine> replaced = new HashMap<>();
        for (int i = 0; dish.ingredients() != null && i < dish.ingredients().size(); i++) {
            if (dish.ingredients().get(i).insteadOf() != null) {
                replaced.put(card.rows().get(i).getFood().sameUuid(), dish.ingredients().get(i));
            }
        }
        json.add("items", ApiJson.array(card.stock(), one -> item(one, replaced.get(one.food().sameUuid()))));
        json.add("standIns", ApiJson.array(card.standIns().stream().filter(one -> one.lot() != null && one.ingredient() != null)
                .toList(), one -> {
            JsonObject stand = new JsonObject();
            stand.addProperty("item", one.standIn().item());
            stand.addProperty("name", StockTexts.name(loc, one.lot().item()));
            stand.addProperty("ingredient", one.ingredient().displayName(views.language()));
            stand.addProperty("accepted", one.standIn().accepted());
            return stand;
        }));
        json.add("unknown", ApiJson.strings(card.unknown(), food -> food.displayName(views.language())));
        return json;
    }

    private JsonObject item(StockAdvisorService.Ingredient one, DishLine replaced) throws Exception {
        JsonObject json = new JsonObject();
        if (one.food().getId() != null || one.food().getSourceId() != null) {
            json.addProperty("food", ApiViews.foodId(one.food()));
        }
        json.addProperty("name", one.food().displayName(views.language()));
        json.addProperty("have", ApiJson.enumName(one.have()));
        ApiJson.put(json, "needed", one.needed());
        ApiJson.put(json, "available", one.available());
        ApiJson.put(json, "lacking", one.lacking());
        json.addProperty("unit", StockTexts.measureUnit(loc, one.food()));
        ApiJson.put(json, "standsFor", one.standsFor() == null ? null : one.standsFor().displayName(views.language()));
        if (replaced != null) {
            json.addProperty("insteadOf", replaced.insteadOf());
            ApiJson.put(json, "effect", replaced.effect());
        }
        json.add("maybe", inventoryViews.items(one.named()));
        json.addProperty("spoiled", !one.spoiled().isEmpty());
        return json;
    }
}
