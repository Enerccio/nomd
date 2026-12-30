package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.github.enerccio.nomd.loc.UserLanguage;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * The objects of the API as JSON, the shapes of the schemas of {@code nomd-protocol}: a food as a list shows it
 * ({@code FoodSummary}) and whole ({@code Food}), a diary entry, an exercise, a measurement, a piece of kitchenware. And
 * the food a call names: its id (uuid) or {@code source:id} of a food database.
 */
public class ApiViews {

    @Autowired
    private StockService stockService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.OwnNutrientService ownNutrientService;

    @Autowired
    private UserLanguage userLanguage;

    @Autowired
    private BatchService batchService;

    @Autowired
    private OffPhotoService offPhotos;

    /** The code of the user's language: names translated into it are the names the API gives. */
    public String language() {
        return userLanguage.code();
    }

    // --- foods ---

    /** The id of a food in the API: its uuid, or {@code source:id} for a food of a database that is not in use yet. */
    public static String foodId(Food food) {
        if (food.getId() == null && food.getSource() != null && food.getSourceId() != null) {
            return food.getSource() + ":" + food.getSourceId();
        }
        return food.getUuid();
    }

    /** The food a call names that the user may see; 404 when there is none. */
    public Food food(String id) throws Exception {
        Food food = null;
        if (id != null && !id.isBlank()) {
            String text = id.strip();
            int colon = text.indexOf(':');
            // source:id of a database, the uuid, or the number the assistant's tools name foods by (MCP clients get both)
            if (colon > 0) {
                // a database's food the user has their own version of is that version
                food = foodService.findReference(text.substring(0, colon), text.substring(colon + 1));
                Food version = foodService.versionOf(food);
                food = version != null ? version : food;
            } else {
                food = text.matches("\\d{1,18}") ? foodService.findVisible(Long.parseLong(text)) : foodService.findVisible(text);
            }
        }
        if (food == null || food.isDeleted()) {
            throw new ApiException(404, "No food " + id);
        }
        return food;
    }

    /** The user's own food a call names; 404 when it is not theirs (a shared food is changed by an administrator, in the web). */
    public Food ownFood(String id) throws Exception {
        Food food = food(id);
        if (food.isShared() || food.getId() == null) {
            throw new ApiException(403, "Only your own foods are changed here: " + food.getName() + " is shared");
        }
        return food;
    }

    /** A food as lists show it: its name, kind, portions and the energy and macronutrients of 100 g (or a unit). */
    public JsonObject foodSummary(Food food) throws Exception {
        return foodSummary(food, foodService.getNutrients(food));
    }

