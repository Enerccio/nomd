package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Supplement stacks and kitchenware in the API: listing, creating, changing and removing them, and a piece's photo.
 */
public class SupplementsApi implements NomdApi.Area {

    @Autowired
    private ApiViews views;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private ResourceService resourceService;

    @Override
    public List<ApiRoute> routes() {
        List<ApiRoute> routes = new ArrayList<>(new Routes("Supplements")
                .getList("/stacks", "The user's supplement stacks", call ->
                        ApiJson.ok(ApiJson.array(stackService.findStacks(), this::stack)))
                .post("/stacks", "Creates a stack", call -> saveStack(new SupplementStack(), ApiJson.body(call)))
                .put("/stacks/{stack}", "Changes a stack", call -> saveStack(stack(call), ApiJson.body(call)))
                .delete("/stacks/{stack}", "Removes a stack", call -> {
                    stackService.delete(stack(call), false);
                    return ApiJson.done();
                })
                .list());
        routes.addAll(new Routes("Kitchenware")
                .getList("/cookware", "The user's pots, pans, bowls and boxes", call ->
                        ApiJson.ok(ApiJson.array(cookwareService.findPieces(), ApiViews::cookware)))
                .post("/cookware", "Creates a piece (photos in base64)", call -> savePiece(new Cookware(), ApiJson.body(call)))
                .put("/cookware/{piece}", "Changes a piece, adds photos and takes them off", call -> savePiece(piece(call), ApiJson.body(call)))
                .delete("/cookware/{piece}", "Removes a piece", call -> {
                    cookwareService.delete(piece(call), false);
                    return ApiJson.done();
                })
                .get("/cookware/{piece}/photo", "The piece's main photo (the image)", this::piecePhoto)
                .get("/cookware/{piece}/photos/{photo}", "One of the piece's photos (the image)", this::piecePhotoOf)
                .list());
        return routes;
    }

    // --- stacks ---

    private SupplementStack stack(ApiCall call) throws Exception {
        SupplementStack stack = stackService.findForUser(call.parameter("stack"));
        if (stack == null || stack.isDeleted()) {
            throw new ApiException(404, "No stack " + call.parameter("stack"));
        }
        return stack;
    }

    JsonObject stack(SupplementStack stack) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", stack.getUuid());
        json.addProperty("name", stack.getName());
        JsonArray items = new JsonArray();
        for (SupplementStackService.Item item : stackService.items(stack)) {
            JsonObject entry = new JsonObject();
            entry.add("food", views.foodSummary(item.food()));
            entry.addProperty("amount", ApiJson.round(item.amount()));
            ApiJson.put(entry, "portion", item.portion());
            items.add(entry);
        }
        json.add("items", items);
        JsonArray days = new JsonArray();
        if (stack.getDays() != null) {
            for (DayOfWeek day : DayOfWeek.values()) {
                if (stack.getDays().contains(day)) {
                    days.add(day.name().toLowerCase(Locale.ROOT));
                }
            }
        }
        json.add("days", days);
        ApiJson.put(json, "time", stack.getTime());
        json.addProperty("autoLog", stack.isAutoLog());
        ApiJson.put(json, "activeFrom", stack.getActiveFrom() == null ? null : stack.getActiveFrom().toString());
        ApiJson.put(json, "activeTo", stack.getActiveTo() == null ? null : stack.getActiveTo().toString());
        return json;
    }

    private ApiResponse saveStack(SupplementStack stack, JsonObject body) throws Exception {
        if (body.has("name") || stack.getName() == null) {
            stack.setName(ApiJson.requiredString(body, "name"));
        }
        if (body.has("days")) {
            Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
            for (String day : ApiJson.strings(body, "days")) {
                days.add(ApiJson.enumOf(DayOfWeek.class, day));
            }
            stack.setDays(days);
        }
        if (body.has("time")) {
            stack.setTime(DiaryApi.time(ApiJson.string(body, "time")));
        }
        if (body.has("autoLog")) {
            stack.setAutoLog(Boolean.TRUE.equals(ApiJson.bool(body, "autoLog")));
        }
        if (body.has("activeFrom")) {
            stack.setActiveFrom(ApiJson.dayOrNull(body, "activeFrom"));
        }
        if (body.has("activeTo")) {
            stack.setActiveTo(ApiJson.dayOrNull(body, "activeTo"));
        }
        List<SupplementStackService.Item> items;
        if (body.has("items")) {
            items = new ArrayList<>();
            for (JsonObject item : ApiJson.objects(body, "items")) {
                items.add(new SupplementStackService.Item(views.food(ApiJson.requiredString(item, "food")),
                        ApiJson.requiredNumber(item, "amount"), ApiJson.string(item, "portion")));
            }
        } else {
            items = stack.getId() == null ? List.of() : stackService.items(stack);
        }
        return ApiJson.ok(stack(stackService.saveStack(stack, items)));
    }

    // --- kitchenware ---

    private Cookware piece(ApiCall call) throws Exception {
        Cookware piece = cookwareService.findForUser(call.parameter("piece"));
        if (piece == null || piece.isDeleted()) {
            throw new ApiException(404, "No piece " + call.parameter("piece"));
        }
        return piece;
    }

    private ApiResponse savePiece(Cookware piece, JsonObject body) throws Exception {
        if (body.has("name") || piece.getName() == null) {
            piece.setName(ApiJson.requiredString(body, "name"));
        }
        if (body.has("emptyWeight")) {
            piece.setEmptyWeight(ApiJson.number(body, "emptyWeight"));
        }
        if (body.has("lidWeight")) {
            piece.setLidWeight(ApiJson.number(body, "lidWeight"));
        }
        // photo (one) and photos are added to the piece's photos; removePhotos takes those off (by id)
        List<byte[]> added = new ArrayList<>();
        byte[] photo = ApiJson.bytes(body, "photo");
        if (photo != null) {
            added.add(photo);
        }
        added.addAll(ApiJson.bytesList(body, "photos"));
        Cookware saved = cookwareService.savePiece(piece, added.isEmpty() ? null : "photo.jpg",
                added.isEmpty() ? null : Photos.scaled(added.getFirst()));
        for (byte[] more : added.subList(Math.min(1, added.size()), added.size())) {
            saved = cookwareService.savePiece(saved, "photo.jpg", Photos.scaled(more));
        }
        for (String removed : ApiJson.strings(body, "removePhotos")) {
            saved = cookwareService.removePhoto(saved, removed);
        }
        return ApiJson.ok(ApiViews.cookware(saved));
    }

    private ApiResponse piecePhotoOf(ApiCall call) throws Exception {
        Cookware piece = piece(call);
        String photo = call.parameter("photo");
        Resource resource = piece.getPhotos().contains(photo)
                ? cookwareService.photos(piece).stream().filter(r -> r.getUuid().equals(photo)).findFirst().orElse(null)
                : null;
        if (resource == null) {
            throw new ApiException(404, piece.getName() + " has no photo " + photo);
        }
        return FoodsApi.image(resource, resourceService.getResourceData(resource));
    }

    private ApiResponse piecePhoto(ApiCall call) throws Exception {
        Cookware piece = piece(call);
        Resource resource = cookwareService.photo(piece);
        if (resource == null) {
            throw new ApiException(404, piece.getName() + " has no photo");
        }
        return FoodsApi.image(resource, resourceService.getResourceData(resource));
    }
}
