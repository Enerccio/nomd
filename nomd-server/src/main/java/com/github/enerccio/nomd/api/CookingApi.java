package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.CookingService.Cooked;
import com.github.enerccio.nomd.domain.service.CookingService.Plan;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cooking the user's recipes from the food at home: what so much of a recipe takes and lacks, cooking it, taking that back,
 * and the foods at home that stand for foods of recipes.
 */
public class CookingApi implements NomdApi.Area {

    /** How many of a recipe's cookings are listed. */
    private static final int LATEST = 5;

    @Autowired
    private ApiViews views;

    @Autowired
    private InventoryViews stock;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private StockService stockService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private RecipePlanService planService;

    @Override
    public List<ApiRoute> routes() {
        return new ArrayList<>(new Routes("Inventory")
                .get("/foods/{food}/cooking", "What cooking the user's recipe takes off the inventory, ingredient by ingredient, and "
                        + "what is missing; nothing is changed", this::plan)
                .post("/foods/{food}/cooking", "The recipe was cooked: takes the food off the inventory, and stores what was cooked "
                        + "when asked; the same key again cooks nothing", this::cook)
                .get("/cookings/{cooking}", "A cooking with what it took", this::cooking)
                .delete("/cookings/{cooking}", "Takes a cooking back: what it took is in the inventory again, what it stored is not",
                        this::undo)
                .getList("/inventory/stand-ins", "The foods at home that stand for a food recipes name", this::standIns)
                .post("/inventory/stand-ins", "Remembers that a food at home stands for a food recipes name", this::standFor)
                .delete("/inventory/stand-ins/{link}", "Forgets that a food stands for another one", this::forget)
                .list());
    }

    private Food recipe(ApiCall call) throws Exception {
        Food food = views.ownFood(call.parameter("food"));
        if (!food.isRecipe()) {
            throw new IllegalArgumentException("Only a recipe is cooked");
        }
        return food;
    }

    private Double amount(ApiCall call) {
        String text = call.request().query("amount");
        try {
            return text == null || text.isBlank() ? null : Double.valueOf(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("amount is a number");
        }
    }

    private ApiResponse plan(ApiCall call) throws Exception {
        Food recipe = recipe(call);
        Plan plan = cookingService.plan(recipe, cookingService.share(recipe, amount(call), call.request().query("portion")),
                null);
        JsonObject json = stock.plan(plan);
        json.addProperty("state", ApiJson.enumName(advisorService.state(stockService.today())));
        json.add("portions", ApiJson.array(cookingService.portions(recipe), portion -> {
            JsonObject one = ApiJson.portion(portion);
            one.addProperty("share", ApiJson.round(cookingService.share(recipe, 1.0, portion.key())));
            return one;
        }));
        List<PlannedRecipe> planned = planService.open().stream()
                .filter(one -> one.getRecipe().getId().equals(recipe.getId())).toList();
        if (!planned.isEmpty()) {
            json.add("plans", stock.planned(planned));
        }
        Batch storage = batchService.storage(recipe);
        if (storage != null) {
            json.add("storage", views.storage(storage));
        }
        List<JsonObject> latest = new ArrayList<>();
        for (Cooking cooking : cookingService.latest(recipe, LATEST)) {
            latest.add(stock.cooking(cookingService.of(cooking)));
        }
        json.add("cookings", ApiJson.array(latest, one -> one));
        return ApiJson.ok(json);
    }

    /** The amounts of the objects of the list, by the id in the field; {@code null} without the list. */
    private static Map<String, Double> amounts(JsonObject body, String list, String id, String amount) {
        if (!ApiJson.has(body, list)) {
            return null;
        }
        Map<String, Double> amounts = new LinkedHashMap<>();
        for (JsonObject one : ApiJson.objects(body, list)) {
            amounts.merge(ApiJson.requiredString(one, id), ApiJson.requiredNumber(one, amount), Double::sum);
        }
        return amounts;
    }

    private ApiResponse cook(ApiCall call) throws Exception {
        Food recipe = recipe(call);
        JsonObject body = ApiJson.body(call);
        List<CookingService.StandIn> standIns = new ArrayList<>();
        for (JsonObject one : ApiJson.objects(body, "standIns")) {
            standIns.add(new CookingService.StandIn(views.food(ApiJson.requiredString(one, "food")),
                    views.food(ApiJson.requiredString(one, "atHome"))));
        }
        Cooked cooked = cookingService.cook(recipe, new CookingService.Request(ApiJson.string(body, "key"),
                ApiJson.number(body, "amount"), ApiJson.string(body, "portion"), ApiJson.dayOrNull(body, "day"),
                amounts(body, "takes", "item", "amount"), amounts(body, "leftovers", "storage", "grams"), standIns,
                Boolean.TRUE.equals(ApiJson.bool(body, "store")), ApiJson.string(body, "plan")));
        return answer(cooked);
    }

    ApiResponse answer(Cooked cooked) throws Exception {
        JsonObject json = stock.cooking(cooked);
        if (cooked.storage() != null) {
            json.add("storage", views.storage(cooked.storage()));
        }
        return ApiJson.ok(json);
    }

    private Cooking find(ApiCall call) throws Exception {
        try {
            return cookingService.cooking(call.parameter("cooking"));
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
    }

    private ApiResponse cooking(ApiCall call) throws Exception {
        return answer(cookingService.of(find(call)));
    }

    private ApiResponse undo(ApiCall call) throws Exception {
        cookingService.undo(find(call));
        return ApiJson.done();
    }

    // --- what stands for what ---

    private JsonObject standIn(StockLink link) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", link.getUuid());
        json.addProperty("name", link.getPrinted() == null ? link.getText() : link.getPrinted());
        json.add("food", views.foodSummary(link.getFood()));
        return json;
    }

    private ApiResponse standIns(ApiCall call) throws Exception {
        return ApiJson.ok(ApiJson.array(linkService.standInLinks(), this::standIn));
    }

    private ApiResponse standFor(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return ApiJson.ok(standIn(linkService.standFor(views.food(ApiJson.requiredString(body, "food")),
                views.food(ApiJson.requiredString(body, "atHome")))));
    }

    private ApiResponse forget(ApiCall call) throws Exception {
        try {
            linkService.forget(call.parameter("link"));
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
        return ApiJson.done();
    }
}
