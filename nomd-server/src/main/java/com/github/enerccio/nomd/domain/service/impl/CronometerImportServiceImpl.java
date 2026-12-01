package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.importer.cronometer.CronometerExport;
import com.github.enerccio.nomd.domain.importer.cronometer.CronometerNutrients;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.CronometerImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CronometerImportServiceImpl implements CronometerImportService {

    /** The source of a Cronometer value. */
    static final String VALUE_SOURCE = "cronometer";

    /** The source of the energy of a placeholder food, worked out from a recipe line. */
    static final String INGREDIENT_VALUE_SOURCE = "cronometer-ingredient";

    private static final Gson GSON = new Gson();
    private static final Pattern ID = Pattern.compile("^(Food|Recipe) #(\\d+)");
    /** "Serving — 200g", "full recipe — 1,234.5g", "oz — 28.35g". */
    private static final Pattern SHOWN_GRAMS = Pattern.compile("—\\s*([\\d.,]+)\\s*g\\s*$");
    private static final Pattern GRAMS = Pattern.compile("^\\s*([\\d.,]+)\\s*g?\\s*$");
    private static final int MAX_WARNINGS = 200;

    @Autowired
    private FoodService foodService;

    /**
     * Not one transaction: each food is written in its own (through {@link FoodService}), so the persistence context
     * stays small; a single transaction over thousands of foods and their values gets slower with every row. An
     * import that stops half way is simply run again (it updates what it imported).
     */
    @Override
    @NoTx
    public Result importFile(String json) throws Exception {
        CronometerExport.File file;
        try {
            file = GSON.fromJson(json, CronometerExport.File.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("not JSON: " + e.getMessage(), e);
        }
        if (file == null || (file.foods() == null && file.recipes() == null)) {
            throw new IllegalArgumentException("neither custom foods nor recipes");
        }
        Run run = new Run();
        if (file.foods() != null) {
            for (CronometerExport.FoodItem item : file.foods()) {
                importFood(run, item);
            }
        }
        if (file.recipes() != null) {
            importRecipes(run, file.recipes());
        }
        return new Result(run.foods, run.recipes, run.placeholders, List.copyOf(run.warnings));
    }

    private static final class Run {
        int foods;
        int recipes;
        int placeholders;
        final Set<String> warnings = new LinkedHashSet<>();
        /** The user's foods by name, Cronometer's first: what a custom ingredient is. */
        Map<String, Food> byName;

        void warn(String text) {
            if (warnings.size() < MAX_WARNINGS) {
                warnings.add(text);
            }
        }
    }

    // --- foods ---

    private void importFood(Run run, CronometerExport.FoodItem item) throws Exception {
        String id = id(item.idLine(), "Food");
        if (id == null || blank(item.name())) {
            run.warn("A food without an id or a name was left out");
            return;
        }
        Food food = findOrNew(FoodSources.CRONOMETER, "food-" + id);
        food.setName(item.name().trim());
        food.setKind(FoodKind.FOOD);
        food.setNotes(blank(item.notes()) ? null : item.notes());
        food.setProvenance(Provenance.IMPORT);
        List<Portion> portions = new ArrayList<>();
        if (item.servings() != null) {
            int n = 0;
            for (CronometerExport.Serving serving : item.servings()) {
                Double grams = grams(serving.grams());
                if (grams != null && grams > 0 && !blank(serving.measure())) {
                    portions.add(new Portion("c" + (++n), serving.measure().trim(), grams));
                }
            }
        }
        food.setPortions(portions);
        food = foodService.save(food);
        Double shown = shownGrams(item.nutrientsIn(), item.servings());
        if (shown == null || shown <= 0) {
            run.warn("Food \"" + food.getName() + "\": the values are of \"" + item.nutrientsIn() + "\", which has no weight; no values imported");
            foodService.setNutrients(food, Map.of(), VALUE_SOURCE);
        } else {
            foodService.setNutrients(food, scale(run, food.getName(), item.nutrients(), 100.0 / shown), VALUE_SOURCE);
        }
        run.foods++;
    }

    /** The grams the shown values are of: the weight in "Serving — 200g", 1 for "g", or a serving's weight by its name. */
    static Double shownGrams(String nutrientsIn, List<CronometerExport.Serving> servings) {
        if (nutrientsIn == null) {
            return null;
        }
        String text = nutrientsIn.trim();
        if (text.equals("g")) {
            return 1.0;
        }
        Matcher m = SHOWN_GRAMS.matcher(text);
        if (m.find()) {
            return CronometerNutrients.value(m.group(1));
        }
        if (servings != null) {
            for (CronometerExport.Serving serving : servings) {
                if (text.equalsIgnoreCase(serving.measure() == null ? "" : serving.measure().trim())) {
                    return grams(serving.grams());
                }
            }
        }
        return null;
    }

    // --- recipes ---

    private void importRecipes(Run run, List<CronometerExport.RecipeItem> items) throws Exception {
        run.byName = new HashMap<>();
        for (Food food : foodService.findAllForUser()) {
            if (food.isDeleted() || food.getName() == null) {
                continue;
            }
            Food known = run.byName.get(food.getName());
            if (known == null || (!FoodSources.CRONOMETER.equals(known.getSource()) && FoodSources.CRONOMETER.equals(food.getSource()))) {
                run.byName.put(food.getName(), food);
            }
        }
        // the recipes first, so recipes made of recipes find them
        Map<CronometerExport.RecipeItem, Food> saved = new LinkedHashMap<>();
        for (CronometerExport.RecipeItem item : items) {
            String id = id(item.idLine(), "Recipe");
            if (id == null || blank(item.name())) {
                run.warn("A recipe without an id or a name was left out");
                continue;
            }
            Food recipe = findOrNew(FoodSources.CRONOMETER, "recipe-" + id);
            recipe.setName(item.name().trim());
            recipe.setKind(FoodKind.RECIPE);
            recipe.setNotes(blank(item.notes()) ? null : item.notes());
            recipe.setProvenance(Provenance.IMPORT);
            recipe = foodService.save(recipe);
            run.byName.put(recipe.getName(), recipe);
            saved.put(item, recipe);
        }
        for (Map.Entry<CronometerExport.RecipeItem, Food> entry : saved.entrySet()) {
            importRecipe(run, entry.getKey(), entry.getValue());
            run.recipes++;
        }
    }

    private void importRecipe(Run run, CronometerExport.RecipeItem item, Food recipe) throws Exception {
        List<CronometerExport.Ingredient> lines = item.ingredients() == null ? List.of() : item.ingredients();
        List<RecipeIngredient> ingredients = new ArrayList<>();
        double raw = 0;
        double kcal = 0;
        for (CronometerExport.Ingredient line : lines) {
            Double grams = grams(line.weight());
            Double lineKcal = CronometerNutrients.value(line.kcal());
            if (grams != null) {
                raw += grams;
            }
            if (lineKcal != null) {
                kcal += lineKcal;
            }
            Food food = ingredientFood(run, recipe, line, grams, lineKcal);
            if (food == null) {
                continue;
            }
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(food);
            ingredient.setGrams(grams);
            ingredient.setAmount(grams);
            ingredient.setNote(join(line.amount(), line.unit()));
            ingredients.add(ingredient);
        }
        recipe.setRawWeight(raw > 0 ? raw : null);
        List<String> setup = item.servingInputs() == null ? List.of() : item.servingInputs();
        Double total = setup.size() > 2 && "g".equals(setup.get(1)) ? CronometerNutrients.value(setup.get(2)) : null;
        recipe.setCookedWeight(total != null && total > 0 ? total : null);
        recipe.setServings(setup.size() > 8 ? CronometerNutrients.value(setup.get(8)) : null);
        recipe = foodService.save(recipe);
        foodService.setIngredientsAsGiven(recipe, ingredients);

        // which share of the whole recipe the values are of: the shown energy against the ingredients' energy
        Map<String, String> shown = item.nutrients() == null ? Map.of() : item.nutrients();
        Double energy = CronometerNutrients.value(shown.get("Energy (kcal)"));
        Double share = null;
        if (energy != null && energy > 0 && kcal > 0) {
            share = energy / kcal;
        } else if (item.nutrientsIn() != null && item.nutrientsIn().trim().startsWith("full recipe")) {
            share = 1.0;
        }
        Double weight = recipe.getFinalWeight();
        if (share == null || weight == null || weight <= 0) {
            run.warn("Recipe \"" + recipe.getName() + "\": the basis of its values is unknown; no values imported");
            foodService.setNutrients(recipe, Map.of(), VALUE_SOURCE);
            return;
        }
        foodService.setNutrients(recipe, scale(run, recipe.getName(), shown, 100.0 / (share * weight)), VALUE_SOURCE);
    }

    private Food ingredientFood(Run run, Food recipe, CronometerExport.Ingredient line, Double grams, Double kcal) throws Exception {
        if (blank(line.name())) {
            run.warn("Recipe \"" + recipe.getName() + "\": an ingredient without a name was left out");
            return null;
        }
        String name = line.name().trim();
        String db = blank(line.db()) ? "Unknown" : line.db().trim();
        if (db.equals("Custom")) {
            Food food = run.byName.get(name);
            if (food != null) {
                return food;
            }
            run.warn("Recipe \"" + recipe.getName() + "\": the custom food \"" + name + "\" is not imported; kept as a placeholder");
        }
        String source = "cronometer-" + db.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        String sourceId = sourceId(name);
        Food placeholder = foodService.findBySource(source, sourceId);
        if (placeholder != null && !placeholder.isShared()) {
            return placeholder;
        }
        placeholder = new Food();
        placeholder.setName(name);
        placeholder.setKind(FoodKind.FOOD);
        placeholder.setSource(source);
        placeholder.setSourceId(sourceId);
        placeholder.setCategory("Cronometer " + db);
        placeholder.setProvenance(Provenance.IMPORT);
        placeholder.setNotes("From a Cronometer recipe; to be matched to a food database.");
        placeholder = foodService.save(placeholder);
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        if (grams != null && grams > 0 && kcal != null) {
            values.put(Nutrient.ENERGY, kcal * 100.0 / grams);
        }
        foodService.setNutrients(placeholder, values, INGREDIENT_VALUE_SOURCE);
        run.placeholders++;
        return placeholder;
    }

    // --- helpers ---

    private Food findOrNew(String source, String sourceId) throws Exception {
        Food food = foodService.findBySource(source, sourceId);
        if (food != null && !food.isShared()) {
            return food;
        }
        Food created = new Food();
        created.setSource(source);
        created.setSourceId(sourceId);
        return created;
    }

    private static Map<Nutrient, Double> scale(Run run, String what, Map<String, String> shown, double factor) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        if (shown == null) {
            return values;
        }
        for (Map.Entry<String, String> entry : shown.entrySet()) {
            CronometerNutrients.Match match = CronometerNutrients.of(entry.getKey());
            switch (match) {
                case CronometerNutrients.Known known -> {
                    Double value = CronometerNutrients.value(entry.getValue());
                    if (value == null) {
                        run.warn("\"" + what + "\": the value of " + entry.getKey() + " is not a number");
                    } else {
                        values.put(known.nutrient(), value * factor);
                    }
                }
                case CronometerNutrients.Derived ignored -> {
                }
                case CronometerNutrients.Unknown unknown -> run.warn(unknown.reason());
            }
        }
        return values;
    }

    /** The number of "Food #123, Data Source: Custom", {@code null} when it is not of the kind. */
    static String id(String idLine, String kind) {
        if (idLine == null) {
            return null;
        }
        Matcher m = ID.matcher(idLine.trim());
        return m.find() && m.group(1).equals(kind) ? m.group(2) : null;
    }

    /** Grams of "123.4 g" or "200", {@code null} for "n/a", "Unknown" and the like. */
    static Double grams(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = GRAMS.matcher(text);
        return m.matches() ? CronometerNutrients.value(m.group(1)) : null;
    }

    /** A source id from a name: the name itself, or its start and a hash when it is too long for the column. */
    static String sourceId(String name) throws Exception {
        if (name.length() <= 128) {
            return name;
        }
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
        return name.substring(0, 100) + "#" + HexFormat.of().formatHex(hash, 0, 12);
    }

    private static String join(String amount, String unit) {
        String a = amount == null ? "" : amount.trim();
        String u = unit == null ? "" : unit.trim();
        String text = (a + " " + u).trim();
        return text.isEmpty() ? null : text;
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