    public JsonObject foodSummary(Food food, Map<Nutrient, Double> values) {
        JsonObject json = new JsonObject();
        json.addProperty("id", foodId(food));
        json.addProperty("name", food.displayName(language()));
        ApiJson.put(json, "brand", food.getBrand());
        json.addProperty("kind", ApiJson.enumName(food.getKind()));
        json.addProperty("own", !food.isShared() && food.getId() != null);
        json.addProperty("perUnit", food.isPerUnit());
        ApiJson.put(json, "unitName", food.getUnitName());
        ApiJson.put(json, "unitGrams", food.isPerUnit() ? food.getUnitGrams() : null);
        ApiJson.put(json, "source", food.getSource());
        ApiJson.put(json, "energy", values.get(Nutrient.ENERGY));
        ApiJson.put(json, "protein", values.get(Nutrient.PROTEIN));
        ApiJson.put(json, "carbs", values.get(Nutrient.CARBS));
        ApiJson.put(json, "fat", values.get(Nutrient.FAT));
        json.add("portions", ApiJson.portions(food.getPortions()));
        ApiJson.put(json, "defaultPortion", food.getDefaultPortion());
        ApiJson.put(json, "lastAmount", food.getLastAmount());
        ApiJson.put(json, "lastPortion", food.getLastPortion());
        // a product's photo of Open Food Facts stands in for one of the user's
        boolean theirs = food.getPhoto() == null && offPhotos.find(food) != null;
        json.addProperty("hasPhoto", food.getPhoto() != null || theirs);
        if (theirs) {
            json.addProperty("photoSource", FoodSources.OPEN_FOOD_FACTS);
        }
        ApiJson.put(json, "category", food.getCategory());
        if (!food.isShared() && food.getNotes() != null && !food.getNotes().isBlank()) {
            json.addProperty("notes", food.getNotes().strip());
        }
        if (food.isRecipe() && !food.isShared() && food.getId() != null) {
            try {
                Batch storage = batchService.storage(food);
                if (storage != null) {
                    json.add("storage", storage(storage));
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        // when it was made and last changed (the user's own foods: lists sort by them)
        ApiJson.put(json, "created", food.getCreation() == null ? null : food.getCreation().toInstant().toString());
        ApiJson.put(json, "modified", food.getModification() == null ? null
                : food.getModification().toInstant().toString());
        return json;
    }

    /** A food whole: the summary, its details and every nutrient value; a recipe also with its ingredients and weights. */
    public JsonObject food(Food food) throws Exception {
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        JsonObject json = foodSummary(food, values);
        json.add("barcodes", ApiJson.strings(food.getBarcodes() == null ? java.util.List.<String>of() : food.getBarcodes(),
                code -> code));
        ApiJson.put(json, "notes", food.getNotes());
        Food original = foodService.original(food);
        ApiJson.put(json, "basedOn", original == null ? null : foodId(original));
        Food version = foodService.versionOf(food);
        ApiJson.put(json, "version", version == null ? null : foodId(version));
        ApiJson.put(json, "aiDescription", foodDescriptionService.describe(food));
        ApiJson.put(json, "sourceUrl", food.getSourceUrl());
        ApiJson.put(json, "sharedBy", food.getSharedBy());
        JsonArray photos = new JsonArray();
        food.getPhotos().forEach(photos::add);
        json.add("photos", photos);
        ReferenceStore.Photos off = food.getPhoto() == null ? offPhotos.find(food) : null;
        if (off != null && off.labelPhoto() != null) {
            json.addProperty("hasLabelPhoto", true);
        }
        json.addProperty("provenance", ApiJson.enumName(food.getProvenance()));
        if (food.isCarbsWithoutFiber()) {
            json.addProperty("carbsWithoutFiber", true);
        }
        json.add("nutrients", ApiJson.withOwn(ApiJson.nutrients(values, 1), ownNutrientService.values(food), 1));
        if (food.isRecipe()) {
            JsonArray ingredients = new JsonArray();
            if (food.getId() != null) {
                for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                    if (ingredient.isFrying()) {
                        json.add("frying", frying(food, ingredient));
                    } else {
                        ingredients.add(ingredient(ingredient));
                    }
                }
            }
            json.add("ingredients", ingredients);
            ApiJson.put(json, "rawWeight", food.getRawWeight());
            ApiJson.put(json, "finalWeight", food.getCookedWeight());
            if (!food.isShared() && food.getId() != null) {
                json.addProperty("eatenUp",
                        Boolean.TRUE.equals(batchService.eatenUp(java.util.List.of(food)).get(food.getId())));
            }
        }
        return json;
    }

    /** A deep-fried recipe's oil and its weights. */
    private JsonObject frying(Food recipe, RecipeIngredient oil) throws Exception {
        JsonObject json = new JsonObject();
        json.add("oil", foodSummary(oil.getFood()));
        ApiJson.put(json, "before", recipe.getFryingBefore());
        ApiJson.put(json, "after", recipe.getFryingAfter());
        ApiJson.put(json, "crumbs", recipe.getFryingCrumbs());
        ApiJson.put(json, "loss", recipe.getFryingLoss());
        ApiJson.put(json, "note", recipe.getFryingNote());
        ApiJson.put(json, "uptake", recipe.fryingUptake());
        return json;
    }

    public JsonObject ingredient(RecipeIngredient ingredient) throws Exception {
        JsonObject json = new JsonObject();
        json.add("food", foodSummary(ingredient.getFood()));
        ApiJson.put(json, "amount", ingredient.getAmount());
        ApiJson.put(json, "portion", ingredient.getPortion());
        Double grams = ingredient.getGrams();
        if (grams == null && ingredient.getAmount() != null) {
            try {
                grams = Amounts.resolve(ingredient.getFood(), ingredient.getAmount(), ingredient.getPortion()).grams();
            } catch (IllegalArgumentException e) {
                grams = null;
            }
        }
        ApiJson.put(json, "grams", grams);
        return json;
    }

    // --- the diary ---

    public JsonObject entry(DiaryEntry entry) throws Exception {
        Map<Nutrient, Double> values = foodService.getEntryNutrients(entry);
        double factor = entry.getFactor();
        JsonObject json = new JsonObject();
        json.addProperty("id", entry.getUuid());
        json.addProperty("day", entry.getDay().toString());
        json.add("food", foodSummary(entry.getFood(), values));
        ApiJson.put(json, "amount", entry.getAmount());
        ApiJson.put(json, "portion", entry.getPortion());
        ApiJson.put(json, "unitLabel", entry.getUnitLabel());
        ApiJson.put(json, "grams", entry.getGrams());
        ApiJson.put(json, "mealGroup", entry.getMealGroup());
        ApiJson.put(json, "time", entry.getTime());
        if (entry.isPlanned()) {
            json.addProperty("planned", true);
        }
        if (entry.getStack() != null) {
            json.addProperty("fromStack", true);
        }
        ApiJson.put(json, "bundle", entry.getBundle());
        ApiJson.put(json, "bundleName", entry.getBundleName());
        if (entry.isNotFromStock()) {
            json.addProperty("notFromStock", true);
        }
        List<StockService.Taken> taken = entry.getId() == null ? List.of()
                : stockService.takenBy(List.of(entry)).getOrDefault(entry.getId(), List.of());
        if (!taken.isEmpty()) {
            json.add("stock", ApiJson.array(taken, one -> {
                JsonObject from = new JsonObject();
                from.addProperty("item", one.item().getUuid());
                from.addProperty("amount", ApiJson.round(one.amount()));
                from.addProperty("unit", ApiJson.enumName(one.item().getUnit()));
                ApiJson.put(from, "grams", one.grams());
                ApiJson.put(from, "place", one.item().getPlace() == null ? null : one.item().getPlace().getUuid());
                if (one.item().getPlace() != null && !one.item().getPlace().isWaiting()) {
                    ApiJson.put(from, "placeName", one.item().getPlace().getName());
                }
                return from;
            }));
        }
        ApiJson.put(json, "energy", times(values.get(Nutrient.ENERGY), factor));
        ApiJson.put(json, "protein", times(values.get(Nutrient.PROTEIN), factor));
        ApiJson.put(json, "carbs", times(values.get(Nutrient.CARBS), factor));
        ApiJson.put(json, "fat", times(values.get(Nutrient.FAT), factor));
        return json;
    }

    private static Double times(Double value, double factor) {
        return value == null ? null : value * factor;
    }

    public static JsonObject exercise(Exercise exercise) {
        JsonObject json = new JsonObject();
        json.addProperty("id", exercise.getUuid());
        json.addProperty("day", exercise.getDay().toString());
        ApiJson.put(json, "activity", exercise.getActivity());
        ApiJson.put(json, "name", exercise.getName());
        ApiJson.put(json, "minutes", exercise.getMinutes());
        json.addProperty("energy", ApiJson.round(exercise.getEnergy()));
        ApiJson.put(json, "time", exercise.getTime());
        return json;
    }

    public static JsonObject biometric(Biometric biometric) {
        JsonObject json = new JsonObject();
        json.addProperty("id", biometric.getUuid());
        json.addProperty("metric", biometric.getMetric());
        json.addProperty("value", ApiJson.round(biometric.getValue()));
        ApiJson.put(json, "unit", biometric.getUnit());
        json.addProperty("time", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                biometric.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault())));
        json.addProperty("hasPhoto", biometric.getPhoto() != null);
        json.addProperty("private", biometric.isPhotoPrivate());
        return json;
    }

