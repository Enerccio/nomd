package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

/** The recipes planned to cook, and the shopping list, which phones tick in the shop. */
public class ShoppingApi implements NomdApi.Area {

    private static final int OFFERS = 40;

    @Autowired
    private ApiViews views;

    @Autowired
    private InventoryViews stock;

    @Autowired
    private CookingApi cookingApi;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private ShoppingListService listService;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private StockLinkService linkService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Inventory")
                .getList("/plans", "The recipes to be cooked, by day, those without a day last; each reserves the food at home "
                        + "it needs, and counts nothing in the diary", this::plans)
                .post("/plans", "Plans one of the user's recipes; the same key again plans nothing", this::plan)
                .put("/plans/{plan}", "Changes how much is planned, for when, and whether what is missing is on the shopping "
                        + "list (a field left out keeps its value)", this::changePlan)
                .delete("/plans/{plan}", "Cancels a planned recipe: what it reserved is free, what it put on the shopping list "
                        + "is not on it any more", this::cancelPlan)
                .post("/plans/{plan}/cooked", "The planned recipe was cooked today, as much as was planned; sent again it "
                        + "cooks nothing more", this::cookPlan)
                .get("/shopping/list", "The shopping list, with what ran out as offers and the planned recipes",
                        this::list)
                .post("/shopping/list", "Puts a food, or words, on the shopping list; the same key again adds nothing. The answer "
                        + "is the list", this::add)
                .put("/shopping/list/{item}", "Changes a row, which is the user's from now on: planned recipes change it no more "
                        + "(a field left out keeps its value). The answer is the list", this::change)
                .delete("/shopping/list/{item}", "Takes a row off the shopping list; planned recipes do not bring it back. The "
                        + "answer is the list", this::remove)
                .post("/shopping/list/{item}/tick", "Ticks a row, or takes the tick back; the same key again does nothing. Loose "
                        + "goods come into the basket of the trip by it. The answer is the list", this::tick)
                .list();
    }

    private interface Finder<T> {
        T find() throws Exception;
    }

    private static <T> T found(Finder<T> finder) throws Exception {
        try {
            return finder.find();
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
    }

    // --- planned recipes ---

    private ApiResponse plans(ApiCall call) throws Exception {
        return ApiJson.ok(stock.planned(planService.open()));
    }

    private ApiResponse answer(PlannedRecipe planned) throws Exception {
        return ApiJson.ok(stock.planned(List.of(planned)).get(0).getAsJsonObject());
    }

    private PlannedRecipe planOf(ApiCall call) throws Exception {
        return found(() -> planService.planned(call.parameter("plan")));
    }

    private ApiResponse plan(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Boolean shopping = ApiJson.bool(body, "shopping");
        return answer(planService.plan(views.ownFood(ApiJson.requiredString(body, "recipe")), new RecipePlanService.Wish(
                ApiJson.number(body, "amount"), ApiJson.string(body, "portion"), ApiJson.dayOrNull(body, "day"),
                shopping == null || shopping), ApiJson.string(body, "key")));
    }

    private ApiResponse changePlan(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        PlannedRecipe planned = planOf(call);
        // so many of something else: the portion comes with its amount
        boolean amount = ApiJson.number(body, "amount") != null;
        Boolean shopping = ApiJson.bool(body, "shopping");
        return answer(planService.change(planned, new RecipePlanService.Wish(
                amount ? ApiJson.number(body, "amount") : planned.getAmount(),
                amount ? ApiJson.string(body, "portion") : planned.getPortion(),
                Boolean.TRUE.equals(ApiJson.bool(body, "someDay")) ? null
                        : ApiJson.dayOrNull(body, "day") != null ? ApiJson.dayOrNull(body, "day") : planned.getDay(),
                shopping == null ? planned.isShopping() : shopping)));
    }

    private ApiResponse cancelPlan(ApiCall call) throws Exception {
        planService.cancel(planOf(call));
        return ApiJson.done();
    }

    private ApiResponse cookPlan(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return cookingApi.answer(planService.cooked(planOf(call), ApiJson.string(body, "key"), ApiJson.bool(body, "store")));
    }

    // --- the list ---

    private ApiResponse list(ApiCall call) throws Exception {
        return list();
    }

    private ApiResponse list() throws Exception {
        Map<String, List<Food>> standIns = linkService.standIns();
        JsonObject json = new JsonObject();
        json.add("items", ApiJson.array(listService.rows(), row -> stock.shopping(row, standIns)));
        json.add("offers", ApiJson.array(listService.offers(OFFERS), offer -> {
            JsonObject one = new JsonObject();
            Food food = offer.item().getFood();
            if (food != null) {
                one.add("food", views.foodSummary(food));
            }
            one.addProperty("name", food != null ? food.displayName(views.language()) : offer.item().getName());
            one.addProperty("low", offer.low());
            return one;
        }));
        json.add("plans", stock.planned(planService.open()));
        ShoppingTrip trip = tripService.current();
        ApiJson.put(json, "trip", trip == null ? null : trip.getUuid());
        return ApiJson.ok(json);
    }

    private static StockUnit unit(JsonObject body) {
        return ApiJson.enumOf(StockUnit.class, ApiJson.string(body, "unit"));
    }

    private Food food(JsonObject body) throws Exception {
        String food = ApiJson.string(body, "food");
        return food == null ? null : views.food(food);
    }

    private ApiResponse add(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        listService.add(new ShoppingListService.NewItem(food(body), ApiJson.string(body, "name"), unit(body),
                ApiJson.number(body, "amount"), ApiJson.number(body, "size"), ApiJson.bool(body, "notFood"),
                Boolean.TRUE.equals(ApiJson.bool(body, "ranOut")) ? ShoppingItemOrigin.RAN_OUT : ShoppingItemOrigin.HAND,
                ApiJson.string(body, "key")));
        return list();
    }

    private ShoppingItem rowOf(ApiCall call) throws Exception {
        return found(() -> listService.row(call.parameter("item"))).item();
    }

    private ApiResponse change(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        ShoppingItem item = rowOf(call);
        Double amount = ApiJson.number(body, "amount");
        Double size = ApiJson.number(body, "size");
        StockUnit unit = unit(body);
        if (Boolean.TRUE.equals(ApiJson.bool(body, "noAmount"))) {
            amount = null;
            unit = null;
            size = null;
        } else {
            amount = amount == null ? item.getAmount() : amount;
            size = size == null && (unit == null || unit == item.getUnit()) ? item.getSize() : size;
            unit = unit == null ? item.getUnit() : unit;
        }
        listService.change(item, food(body), ApiJson.string(body, "name"), unit, amount, size, ApiJson.bool(body, "notFood"));
        return list();
    }

    private ApiResponse remove(ApiCall call) throws Exception {
        listService.remove(rowOf(call));
        return list();
    }

    private ApiResponse tick(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String row = call.parameter("item");
        String key = ApiJson.requiredString(body, "key");
        if (Boolean.FALSE.equals(ApiJson.bool(body, "ticked"))) {
            listService.untick(row, key, ApiJson.string(body, "of"));
            return list();
        }
        Food food = null;
        try {
            food = food(body);
        } catch (ApiException | IllegalArgumentException e) {
            // gone since the phone read the list: its name is told too
        }
        listService.tick(new ShoppingListService.Tick(key, row, ApiJson.string(body, "trip"), ApiJson.string(body, "scan"),
                Boolean.TRUE.equals(ApiJson.bool(body, "remember")), food, ApiJson.string(body, "name"), unit(body),
                ApiJson.number(body, "amount"), ApiJson.number(body, "size"), ApiJson.bool(body, "notFood")));
        return list();
    }
}
