package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.collections.StockProposalKind;
import com.github.enerccio.nomd.domain.collections.StockTakeReason;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The inventory (the food at home, its places, dates and what is left), shopping trips with what the camera scans, the
 * photos of products nobody knows, and what was thrown away.
 */
public class InventoryApi implements NomdApi.Area {

    private static final int LOOSE = 60;
    private static final int USED_UP = 100;
    private static final int MAX_WARN_DAYS = 60;

    @Autowired
    private ApiViews views;

    @Autowired
    private InventoryViews stock;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private StockScanService scanService;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReceiptReadingService readingService;

    @Autowired
    private ReceiptsApi receiptsApi;

    @Autowired
    private DiaryApi diaryApi;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private AssistantApi assistantApi;

    @Autowired
    private SettingService settingService;

    @Override
    public List<ApiRoute> routes() {
        List<ApiRoute> routes = new ArrayList<>(new Routes("Inventory")
                .get("/inventory", "What the user has at home: the places, the food with what is left and its "
                        + "dates, the stored recipes, the trip that goes on, the receipts to confirm",
                        this::inventory)
                .put("/inventory/settings", "The settings of the inventory (a field left out keeps its value)",
                        this::changeSettings)
                .post("/inventory/places", "Adds a place",
                        this::addPlace)
                .put("/inventory/places/{place}", "Renames a place or changes its kind",
                        this::changePlace)
                .delete("/inventory/places/{place}", "Removes a place; what is there waits to be put away",
                        this::removePlace)
                .post("/inventory/places/arrange", "Puts the places into an order",
                        this::arrangePlaces)
                .getList("/inventory/loose", "The foods without a barcode the user has had, the most often bought first",
                        this::loose)
                .get("/inventory/barcode/{barcode}", "The food of a barcode: the user's, the databases', or Open Food Facts' asked "
                        + "online",
                        this::barcode)
                .get("/foods/{food}/stock", "The food in the inventory: its lots, and how it was kept the last time",
                        this::ofFood)
                .post("/inventory/items", "Adds food to the inventory",
                        this::add)
                .get("/inventory/items/{item}", "A lot of food",
                        this::item)
                .put("/inventory/items/{item}", "Changes a lot (a field left out keeps its value)",
                        this::change)
                .delete("/inventory/items/{item}", "Removes a lot added by mistake (thrown away: discard)",
                        this::remove)
                .getList("/inventory/items/{item}/moves", "What happened to a lot, the latest first",
                        this::moves)
                .post("/inventory/items/{item}/open", "Opens a package: one of several becomes a lot of its own, the answer",
                        this::open)
                .post("/inventory/items/{item}/close", "The package was not opened after all",
                        this::close)
                .post("/inventory/items/{item}/take", "Takes some without logging it",
                        this::take)
                .post("/inventory/items/{item}/discard", "Throws some of a lot away, or all of it, which closes it",
                        this::discard)
                .post("/inventory/items/{item}/ranout", "The food ran out: every lot of it is emptied, as a correction, not thrown away",
                        this::ranOut)
                .post("/inventory/proposals", "Does the changes of the inventory the model proposed and the user confirmed, all of "
                        + "them or none; the lots after it",
                        this::proposals)
                .get("/inventory/cookable", "The user's recipes that use food at home, with what is missing, the best match "
                        + "first",
                        this::cookable)
                .getList("/inventory/used-up", "The foods the user had and has no more, the latest lot of each",
                        this::usedUp)
                .post("/inventory/items/{item}/restore", "Takes back the last throwing away, or that the food ran out",
                        this::restore)
                .post("/inventory/items/{item}/move", "Moves a lot, or a part of it, to another place",
                        this::move)
                .post("/inventory/items/{item}/put", "Puts a waiting lot, or a part of it, away, with its date; food kept as a "
                        + "staple refills the staple, the answer then",
                        this::put)
                .post("/inventory/items/{item}/estimate", "A turn of estimating how long the food keeps where it is: the model's answer "
                        + "and the lot with the estimate",
                        this::estimate)
                .post("/inventory/items/{item}/lookup", "Looks the barcode of an unknown product up again",
                        this::lookup)
                .get("/inventory/items/{item}/photos/{photo}", "A photo of an unknown product: front, label or date (the image)",
                        this::photo)
                .put("/inventory/items/{item}/photos/{photo}", "Keeps a photo of an unknown product: front, label or date (base64 in photo)",
                        this::keepPhoto)
                .post("/inventory/items/{item}/read", "Has the photos of an unknown product read now, in the background",
                        this::read)
                .post("/inventory/items/{item}/confirm", "Confirms what was read from the photos: the lot gets its food (created now "
                        + "when it is new) and its date",
                        this::confirm)
                .post("/inventory/items/{item}/drop", "Drops what was read from the photos",
                        this::drop)
                .post("/inventory/read", "Has the photos of every unknown product read now, in the background",
                        this::readAll)
                .post("/inventory/dates", "Reads the dates of packages from photos and says which lots they are; nothing "
                        + "is set",
                        this::dates)
                .post("/shopping/trips", "The trip that goes on, begun now when there is none",
                        this::beginTrip)
                .get("/shopping/trips/{trip}", "A shopping trip with what is in it (trip: its id, or open)",
                        this::trip)
                .put("/shopping/trips/{trip}", "Says which shop it is",
                        this::changeTrip)
                .delete("/shopping/trips/{trip}", "Drops the open trip with its basket",
                        this::dropTrip)
                .post("/shopping/trips/{trip}/scan", "Puts something into the basket: a scanned code (again: one more), or loose "
                        + "goods (trip: its id, or open: the one that goes on, begun when there is none)",
                        this::scan)
                .post("/shopping/trips/{trip}/done", "The shopping is done: its food is in the stock and waits to be put away",
                        this::finishTrip)
                .post("/shopping/scans/{scan}/count", "One more or fewer of what a scan (its key, or the lot's id) put into the basket",
                        this::count)
                .put("/shopping/scans/{scan}/photos/{photo}", "Keeps a photo of the product a scan (its key, or the lot's id) found nobody knows: front, label "
                        + "or date",
                        this::scanPhoto)
                .list());
        routes.addAll(new Routes("Diary")
                .put("/entries/{entry}/stock", "Whether the entry is taken off the inventory; off puts back what it took",
                        this::entryStock)
                .list());
        routes.addAll(new Routes("Profile")
                .get("/statistics/wasted", "The food thrown away from from to to (default the last 30 days)",
                        this::wasted)
                .list());
        return routes;
    }

