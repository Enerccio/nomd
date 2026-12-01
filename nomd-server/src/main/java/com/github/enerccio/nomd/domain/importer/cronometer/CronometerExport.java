package com.github.enerccio.nomd.domain.importer.cronometer;

import java.util.List;
import java.util.Map;

/**
 * The files read from Cronometer's web app (Cronometer's own export has no custom foods or recipes): one file of
 * custom foods ({@code foods}) or of recipes ({@code recipes}). Every value is the text the page showed.
 */
public final class CronometerExport {

    private CronometerExport() {
    }

    /** A file: {@code foods} or {@code recipes} is set. */
    public record File(String exportedAt, Integer total, Integer count, List<FoodItem> foods, List<RecipeItem> recipes) {
    }

    /**
     * A custom food.
     *
     * @param idLine      "Food #123, Data Source: Custom"
     * @param servings    the food's serving sizes
     * @param nutrients   "Energy (kcal)" to "123.45" (or "<0.01")
     * @param nutrientsIn what the values are of: "Serving — 200g", or "g" for one gram
     */
    public record FoodItem(String idLine, String name, String notes, List<Serving> servings, Map<String, String> nutrients,
                           String nutrientsIn) {
    }

    /** A serving size: "Serving" of "200" g ("n/a" when it has no weight). */
    public record Serving(String measure, String grams) {
    }

    /**
     * A recipe.
     *
     * @param servingInputs the recipe's serving setup as the page's fields show it: for a recipe set up by weight
     *                      {@code [1, g, <total weight>, 1, full recipe, 1, 1, Serving, <servings>, 1]}
     * @param nutrientsIn   what the values are of: "full recipe — 1234g", "Serving — 300g" or "g"
     */
    public record RecipeItem(String idLine, String name, List<String> servingInputs, String notes,
                             List<Ingredient> ingredients, Map<String, String> nutrients, String nutrientsIn) {
    }

    /**
     * An ingredient line: the food, its database ("Custom", "NCCDB", "USDA"...), the amount and unit as entered, the
     * kcal and the weight ("123.4 g" or "Unknown").
     */
    public record Ingredient(String name, String db, String amount, String unit, String kcal, String weight) {
    }
}
