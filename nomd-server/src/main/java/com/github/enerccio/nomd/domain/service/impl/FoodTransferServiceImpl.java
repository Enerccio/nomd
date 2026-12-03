package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodState;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodTransferService;
import com.github.enerccio.nomd.domain.transfer.FoodsFile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class FoodTransferServiceImpl implements FoodTransferService {

    /** The source of imported values when the file names none. */
    static final String IMPORT_VALUE_SOURCE = "import";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Map<String, Nutrient> BY_CODE = new HashMap<>();
    private static final int MAX_WARNINGS = 500;

    static {
        for (Nutrient nutrient : Nutrient.values()) {
            BY_CODE.put(nutrient.getCode(), nutrient);
        }
    }

    @Autowired
    private FoodService foodService;

    // --- export ---

    /** One read-only transaction: the ingredients' foods are loaded lazily. */
    @Override
    @CommonTxReadOnly
    public String exportFoods() throws Exception {
        List<Food> foods = new ArrayList<>();
        for (Food food : foodService.findAllForUser()) {
            if (!food.isDeleted()) {
                foods.add(food);
            }
        }
        Set<Long> included = new HashSet<>();
        foods.forEach(f -> included.add(f.getId()));
        List<FoodsFile.FoodEntry> entries = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++) {
            Food food = foods.get(i);
            FoodsFile.RecipeEntry recipe = null;
            if (food.isRecipe()) {
                List<FoodsFile.IngredientEntry> ingredients = new ArrayList<>();
                for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                    Food used = ingredient.getFood();
                    FoodsFile.FoodRef ref;
                    if (used.isShared()) {
                        ref = new FoodsFile.FoodRef(null, used.getSource(), used.getSourceId());
                    } else {
                        // an own ingredient deleted since is written too, so the recipe stays whole
                        if (included.add(used.getId())) {
                            foods.add(used);
                        }
                        ref = new FoodsFile.FoodRef(used.getUuid(), null, null);
                    }
                    ingredients.add(new FoodsFile.IngredientEntry(ref, ingredient.getAmount(), ingredient.getPortion(),
                            ingredient.getGrams(), ingredient.getNote()));
                }
                String valueSource = foodService.getValueSource(food);
                recipe = new FoodsFile.RecipeEntry(ingredients, food.getCookedWeight(), food.getServings(),
                        food.getCookedOn() == null ? null : food.getCookedOn().toString(),
                        !FoodServiceImpl.RECIPE_VALUE_SOURCE.equals(valueSource) && valueSource != null ? true : null);
            }
            Map<String, Double> nutrients = new TreeMap<>();
            for (Map.Entry<Nutrient, Double> value : foodService.getNutrients(food).entrySet()) {
                nutrients.put(value.getKey().getCode(), value.getValue());
            }
            List<FoodsFile.PortionEntry> portions = new ArrayList<>();
            for (Portion portion : food.getPortions()) {
                portions.add(new FoodsFile.PortionEntry(portion.key(), portion.name(), portion.grams()));
            }
            entries.add(new FoodsFile.FoodEntry(food.getUuid(), food.getName(), lower(food.getKind()), food.getBrand(),
                    food.getCategory(), food.getNotes(), emptyToNull(food.getAliases()), emptyToNull(food.getBarcodes()),
                    food.getSource(), food.getSourceId(), food.getSourceUrl(), lower(food.getState()),
                    lower(food.getProvenance()), food.getDensity(), food.getUnitName(), emptyToNull(portions),
                    food.getDefaultPortion(), nutrients, food.isRecipe() ? null : foodService.getValueSource(food), recipe));
        }
        return GSON.toJson(new FoodsFile.File(FoodsFile.FORMAT, FoodsFile.VERSION, Instant.now().toString(), "nomd", entries));
    }

    // --- import ---

    private static final class Run {
        int created;
        int updated;
        final Set<String> warnings = new LinkedHashSet<>();
        final Map<String, FoodsFile.FoodEntry> entries = new LinkedHashMap<>();
        final Map<String, Food> foods = new HashMap<>();
        final Set<String> recipesDone = new HashSet<>();

        void warn(String text) {
            if (warnings.size() < MAX_WARNINGS) {
                warnings.add(text);
            }
        }
    }

    /**
     * Not one transaction: each food is written in its own (through {@link FoodService}), as the other imports do. An
     * import that stops half way is run again (it updates what it imported).
     */
    @Override
    @NoTx
    public Result importFoods(String json) throws Exception {
        FoodsFile.File file;
        try {
            file = GSON.fromJson(json, FoodsFile.File.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("not JSON: " + e.getMessage(), e);
        }
        if (file == null || !FoodsFile.FORMAT.equals(file.format()) || file.foods() == null) {
            throw new IllegalArgumentException("not a nomd foods file (\"format\": \"" + FoodsFile.FORMAT + "\")");
        }
        if (file.version() == null || file.version() != FoodsFile.VERSION) {
            throw new IllegalArgumentException("version " + file.version() + " of the nomd foods file is not supported (only "
                    + FoodsFile.VERSION + ")");
        }
        Run run = new Run();
        for (FoodsFile.FoodEntry entry : file.foods()) {
            if (entry == null || blank(entry.id()) || blank(entry.name())) {
                run.warn("A food without an id or a name was left out");
                continue;
            }
            if (run.entries.putIfAbsent(entry.id(), entry) != null) {
                throw new IllegalArgumentException("the id \"" + entry.id() + "\" is used by more than one food");
            }
        }
        // the foods first, without ingredients, so that ingredients find them
        for (FoodsFile.FoodEntry entry : run.entries.values()) {
            Food food = saveFood(run, entry);
            run.foods.put(entry.id(), food);
            if (!food.isRecipe() || entry.recipe() == null) {
                foodService.setNutrients(food, nutrients(run, entry), valueSource(entry));
            }
        }
        for (FoodsFile.FoodEntry entry : run.entries.values()) {
            if (run.foods.get(entry.id()).isRecipe() && entry.recipe() != null) {
                importRecipe(run, entry, new HashSet<>());
            }
        }
        return new Result(run.created, run.updated, List.copyOf(run.warnings));
    }

    private Food saveFood(Run run, FoodsFile.FoodEntry entry) throws Exception {
        Food food = null;
        if (!blank(entry.source()) && !blank(entry.sourceId())) {
            food = own(foodService.findBySource(entry.source().trim(), entry.sourceId().trim()));
        }
        if (food == null) {
            food = own(foodService.findVisible(entry.id()));
        }
        boolean created = food == null;
        if (created) {
            food = new Food();
        }
        food.setName(entry.name().trim());
        FoodKind kind = parse(run, entry, "kind", entry.kind(), FoodKind.class);
        food.setKind(kind == null ? (entry.recipe() != null ? FoodKind.RECIPE : FoodKind.FOOD) : kind);
        if (food.getKind() != FoodKind.RECIPE && entry.recipe() != null) {
            run.warn("\"" + entry.name() + "\": ingredients of a food that is not a recipe were left out");
        }
        food.setBrand(trim(entry.brand()));
        food.setCategory(trim(entry.category()));
        food.setNotes(blank(entry.notes()) ? null : entry.notes());
        food.setAliases(entry.aliases() == null ? List.of() : entry.aliases());
        food.setBarcodes(entry.barcodes() == null ? List.of() : entry.barcodes());
        if (!blank(entry.source())) {
            food.setSource(entry.source().trim());
            food.setSourceId(trim(entry.sourceId()));
        }
        food.setSourceUrl(trim(entry.sourceUrl()));
        food.setState(parse(run, entry, "state", entry.state(), FoodState.class));
        Provenance provenance = parse(run, entry, "provenance", entry.provenance(), Provenance.class);
        food.setProvenance(provenance == null ? Provenance.IMPORT : provenance);
        food.setDensity(entry.density() != null && entry.density() > 0 ? entry.density() : null);
        food.setUnitName(trim(entry.unitName()));
        List<Portion> portions = new ArrayList<>();
        if (entry.portions() != null) {
            for (FoodsFile.PortionEntry portion : entry.portions()) {
                if (portion == null || blank(portion.key()) || blank(portion.name())) {
                    run.warn("\"" + entry.name() + "\": a portion without a key or a name was left out");
                } else {
                    portions.add(new Portion(portion.key().trim(), portion.name().trim(),
                            portion.grams() != null && portion.grams() > 0 ? portion.grams() : null));
                }
            }
        }
        food.setPortions(portions);
        String defaultPortion = trim(entry.defaultPortion());
        if (defaultPortion != null && portions.stream().noneMatch(p -> p.key().equals(defaultPortion))) {
            run.warn("\"" + entry.name() + "\": the default portion \"" + defaultPortion + "\" is not one of its portions");
            food.setDefaultPortion(null);
        } else {
            food.setDefaultPortion(defaultPortion);
        }
        if (food.isRecipe() && entry.recipe() != null) {
            food.setCookedWeight(positive(entry.recipe().cookedWeight()));
            food.setServings(positive(entry.recipe().servings()));
            food.setCookedOn(date(run, entry, entry.recipe().cookedOn()));
        }
        food = foodService.save(food);
        if (created) {
            run.created++;
        } else {
            run.updated++;
        }
        return food;
    }

    /** A recipe's ingredients and values; recipes it uses come first, so their values are there when it is computed. */
    private void importRecipe(Run run, FoodsFile.FoodEntry entry, Set<String> path) throws Exception {
        if (run.recipesDone.contains(entry.id())) {
            return;
        }
        if (!path.add(entry.id())) {
            throw new IllegalArgumentException("the recipe \"" + entry.name() + "\" contains itself");
        }
        Food recipe = run.foods.get(entry.id());
        List<RecipeIngredient> ingredients = new ArrayList<>();
        double raw = 0;
        boolean missing = false;
        List<FoodsFile.IngredientEntry> lines = entry.recipe().ingredients() == null ? List.of() : entry.recipe().ingredients();
        for (FoodsFile.IngredientEntry line : lines) {
            Food food = line == null ? null : ingredientFood(run, entry, line.food(), path);
            if (food == null) {
                missing = true;
                continue;
            }
            Double grams = line.grams();
            Double amount = line.amount() != null ? line.amount() : grams;
            String portion = trim(line.portion());
            if (portion != null && food.getPortion(portion) == null) {
                run.warn("\"" + entry.name() + "\": the ingredient \"" + food.getName() + "\" has no portion \"" + portion + "\"; its grams are used");
                portion = null;
                amount = grams;
            }
            if (amount == null) {
                run.warn("\"" + entry.name() + "\": the ingredient \"" + food.getName() + "\" has no amount; left out");
                missing = true;
                continue;
            }
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(food);
            ingredient.setAmount(amount);
            ingredient.setPortion(portion);
            ingredient.setGrams(grams);
            ingredient.setNote(trim(line.note()));
            ingredients.add(ingredient);
            if (grams != null && !food.isPerUnit()) {
                raw += grams;
            }
        }
        if (Boolean.TRUE.equals(entry.recipe().valuesAsGiven())) {
            recipe.setRawWeight(raw > 0 ? raw : null);
            recipe = foodService.save(recipe);
            foodService.setIngredientsAsGiven(recipe, ingredients);
            foodService.setNutrients(recipe, nutrients(run, entry), valueSource(entry));
        } else {
            if (missing) {
                run.warn("\"" + entry.name() + "\": computed without the ingredients that were left out");
            }
            foodService.setIngredients(recipe, ingredients);
        }
        run.foods.put(entry.id(), foodService.findVisible(recipe.getUuid()));
        run.recipesDone.add(entry.id());
        path.remove(entry.id());
    }

    private Food ingredientFood(Run run, FoodsFile.FoodEntry recipe, FoodsFile.FoodRef ref, Set<String> path) throws Exception {
        if (ref == null) {
            run.warn("\"" + recipe.name() + "\": an ingredient without a food was left out");
            return null;
        }
        if (!blank(ref.ref())) {
            FoodsFile.FoodEntry entry = run.entries.get(ref.ref());
            if (entry == null) {
                run.warn("\"" + recipe.name() + "\": the ingredient \"" + ref.ref() + "\" is not in the file; left out");
                return null;
            }
            if (run.foods.get(entry.id()).isRecipe() && entry.recipe() != null) {
                importRecipe(run, entry, path);
            }
            return run.foods.get(entry.id());
        }
        if (!blank(ref.source()) && !blank(ref.sourceId())) {
            Food food = foodService.findBySource(ref.source().trim(), ref.sourceId().trim());
            if (food == null) {
                run.warn("\"" + recipe.name() + "\": the ingredient " + ref.source() + " " + ref.sourceId()
                        + " is not on this server; left out");
            }
            return food;
        }
        run.warn("\"" + recipe.name() + "\": an ingredient refers to no food; left out");
        return null;
    }

    private static Map<Nutrient, Double> nutrients(Run run, FoodsFile.FoodEntry entry) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        if (entry.nutrients() == null) {
            return values;
        }
        for (Map.Entry<String, Double> value : entry.nutrients().entrySet()) {
            Nutrient nutrient = BY_CODE.get(value.getKey());
            if (nutrient == null) {
                run.warn("\"" + entry.name() + "\": the nutrient \"" + value.getKey() + "\" is not in nomd's catalog; left out");
            } else if (value.getValue() == null || value.getValue() < 0 || value.getValue().isNaN() || value.getValue().isInfinite()) {
                run.warn("\"" + entry.name() + "\": the value of " + value.getKey() + " is not a number of 0 or more; left out");
            } else {
                values.put(nutrient, value.getValue());
            }
        }
        return values;
    }

    private static String valueSource(FoodsFile.FoodEntry entry) {
        return blank(entry.valueSource()) ? IMPORT_VALUE_SOURCE : entry.valueSource().trim();
    }

    /** The food when it is the user's own (a shared one is never updated by an import), else {@code null}. */
    private static Food own(Food food) {
        return food == null || food.isShared() || food.isDeleted() ? null : food;
    }

    private static <E extends Enum<E>> E parse(Run run, FoodsFile.FoodEntry entry, String field, String value, Class<E> type) {
        if (blank(value)) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            run.warn("\"" + entry.name() + "\": unknown " + field + " \"" + value + "\"; left out");
            return null;
        }
    }

    private static LocalDate date(Run run, FoodsFile.FoodEntry entry, String text) {
        if (blank(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            run.warn("\"" + entry.name() + "\": the date \"" + text + "\" is not YYYY-MM-DD; left out");
            return null;
        }
    }

    private static String lower(Enum<?> value) {
        return value == null ? null : value.name().toLowerCase(Locale.ROOT);
    }

    private static <T> List<T> emptyToNull(List<T> list) {
        return list == null || list.isEmpty() ? null : list;
    }

    private static Double positive(Double value) {
        return value != null && value > 0 ? value : null;
    }

    private static String trim(String text) {
        return blank(text) ? null : text.trim();
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
