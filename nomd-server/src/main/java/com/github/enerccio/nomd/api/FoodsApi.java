package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.Carbs;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.google.gson.JsonObject;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Foods and recipes in the API: searching the user's foods and the databases, a barcode, the user's own foods, a food
 * whole, creating and changing the user's foods and recipes (a recipe by its ingredients, final weight and portions), a
 * preview of a recipe's values, duplicating, removing, and a food's photo.
 */
public class FoodsApi implements NomdApi.Area {

    private static final int SEARCH_LIMIT = 50;

    @Autowired
    private ApiViews views;

    @Autowired
    private FoodService foodService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.OwnNutrientService ownNutrientService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private RecipeChatService recipeChatService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private com.github.enerccio.nomd.domain.service.BatchService batchService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Foods")
                .getList("/foods/search", "The user's foods and the databases' with the words of q (hideExpired=true: without the recipes past "
                        + "their use-by day or thrown away, as the diary searches)", this::search)
                .getList("/foods/barcode/{code}", "The foods with a barcode", this::barcode)
                .getList("/foods", "The user's own foods (kind: food, recipe, supplement)", this::own)
                .getList("/foods/find", "Finds the user's own foods by words (of the name, brand, category, aliases or notes), "
                        + "kinds, category, days made, a nutrient's amount per 100 g and notes, back or forward; the "
                        + "newest first, or by name", this::find)
                .get("/foods/names", "The categories and brands the user's foods have", this::names)
                .get("/foods/{food}", "A food whole, a recipe with its ingredients", call ->
                        ApiJson.ok(views.food(views.food(call.parameter("food")))))
                .post("/foods", "Creates a food or a supplement of the user's", this::create)
                .put("/foods/{food}", "Changes a food of the user's", this::change)
                .delete("/foods/{food}", "Removes a food of the user's (to the trash)", this::remove)
                .post("/foods/{food}/duplicate", "A copy of a food as the user's own", this::duplicate)
                .get("/foods/{food}/photo", "The food's photo (the image): the user's, else Open Food Facts' of the product "
                        + "(size=small: its thumbnail)", this::photo)
                .get("/foods/{food}/label-photo", "Open Food Facts' photo of the product's nutrition table (the image)",
                        this::labelPhoto)
                .put("/foods/{food}/photo", "Sets the food's photo (base64 in photo; none removes it)", this::setPhoto)
                .get("/foods/{food}/photos/{photo}", "One of the food's photos (the image)", this::photoOf)
                .post("/foods/{food}/photos", "Adds a photo to the food's photos (its label, the ingredients; base64 "
                        + "in photo)", this::addPhoto)
                .delete("/foods/{food}/photos/{photo}", "Takes one of the food's photos away", this::removePhoto)
                .put("/foods/{food}/description", "Sets the user's own description of a food for the AI, of any food"
                        + " they see (empty removes it)", this::setDescription)
                .post("/foods/{food}/version", "The user's own version of a database's food to edit, made when they have"
                        + " none; their entries and recipes move to it", call ->
                        ApiJson.ok(views.food(foodEditService.personalize(views.food(call.parameter("food"))))))
                .delete("/foods/{food}/version", "Back from the user's version to the original: entries and recipes move"
                        + " back, the version goes to the trash", call ->
                        ApiJson.ok(views.food(foodEditService.revert(views.ownFood(call.parameter("food"))))))
                .post("/recipes", "Creates a recipe of the user's", this::createRecipe)
                .put("/recipes/{food}", "Changes a recipe of the user's", this::changeRecipe)
                .post("/recipes/preview", "The values a recipe would have, not saved", this::preview)
                .list();
    }

    private ApiResponse search(ApiCall call) throws Exception {
        String text = call.request().query("q");
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("q is missing");
        }
        Integer limit = parse(call.request().query("limit"));
        List<Food> foods = foodService.search(text.strip(), limit == null ? SEARCH_LIMIT : Math.min(limit, 200));
        // the diary's search leaves out recipes past their use-by day, eaten up or thrown away
        java.util.Set<Long> hidden = "true".equalsIgnoreCase(call.request().query("hideExpired"))
                ? batchService.hiddenRecipes() : java.util.Set.of();
        return ApiJson.ok(ApiJson.array(foods.stream().filter(f -> !f.isDeleted()
                && (f.getId() == null || !hidden.contains(f.getId()))).toList(), views::foodSummary));
    }

    private static Integer parse(String text) {
        try {
            return text == null || text.isBlank() ? null : Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a number: " + text);
        }
    }

    private ApiResponse barcode(ApiCall call) throws Exception {
        String code = Food.normalizeBarcode(call.parameter("code"));
        List<Food> foods = code == null ? List.of() : foodService.findByBarcode(code);
        return ApiJson.ok(ApiJson.array(foods.stream().filter(f -> !f.isDeleted()).toList(), views::foodSummary));
    }

    private ApiResponse own(ApiCall call) throws Exception {
        FoodKind kind = ApiJson.enumOf(FoodKind.class, call.request().query("kind"));
        List<Food> foods = new ArrayList<>();
        for (Food food : foodService.findAllForUser()) {
            if (!food.isDeleted() && (kind == null || food.getKind() == kind)) {
                foods.add(food);
            }
        }
        foods.sort(Comparator.comparing(f -> f.getName() == null ? "" : f.getName().toLowerCase(java.util.Locale.ROOT)));
        return ApiJson.ok(ApiJson.array(foods, views::foodSummary));
    }

    /** The user's own foods of a search (see {@link FoodService.OwnSearch}). */
    private ApiResponse find(ApiCall call) throws Exception {
        var request = call.request();
        java.util.Set<FoodKind> kinds = java.util.EnumSet.noneOf(FoodKind.class);
        String kindText = blank(request.query("kind"));
        if (kindText != null) {
            for (String kind : kindText.split("[,\\s]+")) {
                kinds.add(ApiJson.enumOf(FoodKind.class, kind));
            }
        }
        String nutrientCode = blank(request.query("nutrient"));
        Nutrient nutrient = nutrientCode == null ? null : Nutrient.ofCode(nutrientCode);
        if (nutrientCode != null && nutrient == null) {
            throw new IllegalArgumentException("No nutrient " + nutrientCode);
        }
        String limit = blank(request.query("limit"));
        List<Food> foods = foodService.searchOwn(new FoodService.OwnSearch(blank(request.query("q")), kinds,
                blank(request.query("category")), dayOrNull(request.query("from")), dayOrNull(request.query("to")),
                nutrient, number(request.query("min")), number(request.query("max")),
                "true".equals(request.query("hasNote")), "true".equals(request.query("forward")),
                "name".equals(request.query("sort")),
                limit == null ? 100 : Math.max(1, Math.min(500, Integer.parseInt(limit)))));
        return ApiJson.ok(ApiJson.array(foods, views::foodSummary));
    }

    private static String blank(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static java.time.LocalDate dayOrNull(String text) {
        return blank(text) == null ? null : ApiJson.day(text.strip());
    }

    private static Double number(String text) {
        try {
            return blank(text) == null ? null : Double.valueOf(text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a number: " + text);
        }
    }

    private ApiResponse names(ApiCall call) throws Exception {
        JsonObject json = new JsonObject();
        json.add("categories", ApiJson.strings(foodEditService.categories(), name -> name));
        json.add("brands", ApiJson.strings(foodEditService.brands(), name -> name));
        return ApiJson.ok(json);
    }

    // --- foods ---

    /** The fields every food has, from the body (a field left out keeps its value). */
    private static void details(Food food, JsonObject body) {
        if (body.has("name")) {
            food.setName(ApiJson.requiredString(body, "name"));
        }
        if (body.has("brand")) {
            food.setBrand(ApiJson.string(body, "brand"));
        }
        if (body.has("category")) {
            food.setCategory(ApiJson.string(body, "category"));
        }
        if (body.has("notes")) {
            food.setNotes(ApiJson.string(body, "notes"));
        }
        if (body.has("barcodes")) {
            List<String> codes = new ArrayList<>();
            for (String code : ApiJson.strings(body, "barcodes")) {
                String normal = Food.normalizeBarcode(code);
                if (normal != null && !codes.contains(normal)) {
                    codes.add(normal);
                }
            }
            food.setBarcodes(codes);
        }
        if (body.has("unitGrams")) {
            food.setUnitGrams(ApiJson.number(body, "unitGrams"));
        }
        if (body.has("unitName")) {
            food.setUnitName(ApiJson.string(body, "unitName"));
        }
        if (body.has("portions")) {
            food.setPortions(ApiJson.portions(body, "portions", food.getPortions()));
        }
        if (body.has("defaultPortion")) {
            String key = ApiJson.string(body, "defaultPortion");
            if (key != null && !Food.GRAMS.equals(key) && food.getPortion(key) == null) {
                throw new IllegalArgumentException("The default portion is not one of the food's: " + key);
            }
            food.setDefaultPortion(key);
        }
        if (food.getName() == null || food.getName().isBlank()) {
            throw new IllegalArgumentException("name is missing");
        }
    }

    /** The carbs sent are a European label's ({@code carbsWithoutFiber}): stored as the total, see {@link Carbs}. */
    private static void europeanCarbs(Food food, JsonObject body, Map<Nutrient, Double> values) {
        if (values != null && body.has("carbsWithoutFiber") && body.get("carbsWithoutFiber").getAsBoolean()
                && values.containsKey(Nutrient.CARBS)) {
            food.setCarbsWithoutFiber(Carbs.storeAvailable(values, values.get(Nutrient.CARBS)));
        }
    }

    private ApiResponse create(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Food food = new Food();
        FoodKind kind = ApiJson.enumOf(FoodKind.class, ApiJson.string(body, "kind"));
        if (kind == FoodKind.RECIPE) {
            throw new IllegalArgumentException("A recipe is created with POST /recipes");
        }
        food.setKind(kind == null ? FoodKind.FOOD : kind);
        details(food, body);
        Map<Nutrient, Double> values = ApiJson.nutrients(body, "nutrients");
        europeanCarbs(food, body, values);
        food = foodEditService.save(food, values).food();
        ownNutrientService.setValues(food, ApiJson.ownNutrients(body, "nutrients"));
        describe(food, body);
        return ApiJson.ok(views.food(food));
    }

    /** The user's description of the food from the body, when it has one (a field left out keeps it). */
    private void describe(Food food, JsonObject body) throws Exception {
        if (body.has("aiDescription")) {
            foodDescriptionService.setDescription(food, ApiJson.string(body, "aiDescription"));
        }
    }

    private ApiResponse setDescription(ApiCall call) throws Exception {
        Food food = views.food(call.parameter("food"));
        if (food.getId() == null) {
            throw new IllegalArgumentException("Log or use " + food.getName() + " first: a database food not used yet"
                    + " has no description");
        }
        foodDescriptionService.setDescription(food, ApiJson.string(ApiJson.body(call), "aiDescription"));
        return ApiJson.ok(views.food(food));
    }

    private ApiResponse change(ApiCall call) throws Exception {
        Food food = views.ownFood(call.parameter("food"));
        if (food.isRecipe()) {
            throw new IllegalArgumentException("A recipe is changed with PUT /recipes/{food}");
        }
        JsonObject body = ApiJson.body(call);
        details(food, body);
        Map<Nutrient, Double> values = body.has("nutrients") ? ApiJson.nutrients(body, "nutrients") : null;
        europeanCarbs(food, body, values);
        food = foodEditService.save(food, values).food();
        if (body.has("nutrients")) {
            ownNutrientService.setValues(food, ApiJson.ownNutrients(body, "nutrients"));
        }
        describe(food, body);
        return ApiJson.ok(views.food(food));
    }

    private ApiResponse remove(ApiCall call) throws Exception {
        foodService.delete(views.ownFood(call.parameter("food")), false);
        return ApiJson.done();
    }

    private ApiResponse duplicate(ApiCall call) throws Exception {
        Food food = views.food(call.parameter("food"));
        String name = ApiJson.string(ApiJson.body(call), "name");
        Food copy = foodEditService.duplicate(food, name == null ? food.getName() : name);
        return ApiJson.ok(views.food(copy));
    }

    // --- photos ---

    private ApiResponse photo(ApiCall call) throws Exception {
        Food food = views.food(call.parameter("food"));
        Resource resource = food.getId() == null ? null : foodService.photo(food);
        if (resource == null) {
            ReferenceStore.Photos off = offPhotos.find(food);
            return offPhoto(food, off == null ? null : off.photo(), "small".equalsIgnoreCase(call.request().query("size"))
                    ? OffPhotoCache.Size.THUMBNAIL : OffPhotoCache.Size.FULL);
        }
        return image(resource, resourceService.getResourceData(resource));
    }

    private ApiResponse labelPhoto(ApiCall call) throws Exception {
        Food food = views.food(call.parameter("food"));
        ReferenceStore.Photos off = offPhotos.find(food);
        return offPhoto(food, off == null ? null : off.labelPhoto(), OffPhotoCache.Size.FULL);
    }

    private ApiResponse offPhoto(Food food, String path, OffPhotoCache.Size size) {
        byte[] data = path == null ? null : offPhotos.load(path, size);
        if (data == null) {
            throw new ApiException(404, food.getName() + " has no photo");
        }
        return new ApiResponse(200, "image/jpeg", data, Map.of("Cache-Control", "private, max-age=300"));
    }

    static ApiResponse image(Resource resource, byte[] data) {
        String type = resource.getMimeType() == null ? "image/jpeg" : resource.getMimeType();
        return new ApiResponse(200, type, data, Map.of("Cache-Control", "private, max-age=300"));
    }

    private ApiResponse setPhoto(ApiCall call) throws Exception {
        Food food = views.ownFood(call.parameter("food"));
        JsonObject body = ApiJson.body(call);
        byte[] photo = ApiJson.bytes(body, "photo");
        food = foodService.setPhoto(food, photo == null ? null : "photo.jpg", photo == null ? null : Photos.scaled(photo));
        return ApiJson.ok(views.food(food));
    }

    private ApiResponse photoOf(ApiCall call) throws Exception {
        Food food = views.food(call.parameter("food"));
        String photo = call.parameter("photo");
        Resource resource = food.getId() == null ? null : foodService.photo(food, photo);
        if (resource == null) {
            throw new ApiException(404, food.getName() + " has no photo " + photo);
        }
        return image(resource, resourceService.getResourceData(resource));
    }

    private ApiResponse addPhoto(ApiCall call) throws Exception {
        Food food = views.ownFood(call.parameter("food"));
        byte[] photo = ApiJson.bytes(ApiJson.body(call), "photo");
        if (photo == null) {
            throw new IllegalArgumentException("photo is required");
        }
        return ApiJson.ok(views.food(foodService.addPhoto(food, "photo.jpg", Photos.scaled(photo))));
    }

    private ApiResponse removePhoto(ApiCall call) throws Exception {
        Food food = views.ownFood(call.parameter("food"));
        return ApiJson.ok(views.food(foodService.removePhoto(food, call.parameter("photo"))));
    }

    // --- recipes ---

    /** The ingredients of a body: {@code [{"food": id, "amount": 2, "portion": key}]}, in their order. */
    List<RecipeIngredient> ingredients(JsonObject body) throws Exception {
        List<RecipeIngredient> list = new ArrayList<>();
        for (JsonObject item : ApiJson.objects(body, "ingredients")) {
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(views.food(ApiJson.requiredString(item, "food")));
            ingredient.setAmount(ApiJson.requiredNumber(item, "amount"));
            ingredient.setPortion(ApiJson.string(item, "portion"));
            ingredient.setPosition(list.size());
            list.add(ingredient);
        }
        return list;
    }

    /**
     * The ingredients with the recipe's frying oil: the body's {@code frying} ({@code {"oil": id, "before": g, "after":
     * g, "crumbs": g, "loss": g, "note": text}}) set on the recipe, its oil added as the ingredient marked frying; an
     * object without oil removes it; left out, the frying of {@code current} stays.
     */
    List<RecipeIngredient> withFrying(Food recipe, JsonObject body, List<RecipeIngredient> ingredients,
                                      List<RecipeIngredient> current) throws Exception {
        List<RecipeIngredient> list = new ArrayList<>();
        for (RecipeIngredient ingredient : ingredients) {
            if (!ingredient.isFrying()) {
                list.add(ingredient);
            }
        }
        if (!body.has("frying") || body.get("frying").isJsonNull()) {
            if (!body.has("frying")) {
                current.stream().filter(RecipeIngredient::isFrying).findFirst().ifPresent(list::add);
            }
            return list;
        }
        JsonObject frying = body.getAsJsonObject("frying");
        String oil = ApiJson.string(frying, "oil");
        if (oil == null || oil.isBlank()) {
            return list;
        }
        recipe.setFryingBefore(grams(frying, "before"));
        recipe.setFryingAfter(grams(frying, "after"));
        recipe.setFryingCrumbs(grams(frying, "crumbs"));
        recipe.setFryingLoss(grams(frying, "loss"));
        String note = ApiJson.string(frying, "note");
        recipe.setFryingNote(note == null || note.isBlank() ? null : note.strip());
        RecipeIngredient row = new RecipeIngredient();
        row.setFood(views.food(oil));
        row.setFrying(true);
        row.setAmount(recipe.fryingUptake());
        row.setGrams(recipe.fryingUptake());
        row.setPosition(list.size());
        list.add(row);
        return list;
    }

    /** A weight of the frying: grams, 0 or more, {@code null} when missing. */
    private static Double grams(JsonObject body, String key) {
        Double value = ApiJson.number(body, key);
        if (value != null && value < 0) {
            throw new IllegalArgumentException(key + " is 0 or more grams");
        }
        return value;
    }

    private void recipeDetails(Food recipe, JsonObject body) {
        details(recipe, body);
        if (body.has("finalWeight")) {
            Double weight = ApiJson.number(body, "finalWeight");
            recipe.setCookedWeight(weight != null && weight > 0 ? weight : null);
        }
        // a portion by count follows the final weight, as the web's portion table keeps it
        List<Portion> portions = new ArrayList<>();
        for (Portion portion : recipe.getPortions()) {
            portions.add(portion.forFinalWeight(recipe.getCookedWeight()));
        }
        recipe.setPortions(portions);
    }

    private ApiResponse createRecipe(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        recipe.setSource(FoodSources.RECIPE);
        recipeDetails(recipe, body);
        recipe = foodEditService.saveRecipe(recipe, withFrying(recipe, body, ingredients(body), List.of())).food();
        describe(recipe, body);
        if ("adopt".equals(call.request().query("chat"))) {
            // the conversation with the assistant about this recipe, held while it was not saved
            recipeChatService.adopt(recipe.getUuid());
        }
        return ApiJson.ok(views.food(recipe));
    }

    private ApiResponse changeRecipe(ApiCall call) throws Exception {
        Food recipe = views.ownFood(call.parameter("food"));
        if (!recipe.isRecipe()) {
            throw new IllegalArgumentException(recipe.getName() + " is not a recipe");
        }
        JsonObject body = ApiJson.body(call);
        recipeDetails(recipe, body);
        List<RecipeIngredient> current = new ArrayList<>(foodService.getIngredients(recipe));
        List<RecipeIngredient> ingredients = withFrying(recipe, body, body.has("ingredients") ? ingredients(body) : current,
                current);
        recipe = foodEditService.saveRecipe(recipe, ingredients).food();
        describe(recipe, body);
        return ApiJson.ok(views.food(recipe));
    }

    private ApiResponse preview(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Double weight = ApiJson.number(body, "finalWeight");
        FoodService.RecipeValues values = foodService.computeValues(withFrying(new Food(), body, ingredients(body), List.of()),
                weight != null && weight > 0 ? weight : null);
        JsonObject json = new JsonObject();
        json.addProperty("rawWeight", ApiJson.round(values.rawWeight()));
        ApiJson.put(json, "finalWeight", values.finalWeight());
        json.add("totals", ApiJson.nutrients(values.totals(), 1));
        json.add("per100", ApiJson.nutrients(values.per100(), 1));
        return ApiJson.ok(json);
    }
}
