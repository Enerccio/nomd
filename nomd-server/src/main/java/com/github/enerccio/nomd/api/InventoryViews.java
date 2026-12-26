package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.collections.StockProposalKind;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.RecipeMatch;
import com.github.enerccio.nomd.ui.workspace.inventory.StockTexts;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** How the API writes the inventory: places, lots, trips, drafts. */
public class InventoryViews {

    @Autowired
    private ApiViews views;

    @Autowired
    private StockService stockService;

    @Autowired
    private Localization loc;

    public static JsonObject place(StockPlace place) {
        JsonObject json = new JsonObject();
        json.addProperty("id", place.getUuid());
        if (!place.isWaiting()) {
            ApiJson.put(json, "name", place.getName());
        }
        if (place.getKind() != null) {
            json.addProperty("kind", ApiJson.enumName(place.getKind()));
        }
        json.addProperty("waiting", place.isWaiting());
        return json;
    }

    public JsonArray items(List<Lot> lots) throws Exception {
        LocalDate today = stockService.today();
        int warn = stockService.warnDays();
        return ApiJson.array(lots, lot -> item(lot, today, warn));
    }

    public JsonObject item(Lot lot) throws Exception {
        return item(lot, stockService.today(), stockService.warnDays());
    }

    private JsonObject item(Lot lot, LocalDate today, int warn) throws Exception {
        StockItem item = lot.item();
        JsonObject json = new JsonObject();
        json.addProperty("id", item.getUuid());
        Food food = item.getFood();
        if (food != null) {
            json.add("food", views.foodSummary(food));
            json.addProperty("name", food.displayName(views.language()));
        } else {
            ApiJson.put(json, "name", item.getName());
        }
        ApiJson.put(json, "barcode", item.getBarcode());
        ApiJson.put(json, "place", item.getPlace() == null ? null : item.getPlace().getUuid());
        json.addProperty("waiting", item.isWaiting());
        json.addProperty("unit", ApiJson.enumName(item.getUnit()));
        json.addProperty("left", ApiJson.round(lot.left()));
        ApiJson.put(json, "size", item.getSize());
        ApiJson.put(json, "measure", lot.measure());
        if (item.isStaple()) {
            json.addProperty("level", ApiJson.enumName(item.getLevel()));
        }
        LocalDate until = item.getUntil();
        day(json, "until", until);
        if (until != null) {
            json.addProperty("dateKind", ApiJson.enumName(item.getUntilKind()));
        }
        day(json, "printed", item.getUntilDay());
        if (item.getUntilDay() != null) {
            json.addProperty("printedKind", ApiJson.enumName(item.getDateKind()));
        }
        json.addProperty("past", item.isPast(today));
        json.addProperty("spoiled", item.isSpoiled(today));
        json.addProperty("expiring", until != null && !until.isAfter(today.plusDays(warn)));
        day(json, "openedOn", item.getOpenedOn());
        if (item.getOpenDays() != null) {
            json.addProperty("openDays", item.getOpenDays());
        }
        day(json, "boughtOn", item.getBoughtOn());
        day(json, "frozenOn", item.getFrozenOn());
        ApiJson.put(json, "estimateNote", item.getEstimateNote());
        ApiJson.put(json, "note", item.getNote());
        ApiJson.put(json, "price", item.getPrice());
        ApiJson.put(json, "currency", item.getCurrency());
        ShoppingTrip trip = item.getTrip();
        ApiJson.put(json, "trip", trip == null ? null : trip.getUuid());
        Instant added = trip != null && trip.getDoneAt() != null ? Instant.ofEpochMilli(trip.getDoneAt())
                : item.getCreation() == null ? null : item.getCreation().toInstant();
        if (added != null) {
            ApiJson.put(json, "addedAt", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                    added.truncatedTo(ChronoUnit.SECONDS).atZone(ZoneId.systemDefault())));
        }
        if (item.isWaiting()) {
            json.addProperty("coldPlace", ApiJson.enumName(stockService.coldPlace(item)));
            StockPlace before = food == null ? null : stockService.remembered(food).place();
            ApiJson.put(json, "proposedPlace", before == null || before.isWaiting() ? null : before.getUuid());
        }
        if (item.hasPhotos()) {
            JsonArray photos = new JsonArray();
            for (ProductPhoto kind : ProductPhoto.values()) {
                if (item.getPhoto(kind) != null) {
                    photos.add(ApiJson.enumName(kind));
                }
            }
            json.add("photos", photos);
        }
        if (item.getReading() != null) {
            json.addProperty("reading", ApiJson.enumName(item.getReading()));
        }
        ApiJson.put(json, "readingError", item.getReadingError());
        ProductDraft draft = ProductDraft.of(item.getDraft());
        if (draft != null) {
            json.add("draft", draft(draft));
        }
        if (item.getStatus() == com.github.enerccio.nomd.domain.collections.StockStatus.THROWN_AWAY) {
            json.addProperty("thrownAway", true);
        }
        return json;
    }

    private JsonObject draft(ProductDraft draft) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("hasFood", draft.hasFood());
        if (draft.food() != null) {
            json.add("food", views.foodSummary(views.food(draft.food())));
        }
        ApiJson.put(json, "name", draft.name());
        ApiJson.put(json, "brand", draft.brand());
        ApiJson.put(json, "size", draft.size());
        ApiJson.put(json, "until", draft.until());
        if (draft.until() != null && draft.dateKind() != null) {
            json.addProperty("dateKind", draft.dateKind().toLowerCase(java.util.Locale.ROOT));
        }
        if (draft.openDays() != null) {
            json.addProperty("openDays", draft.openDays());
        }
        JsonArray values = new JsonArray();
        for (Nutrient nutrient : Nutrient.values()) {
            Double value = draft.values().get(nutrient.getCode());
            if (value != null) {
                JsonObject one = new JsonObject();
                one.addProperty("code", nutrient.getCode());
                one.addProperty("value", ApiJson.round(value));
                values.add(one);
            }
        }
        json.add("values", values);
        ApiJson.put(json, "text", draft.text());
        return json;
    }

    public JsonObject trip(ShoppingTrip trip) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", trip.getUuid());
        json.addProperty("open", trip.isOpen() && !trip.isDeleted());
        ApiJson.put(json, "shop", trip.getShop());
        day(json, "day", trip.getDay());
        json.add("items", trip.isDeleted() ? new JsonArray() : items(stockService.ofTrip(trip)));
        return json;
    }

    public JsonObject remembered(StockService.Remembered remembered) {
        JsonObject json = new JsonObject();
        ApiJson.put(json, "place", remembered.place() == null ? null : remembered.place().getUuid());
        if (remembered.unit() != null) {
            json.addProperty("unit", ApiJson.enumName(remembered.unit()));
        }
        ApiJson.put(json, "size", remembered.size());
        if (remembered.openDays() != null) {
            json.addProperty("openDays", remembered.openDays());
        }
        return json;
    }

    /** A change of the inventory the model proposes. */
    public JsonObject proposal(StockProposal proposal) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("kind", ApiJson.enumName(proposal.kind()));
        ApiJson.put(json, "item", proposal.item() == null ? null : proposal.item().getUuid());
        if (proposal.food() != null) {
            json.add("food", views.foodSummary(proposal.food()));
        }
        ApiJson.put(json, "name", proposal.name());
        if (proposal.unit() != null) {
            json.addProperty("unit", ApiJson.enumName(proposal.unit()));
        }
        ApiJson.put(json, "amount", proposal.amount());
        ApiJson.put(json, "size", proposal.size());
        ApiJson.put(json, "place", proposal.place() == null ? null : proposal.place().getUuid());
        day(json, "until", proposal.until());
        if (proposal.dateKind() != null) {
            json.addProperty("dateKind", ApiJson.enumName(proposal.dateKind()));
        }
        if (proposal.reason() != null) {
            json.addProperty("reason", ApiJson.enumName(proposal.reason()));
        }
        json.addProperty("frozen", proposal.frozen());
        if (proposal.kind() == StockProposalKind.COOK) {
            json.addProperty("store", proposal.store());
        }
        json.addProperty("text", StockTexts.proposal(loc, proposal));
        return json;
    }

    /** What cooking so much of a recipe takes. */
    public JsonObject plan(CookingService.Plan plan) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("recipe", ApiViews.foodId(plan.recipe()));
        json.addProperty("share", ApiJson.round(plan.share()));
        ApiJson.put(json, "weight", plan.weight());
        json.add("lines", ApiJson.array(plan.lines(), this::line));
        return json;
    }

    private JsonObject line(CookingService.Line line) throws Exception {
        Ingredient one = line.ingredient();
        JsonObject json = need(one);
        json.addProperty("have", ApiJson.enumName(one.have()));
        ApiJson.put(json, "lacking", one.lacking());
        json.addProperty("staple", one.isStaple());
        json.addProperty("last", line.last());
        json.add("takes", ApiJson.array(line.takes(), take -> {
            JsonObject taken = new JsonObject();
            taken.addProperty("item", take.lot().item().getUuid());
            taken.addProperty("amount", ApiJson.round(take.amount()));
            ApiJson.put(taken, "measure", take.measure());
            taken.addProperty("standIn", !take.lot().item().getFood().sameUuid().equals(one.food().sameUuid()));
            return taken;
        }));
        if (one.stored() != null) {
            JsonObject leftover = new JsonObject();
            leftover.addProperty("storage", one.stored().getUuid());
            ApiJson.put(leftover, "grams", line.leftover());
            json.add("leftover", leftover);
        }
        json.add("lots", items(one.lots()));
        json.add("spoiled", items(one.spoiled()));
        return json;
    }

    /** A recipe cooked, with what it took. */
    public JsonObject cooking(CookingService.Cooked cooked) throws Exception {
        Cooking cooking = cooked.cooking();
        JsonObject json = new JsonObject();
        json.addProperty("id", cooking.getUuid());
        ApiJson.put(json, "recipe", cooking.getRecipe() == null ? null : cooking.getRecipe().getUuid());
        ApiJson.put(json, "name", cooking.getName());
        day(json, "day", cooking.getDay());
        ApiJson.put(json, "share", cooking.getShare());
        ApiJson.put(json, "amount", cooking.getAmount());
        ApiJson.put(json, "portion", cooking.getPortion());
        json.add("taken", ApiJson.array(cooked.taken(), one -> {
            JsonObject taken = new JsonObject();
            taken.addProperty("item", one.item().getUuid());
            taken.addProperty("name", StockTexts.name(loc, one.item()));
            taken.addProperty("amount", ApiJson.round(one.amount()));
            taken.addProperty("unit", ApiJson.enumName(one.item().getUnit()));
            ApiJson.put(taken, "grams", one.grams());
            taken.addProperty("text", StockTexts.taken(loc, List.of(one)));
            return taken;
        }));
        json.add("leftovers", ApiJson.array(cooking.getLeftovers(), one -> {
            JsonObject leftover = new JsonObject();
            leftover.addProperty("name", one.name());
            leftover.addProperty("grams", ApiJson.round(one.grams()));
            return leftover;
        }));
        json.add("last", ApiJson.strings(cooked.last(), food -> food.displayName(views.language())));
        json.addProperty("stored", cooked.storage() != null);
        json.addProperty("undone", cooking.isDeleted());
        return json;
    }

    /** A recipe against the stock. */
    public JsonObject match(RecipeMatch match) throws Exception {
        JsonObject json = new JsonObject();
        json.add("recipe", views.foodSummary(match.recipe()));
        json.addProperty("have", match.count(Have.HAVE));
        json.addProperty("total", match.ingredients().size());
        json.add("partly", needs(match, Have.PARTLY));
        json.add("missing", needs(match, Have.MISSING));
        day(json, "until", match.until());
        json.addProperty("stored", match.stored());
        return json;
    }

    private JsonArray needs(RecipeMatch match, Have have) throws Exception {
        return ApiJson.array(match.ingredients().stream().filter(one -> one.have() == have).toList(), this::need);
    }

    private JsonObject need(Ingredient one) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("food", ApiViews.foodId(one.food()));
        json.addProperty("name", one.food().displayName(views.language()));
        ApiJson.put(json, "needed", one.needed());
        ApiJson.put(json, "available", one.available());
        json.addProperty("unit", StockTexts.measureUnit(loc, one.food()));
        json.add("maybe", items(one.named()));
        return json;
    }

    /** What covers an ingredient a recipe lacks. */
    public JsonObject cover(DiaryAssistantService.Cover cover) {
        JsonObject json = new JsonObject();
        json.addProperty("food", ApiViews.foodId(cover.ingredient()));
        json.addProperty("ingredient", cover.ingredient().displayName(views.language()));
        if (cover.item() != null) {
            json.addProperty("item", cover.item().item().getUuid());
            json.addProperty("name", StockTexts.name(loc, cover.item().item()));
            Food atHome = cover.item().item().getFood();
            ApiJson.put(json, "itemFood", atHome == null ? null : ApiViews.foodId(atHome));
        }
        json.addProperty("guess", cover.guess());
        ApiJson.put(json, "note", cover.note());
        return json;
    }

    /** The foods as lists show them. */
    public JsonArray foods(List<Food> foods) throws Exception {
        List<JsonObject> list = new ArrayList<>();
        for (Food food : foods) {
            list.add(views.foodSummary(food));
        }
        return ApiJson.array(list, json -> json);
    }

    static void day(JsonObject json, String name, LocalDate day) {
        ApiJson.put(json, name, day == null ? null : day.toString());
    }
}