    // --- everything at home ---

    private ApiResponse inventory(ApiCall call) throws Exception {
        scanService.resume();
        readingService.resume();
        JsonObject json = new JsonObject();
        json.addProperty("today", stockService.today().toString());
        json.add("settings", settings());
        json.add("places", ApiJson.array(placeService.places(), InventoryViews::place));
        json.add("items", stock.items(stockService.stock()));
        List<JsonObject> stored = new ArrayList<>();
        for (Batch batch : batchService.findOpen()) {
            if (!batch.getRecipe().isDeleted()) {
                stored.add(views.storage(batch));
            }
        }
        json.add("stored", ApiJson.array(stored, one -> one));
        json.add("receipts", ApiJson.array(receiptService.open(), receiptsApi::summary));
        ShoppingTrip trip = tripService.current();
        if (trip != null) {
            json.add("trip", stock.trip(trip));
        }
        return ApiJson.ok(json);
    }

    private JsonObject settings() throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("warnDays", stockService.warnDays());
        json.addProperty("readPhotos", settingService.getOrCreate(UserSetting.class).isStockPhotosRead());
        return json;
    }

    private ApiResponse changeSettings(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        Integer days = ApiJson.integer(body, "warnDays");
        if (days != null) {
            if (days < 0 || days > MAX_WARN_DAYS) {
                throw new IllegalArgumentException("warnDays is 0 to " + MAX_WARN_DAYS);
            }
            setting.setStockWarnDays(days);
        }
        Boolean read = ApiJson.bool(body, "readPhotos");
        if (read != null) {
            setting.setStockPhotosRead(read);
        }
        settingService.save(setting);
        return ApiJson.ok(settings());
    }

    // --- the places ---

    private StockPlace place(String id) throws Exception {
        return id == null ? null : found(() -> placeService.place(id));
    }

    private ApiResponse addPlace(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        StoragePlace kind = ApiJson.enumOf(StoragePlace.class, ApiJson.string(body, "kind"));
        return ApiJson.ok(InventoryViews.place(placeService.add(ApiJson.requiredString(body, "name"),
                kind == null ? StoragePlace.ROOM : kind)));
    }

    private ApiResponse changePlace(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        StockPlace place = place(call.parameter("place"));
        String name = ApiJson.string(body, "name");
        StoragePlace kind = ApiJson.enumOf(StoragePlace.class, ApiJson.string(body, "kind"));
        return ApiJson.ok(InventoryViews.place(placeService.change(place, name == null ? place.getName() : name,
                kind == null ? place.getKind() : kind)));
    }

    private ApiResponse removePlace(ApiCall call) throws Exception {
        placeService.remove(place(call.parameter("place")));
        return ApiJson.done();
    }

    private ApiResponse arrangePlaces(ApiCall call) throws Exception {
        List<StockPlace> order = new ArrayList<>();
        for (String id : ApiJson.strings(ApiJson.body(call), "places")) {
            order.add(place(id));
        }
        return ApiJson.ok(ApiJson.array(placeService.arrange(order), InventoryViews::place));
    }

    // --- what a food is and how it was kept ---

    private ApiResponse loose(ApiCall call) throws Exception {
        return ApiJson.ok(stock.foods(stockService.loose(LOOSE)));
    }

    private ApiResponse barcode(ApiCall call) throws Exception {
        StockScanService.Found found = scanService.identify(call.parameter("barcode"));
        JsonObject json = new JsonObject();
        json.addProperty("lookup", ApiJson.enumName(found.lookup()));
        if (found.food() != null) {
            json.add("food", views.foodSummary(found.food()));
            json.add("remembered", stock.remembered(stockService.remembered(found.food())));
        }
        return ApiJson.ok(json);
    }

    private ApiResponse ofFood(ApiCall call) throws Exception {
        Food food = views.food(call.parameter("food"));
        JsonObject json = new JsonObject();
        json.add("items", stock.items(food.getId() == null ? List.of() : stockService.ofFood(food)));
        json.add("remembered", stock.remembered(stockService.remembered(food)));
        return ApiJson.ok(json);
    }

    // --- the lots ---

    private interface Finder<T> {
        T find() throws Exception;
    }

    /** What an id of the path names; not the user's or gone: 404. */
    private static <T> T found(Finder<T> finder) throws Exception {
        try {
            return finder.find();
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
    }

    private StockItem lot(ApiCall call) throws Exception {
        return found(() -> stockService.lot(call.parameter("item"))).item();
    }

    private ApiResponse answer(Lot lot) throws Exception {
        return ApiJson.ok(stock.item(lot));
    }

    private ApiResponse item(ApiCall call) throws Exception {
        return answer(found(() -> stockService.lot(call.parameter("item"))));
    }

    private static StockDateKind dateKind(JsonObject body) {
        return ApiJson.enumOf(StockDateKind.class, ApiJson.string(body, "dateKind"));
    }

    private static StockUnit unit(JsonObject body) {
        return ApiJson.enumOf(StockUnit.class, ApiJson.string(body, "unit"));
    }

    private static StapleLevel level(JsonObject body) {
        return ApiJson.enumOf(StapleLevel.class, ApiJson.string(body, "level"));
    }

    private ApiResponse add(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String food = ApiJson.string(body, "food");
        String key = ApiJson.string(body, "key");
        Lot before = key == null ? null : stockService.byKey(key);
        if (before != null) {
            return answer(before);
        }
        return answer(stockService.add(new StockService.NewLot(food == null ? null : views.food(food),
                ApiJson.string(body, "name"), ApiJson.string(body, "barcode"), unit(body), ApiJson.number(body, "amount"),
                ApiJson.number(body, "size"), level(body), place(ApiJson.string(body, "place")),
                ApiJson.dayOrNull(body, "until"), dateKind(body), ApiJson.dayOrNull(body, "openedOn"),
                ApiJson.integer(body, "openDays"), ApiJson.dayOrNull(body, "boughtOn"), null, null,
                ApiJson.string(body, "note"), null, key)));
    }

    private ApiResponse change(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        StockItem item = lot(call);
        Lot lot = null;
        String food = ApiJson.string(body, "food");
        if (food != null) {
            lot = scanService.setFood(item, views.food(food));
        }
        StapleLevel level = level(body);
        StockUnit unit = unit(body);
        if (level != null) {
            lot = stockService.setLevel(item, level);
            unit = null;
        }
        Double left = ApiJson.number(body, "left");
        Double size = ApiJson.number(body, "size");
        String name = ApiJson.string(body, "name");
        String note = body.has("note") ? java.util.Objects.requireNonNullElse(ApiJson.string(body, "note"), "") : null;
        if (left != null || size != null || name != null || note != null || unit != null) {
            lot = stockService.change(item, null, name, unit, left, size, note);
        }
        LocalDate until = ApiJson.dayOrNull(body, "until");
        Integer openDays = ApiJson.integer(body, "openDays");
        if (openDays != null && (openDays < 0 || openDays > 3650)) {
            throw new IllegalArgumentException("openDays is in days");
        }
        if (until != null || Boolean.TRUE.equals(ApiJson.bool(body, "noDate"))) {
            Integer days = openDays == null ? item.getOpenDays() : openDays == 0 ? null : openDays;
            lot = stockService.setDate(item, until, dateKind(body), days);
        } else if (openDays != null) {
            lot = stockService.update(item, one -> one.setOpenDays(openDays == 0 ? null : openDays));
        }
        return answer(lot == null ? stockService.lot(item.getUuid()) : lot);
    }

    private ApiResponse remove(ApiCall call) throws Exception {
        stockService.delete(lot(call), false);
        return ApiJson.done();
    }

    private ApiResponse moves(ApiCall call) throws Exception {
        return ApiJson.ok(ApiJson.array(stockService.moves(lot(call)), InventoryApi::move));
    }

    private static JsonObject move(StockMove move) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", ApiJson.enumName(move.getKind()));
        json.addProperty("amount", ApiJson.round(move.getAmount()));
        InventoryViews.day(json, "day", move.getDay());
        ApiJson.put(json, "entry", move.getEntry() == null ? null : move.getEntry().getUuid());
        if (move.getCooking() != null) {
            json.addProperty("cooking", move.getCooking().getUuid());
            ApiJson.put(json, "recipe", move.getCooking().getName());
        }
        if (move.getRanOut() != null) {
            json.addProperty("ranOut", true);
        }
        return json;
    }

    private ApiResponse open(ApiCall call) throws Exception {
        LocalDate day = ApiJson.dayOrNull(ApiJson.body(call), "day");
        return answer(stockService.open(lot(call), day == null ? stockService.today() : day));
    }

    private ApiResponse close(ApiCall call) throws Exception {
        return answer(stockService.close(lot(call)));
    }

    private ApiResponse take(ApiCall call) throws Exception {
        Lot lot = found(() -> stockService.lot(call.parameter("item")));
        Double amount = ApiJson.number(ApiJson.body(call), "amount");
        return answer(stockService.take(lot.item(), amount == null ? lot.left() : amount));
    }

    private ApiResponse discard(ApiCall call) throws Exception {
        return answer(stockService.throwAway(lot(call), ApiJson.number(ApiJson.body(call), "amount")));
    }

    private ApiResponse restore(ApiCall call) throws Exception {
        StockItem item = lot(call);
        List<StockMove> moves = stockService.moves(item);
        return answer(!moves.isEmpty() && moves.getFirst().getRanOut() != null ? stockService.undoRanOut(item)
                : stockService.undoThrowAway(item));
    }

    private ApiResponse ranOut(ApiCall call) throws Exception {
        return answer(stockService.ranOut(lot(call)));
    }

    private ApiResponse usedUp(ApiCall call) throws Exception {
        return ApiJson.ok(stock.items(stockService.usedUp(USED_UP)));
    }

    private ApiResponse move(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return answer(stockService.move(lot(call), place(ApiJson.requiredString(body, "place")),
                ApiJson.number(body, "amount"), Boolean.TRUE.equals(ApiJson.bool(body, "frozen"))));
    }

    private ApiResponse put(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return answer(stockService.putAway(lot(call), place(ApiJson.requiredString(body, "place")),
                ApiJson.number(body, "amount"), ApiJson.dayOrNull(body, "until"), dateKind(body),
                Boolean.TRUE.equals(ApiJson.bool(body, "frozen"))));
    }

    /** The most recipes "What can I cook?" lists. */
    private static final int COOKABLE = 60;

    private ApiResponse cookable(ApiCall call) throws Exception {
        LocalDate today = stockService.today();
        List<StockAdvisorService.RecipeMatch> matches = advisorService.cookable(today);
        JsonObject json = new JsonObject();
        json.addProperty("state", ApiJson.enumName(advisorService.state(today)));
        json.add("recipes", ApiJson.array(matches.subList(0, Math.min(COOKABLE, matches.size())), stock::match));
        return ApiJson.ok(json);
    }

    // --- the language model ---

    private ApiResponse proposals(ApiCall call) throws Exception {
        List<StockProposal> proposals = new ArrayList<>();
        for (JsonObject one : ApiJson.objects(ApiJson.body(call), "proposals")) {
            proposals.add(proposal(one));
        }
        return ApiJson.ok(stock.items(advisorService.apply(proposals)));
    }

    /** A change as the app sends it back: what the user confirmed, checked as if they had made it themself. */
    private StockProposal proposal(JsonObject body) throws Exception {
        StockProposalKind kind = ApiJson.enumOf(StockProposalKind.class, ApiJson.requiredString(body, "kind"));
        String food = ApiJson.string(body, "food");
        String item = ApiJson.string(body, "item");
        StockTakeReason reason = ApiJson.enumOf(StockTakeReason.class, ApiJson.string(body, "reason"));
        StockPlace place = ApiJson.string(body, "place") == null ? null
                : placeService.place(ApiJson.string(body, "place"));
        if (kind == StockProposalKind.COOK) {
            return StockProposal.cooked(views.ownFood(ApiJson.requiredString(body, "food")),
                    java.util.Objects.requireNonNullElse(ApiJson.number(body, "amount"), 1.0),
                    Boolean.TRUE.equals(ApiJson.bool(body, "store")), null);
        }
        if (kind == StockProposalKind.PLAN) {
            return StockProposal.planned(views.ownFood(ApiJson.requiredString(body, "food")),
                    java.util.Objects.requireNonNullElse(ApiJson.number(body, "amount"), 1.0), ApiJson.dayOrNull(body, "until"),
                    !Boolean.FALSE.equals(ApiJson.bool(body, "store")), null);
        }
        if (kind == StockProposalKind.BUY) {
            return StockProposal.buy(food == null ? null : views.food(food), ApiJson.string(body, "name"), unit(body),
                    ApiJson.number(body, "amount"), ApiJson.number(body, "size"));
        }
        if (kind != StockProposalKind.ADD && item == null) {
            throw new IllegalArgumentException("item is missing");
        }
        if (kind == StockProposalKind.TAKE && reason == null || kind == StockProposalKind.MOVE && place == null) {
            throw new IllegalArgumentException(kind == StockProposalKind.TAKE ? "reason is missing" : "place is missing");
        }
        return new StockProposal(kind, kind == StockProposalKind.ADD ? null : stockService.lot(item).item(),
                food == null ? null : views.food(food), ApiJson.string(body, "name"), unit(body),
                ApiJson.number(body, "amount"), ApiJson.number(body, "size"), place, ApiJson.dayOrNull(body, "until"),
                dateKind(body), reason, Boolean.TRUE.equals(ApiJson.bool(body, "frozen")));
    }

    private ApiResponse estimate(ApiCall call) throws Exception {
        var conversation = AssistantApi.conversation(ApiJson.body(call));
        DiaryAssistantService.KeepingAnswer answer = assistantService.estimateKeeping(
                assistantApi.model(AssistantTask.STORAGE, AssistantApi.hasImages(conversation)), lot(call), conversation,
                (name, arguments) -> { }, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("item", stock.item(answer.lot()));
        return ApiJson.ok(json);
    }

    private ApiResponse dates(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        List<byte[]> photos = new ArrayList<>();
        for (byte[] photo : ApiJson.bytesList(body, "photos")) {
            photos.add(Photos.scaled(photo));
        }
        List<String> ids = ApiJson.strings(body, "items");
        List<Lot> lots = new ArrayList<>();
        if (ids.isEmpty()) {
            stockService.stock().stream().filter(lot -> lot.item().isWaiting()).forEach(lots::add);
        } else {
            for (String id : ids) {
                lots.add(stockService.lot(id));
            }
        }
        DiaryAssistantService.DatesAnswer answer = assistantService.readDates(
                assistantApi.model(AssistantTask.FOOD_LABELS, true), lots, photos, (name, arguments) -> { }, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        json.add("dates", ApiJson.array(answer.dates(), read -> {
            JsonObject date = new JsonObject();
            date.addProperty("item", read.item().getUuid());
            if (read.packages() != null) {
                date.addProperty("packages", read.packages());
            }
            InventoryViews.day(date, "until", read.until());
            date.addProperty("kind", ApiJson.enumName(read.kind()));
            if (read.openDays() != null) {
                date.addProperty("openDays", read.openDays());
            }
            return date;
        }));
        return ApiJson.ok(json);
    }

    // --- products nobody knows ---

    private ApiResponse lookup(ApiCall call) throws Exception {
        return answer(scanService.identifyAgain(lot(call)));
    }

    private static ProductPhoto photoKind(ApiCall call) {
        ProductPhoto kind = ApiJson.enumOf(ProductPhoto.class, call.parameter("photo"));
        if (kind == null) {
            throw new IllegalArgumentException("The photo is front, label or date");
        }
        return kind;
    }

    private ApiResponse photo(ApiCall call) throws Exception {
        byte[] photo = scanService.photo(lot(call), photoKind(call));
        if (photo == null) {
            throw new ApiException(404, "There is no such photo");
        }
        return new ApiResponse(200, "image/jpeg", photo, Map.of("Cache-Control", "private, max-age=300"));
    }

    private static byte[] photoOf(ApiCall call) throws Exception {
        byte[] photo = ApiJson.bytes(ApiJson.body(call), "photo");
        if (photo == null) {
            throw new IllegalArgumentException("photo is missing");
        }
        return Photos.scaled(photo);
    }

    private ApiResponse keepPhoto(ApiCall call) throws Exception {
        return answer(scanService.addPhoto(lot(call), photoKind(call), photoOf(call)));
    }

    private ApiResponse scanPhoto(ApiCall call) throws Exception {
        return answer(scanService.addPhoto(ofScan(call).item(), photoKind(call), photoOf(call)));
    }

    private ApiResponse read(ApiCall call) throws Exception {
        StockItem item = lot(call);
        scanService.read(item);
        return answer(stockService.lot(item.getUuid()));
    }

    private ApiResponse readAll(ApiCall call) throws Exception {
        scanService.read(null);
        return ApiJson.done();
    }

    private ApiResponse confirm(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return answer(scanService.confirm(lot(call), ApiJson.string(body, "name"), ApiJson.string(body, "brand"),
                ApiJson.number(body, "size"), ApiJson.dayOrNull(body, "until")));
    }

    private ApiResponse drop(ApiCall call) throws Exception {
        return answer(scanService.dropDraft(lot(call)));
    }

    // --- shopping ---

    /** The trip of the path; {@code open} is the one that goes on, {@code null} when there is none. */
    private ShoppingTrip tripOf(ApiCall call) throws Exception {
        String id = call.parameter("trip");
        return "open".equals(id) ? tripService.current() : found(() -> tripService.trip(id));
    }

    private ShoppingTrip requiredTrip(ApiCall call) throws Exception {
        ShoppingTrip trip = tripOf(call);
        if (trip == null) {
            throw new ApiException(404, "No shopping trip goes on");
        }
        return trip;
    }

    private ApiResponse beginTrip(ApiCall call) throws Exception {
        String shop = ApiJson.string(ApiJson.body(call), "shop");
        ShoppingTrip trip = tripService.begin();
        return ApiJson.ok(stock.trip(shop == null ? trip : tripService.setShop(trip, shop)));
    }

    private ApiResponse trip(ApiCall call) throws Exception {
        return ApiJson.ok(stock.trip(requiredTrip(call)));
    }

    private ApiResponse changeTrip(ApiCall call) throws Exception {
        return ApiJson.ok(stock.trip(tripService.setShop(requiredTrip(call), ApiJson.string(ApiJson.body(call), "shop"))));
    }

    private ApiResponse dropTrip(ApiCall call) throws Exception {
        tripService.drop(requiredTrip(call));
        return ApiJson.done();
    }

    private ApiResponse finishTrip(ApiCall call) throws Exception {
        return ApiJson.ok(stock.trip(tripService.finish(requiredTrip(call))));
    }

    private ApiResponse scan(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String key = ApiJson.requiredString(body, "key");
        String barcode = ApiJson.string(body, "barcode");
        String food = ApiJson.string(body, "food");
        ShoppingTrip trip = tripOf(call);
        StockScanService.Scanned scanned = barcode != null ? scanService.scan(trip, barcode, key)
                : scanService.addLoose(trip, food == null ? null : views.food(food), ApiJson.string(body, "name"), key);
        JsonObject json = new JsonObject();
        json.addProperty("lookup", ApiJson.enumName(scanned.lookup()));
        json.addProperty("more", scanned.more());
        json.add("item", stock.item(scanned.lot()));
        ApiJson.put(json, "ticked", scanned.ticked());
        return ApiJson.ok(json);
    }

    /** The lot of a scan's key; a lot that came from elsewhere is named by its id. */
    private Lot ofScan(ApiCall call) throws Exception {
        String scan = call.parameter("scan");
        Lot lot = stockService.byKey(scan);
        return lot != null ? lot : found(() -> stockService.lot(scan));
    }

    private ApiResponse count(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        return answer(stockService.addMore(ofScan(call).item(), ApiJson.requiredNumber(body, "amount"),
                ApiJson.requiredString(body, "key")));
    }

    // --- the diary and the statistics ---

    private ApiResponse entryStock(ApiCall call) throws Exception {
        DiaryEntry entry = diaryApi.entry(call.parameter("entry"));
        Boolean from = ApiJson.bool(ApiJson.body(call), "fromStock");
        if (from == null) {
            throw new IllegalArgumentException("fromStock is missing");
        }
        stockService.setFromStock(entry, from);
        return ApiJson.ok(views.entry(diaryApi.reload(List.of(entry)).getFirst()));
    }

    private static LocalDate queryDay(ApiCall call, String name, LocalDate otherwise) {
        String text = call.request().query(name);
        return text == null || text.isBlank() ? otherwise : ApiJson.day(text);
    }

    private ApiResponse wasted(ApiCall call) throws Exception {
        LocalDate to = queryDay(call, "to", stockService.today());
        LocalDate from = queryDay(call, "from", to.minusDays(29));
        List<StockService.Thrown> thrown = stockService.thrownAway(from, to).reversed();
        double grams = 0;
        Map<String, Double> prices = new TreeMap<>();
        JsonArray items = new JsonArray();
        for (StockService.Thrown one : thrown) {
            JsonObject json = new JsonObject();
            json.addProperty("name", java.util.Objects.requireNonNullElse(one.item().getLabel(), ""));
            InventoryViews.day(json, "day", one.day());
            json.addProperty("amount", ApiJson.round(one.amount()));
            json.addProperty("unit", ApiJson.enumName(one.item().getUnit()));
            ApiJson.put(json, "grams", one.grams());
            ApiJson.put(json, "price", one.price());
            ApiJson.put(json, "currency", one.currency());
            items.add(json);
            grams += one.grams() == null ? 0 : one.grams();
            if (one.price() != null && one.currency() != null) {
                prices.merge(one.currency(), one.price(), Double::sum);
            }
        }
        JsonObject json = new JsonObject();
        json.add("items", items);
        json.addProperty("grams", ApiJson.round(grams));
        json.add("prices", ApiJson.array(prices.entrySet(), sum -> {
            JsonObject price = new JsonObject();
            price.addProperty("amount", ApiJson.round(sum.getValue()));
            price.addProperty("currency", sum.getKey());
            return price;
        }));
        return ApiJson.ok(json);
    }
}