    /** A recipe in storage: where, since when, how long it keeps and what is left. */
    public JsonObject storage(Batch batch) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", batch.getUuid());
        Food recipe = batch.getRecipe();
        json.addProperty("food", foodId(recipe));
        json.addProperty("name", recipe.displayName(language()));
        json.addProperty("hasPhoto", recipe.getPhoto() != null);
        json.addProperty("status", ApiJson.enumName(batch.getStatus()));
        json.addProperty("place", ApiJson.enumName(batch.getPlace() == null ? StoragePlace.FRIDGE : batch.getPlace()));
        if (batch.getCookware() != null && !batch.getCookware().isDeleted()) {
            json.add("cookware", cookware(batch.getCookware()));
        }
        ApiJson.put(json, "madeOn", batch.getCookedOn() == null ? null : batch.getCookedOn().toString());
        if (batch.getKeepForDays() != null) {
            json.addProperty("keepForDays", batch.getKeepForDays());
        }
        ApiJson.put(json, "keepForNote", batch.getKeepForNote());
        ApiJson.put(json, "useBy", batch.getUseBy() == null ? null : batch.getUseBy().toString());
        json.addProperty("expired", batchService.isExpired(batch));
        if (batch.getStatus() == BatchStatus.OPEN) {
            ApiJson.put(json, "remaining", batchService.remaining(batch));
        }
        ApiJson.put(json, "closedOn", batch.getClosedOn() == null ? null : batch.getClosedOn().toString());
        return json;
    }

    public static JsonObject cookware(Cookware piece) {
        JsonObject json = new JsonObject();
        json.addProperty("id", piece.getUuid());
        json.addProperty("name", piece.getName());
        ApiJson.put(json, "emptyWeight", piece.getEmptyWeight());
        ApiJson.put(json, "lidWeight", piece.getLidWeight());
        json.addProperty("hasPhoto", piece.getPhoto() != null);
        JsonArray photos = new JsonArray();
        piece.getPhotos().forEach(photos::add);
        json.add("photos", photos);
        return json;
    }
}
