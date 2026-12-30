package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

/**
 * The storage of the user's recipes (the fridge, the freezer): what is stored, storing a recipe, its container, place,
 * the day it was made and how long it keeps, weighing what is left, eating it up or throwing it away, and the
 * language model's gauge of how long it keeps. Logging by what is left is the diary's ({@code remaining} of an entry).
 */
public class StorageApi implements NomdApi.Area {

    @Autowired
    private ApiViews views;

    @Autowired
    private BatchService batchService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private AssistantApi assistantApi;

    @Override
    public List<ApiRoute> routes() {
        List<ApiRoute> routes = new ArrayList<>(new Routes("Kitchenware")
                .getList("/storage", "The user's stored recipes (what is in the fridge and the freezer), oldest first",
                        this::stored)
                .post("/foods/{food}/storage", "Stores a recipe of the user's (madeOn: the day it was made, else today);"
                        + " its storage when it is stored already", this::store)
                .put("/foods/{food}/storage", "Sets a stored recipe's container and the days it keeps (left out: "
                        + "none, not known), its place and the day it was made (left out: as they are)", this::change)
                .post("/foods/{food}/storage/weigh", "Weighs what is left of a stored recipe in its container (or in "
                        + "the piece moveTo it was moved into); nothing is logged", this::weigh)
                .post("/foods/{food}/storage/close", "A stored recipe eaten up (finished) or thrown away (discarded)",
                        this::close)
                .put("/foods/{food}/eaten", "Marks a recipe of the user's eaten up or not, stored or never stored: on closes "
                        + "its storage, off opens the last one again", this::eaten)
                .list());
        routes.addAll(new Routes("Assistant")
                .post("/assistant/storage", "A turn of gauging how long a stored recipe keeps: the model's answer and "
                        + "the storage as it set it", this::gauge)
                .list());
        return routes;
    }

    private ApiResponse stored(ApiCall call) throws Exception {
        List<JsonObject> list = new ArrayList<>();
        for (Batch batch : batchService.findOpen()) {
            if (!batch.getRecipe().isDeleted()) {
                list.add(views.storage(batch));
            }
        }
        return ApiJson.ok(ApiJson.array(list, json -> json));
    }

    /** The user's recipe a call names. */
    private Food recipe(ApiCall call) throws Exception {
        Food food = views.ownFood(call.parameter("food"));
        if (!food.isRecipe()) {
            throw new IllegalArgumentException("Only a recipe is stored");
        }
        return food;
    }

    /** The recipe's storage; 404 when it is not stored. */
    private Batch storage(Food recipe) throws Exception {
        Batch batch = batchService.storage(recipe);
        if (batch == null) {
            throw new ApiException(404, "The recipe is not stored");
        }
        return batch;
    }

    private Cookware piece(String id) throws Exception {
        if (id == null || id.isBlank()) {
            return null;
        }
        Cookware piece = cookwareService.findForUser(id);
        if (piece == null || piece.isDeleted()) {
            throw new ApiException(404, "No piece " + id);
        }
        return piece;
    }

    private ApiResponse store(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return ApiJson.ok(views.storage(batchService.store(recipe(call), ApiJson.dayOrNull(body, "madeOn"))));
    }

    private ApiResponse change(ApiCall call) throws Exception {
        Food recipe = recipe(call);
        Batch batch = storage(recipe);
        JsonObject body = ApiJson.body(call);
        // the storage as it is to be: no container, no days when left out
        Cookware container = piece(ApiJson.string(body, "cookware"));
        StoragePlace place = ApiJson.enumOf(StoragePlace.class, ApiJson.string(body, "place"));
        Double days = ApiJson.number(body, "keepForDays");
        Integer keep = days == null ? null : (int) Math.round(days);
        return ApiJson.ok(views.storage(batchService.change(batch, container, place,
                ApiJson.dayOrNull(body, "madeOn"), keep)));
    }

    private ApiResponse weigh(ApiCall call) throws Exception {
        Batch batch = storage(recipe(call));
        JsonObject body = ApiJson.body(call);
        return ApiJson.ok(views.storage(batchService.weigh(batch, ApiJson.requiredNumber(body, "scale"),
                Boolean.TRUE.equals(ApiJson.bool(body, "withLid")), piece(ApiJson.string(body, "moveTo")))));
    }

    private ApiResponse close(ApiCall call) throws Exception {
        Batch batch = storage(recipe(call));
        BatchStatus status = ApiJson.enumOf(BatchStatus.class, ApiJson.requiredString(ApiJson.body(call), "status"));
        if (status == null || status == BatchStatus.OPEN) {
            throw new IllegalArgumentException("status is finished or discarded");
        }
        return ApiJson.ok(views.storage(batchService.close(batch, status, null)));
    }

    private ApiResponse eaten(ApiCall call) throws Exception {
        Food recipe = recipe(call);
        Boolean eaten = ApiJson.bool(ApiJson.body(call), "eaten");
        if (eaten == null) {
            throw new IllegalArgumentException("eaten is missing");
        }
        batchService.setEatenUp(List.of(recipe), eaten);
        return ApiJson.ok(views.food(recipe));
    }

    private ApiResponse gauge(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Food recipe = views.ownFood(ApiJson.requiredString(body, "food"));
        DiaryAssistantService.StorageAnswer answer = assistantService.gaugeStorage(
                assistantApi.model(AssistantTask.STORAGE, false), recipe,
                AssistantApi.conversation(body), (name, arguments) -> { }, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text());
        json.add("storage", views.storage(answer.storage()));
        return ApiJson.ok(json);
    }
}
