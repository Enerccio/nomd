package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Editing a food as a whole, as the food view does: what the diary would feel, saving the food with its values (and
 * what follows from it: diary entries in a portion whose weight changed, recipes using it), copying a food.
 */
public interface FoodEditService {

    /**
     * Where the user's diary has the food.
     *
     * @param entries   how many entries
     * @param byPortion entries per portion key they were logged in (grams are not counted here)
     */
    record DiaryUse(int entries, Map<String, Integer> byPortion) {

        /** How many entries are in any of the portions. */
        public int inPortions(Set<String> keys) {
            int count = 0;
            for (String key : keys) {
                count += byPortion.getOrDefault(key, 0);
            }
            return count;
        }
    }

    /**
     * @param food           the food as saved
     * @param entriesUpdated diary entries whose grams followed a changed portion
     * @param recipesUpdated recipes using the food that were computed again
     */
    record Saved(Food food, int entriesUpdated, int recipesUpdated) {
    }

    /** Where the user's diary has the food. */
    DiaryUse diaryUse(Food food) throws Exception;

    /**
     * The keys of the stored food's portions that the edited food weighs differently or no longer has: the diary entries
     * logged in them change when it is saved.
     */
    Set<String> changedPortions(Food edited) throws Exception;

    /**
     * Saves the user's own food. Entries logged in a portion whose weight changed keep their number of portions and
     * get the new grams; those in a portion that is gone keep their grams (logged in grams from then on). When the
     * values or portions changed, the user's recipes using the food are computed again.
     *
     * @param values the values per 100 g (per unit), {@code null} to leave them as they are
     */
    Saved save(Food food, Map<Nutrient, Double> values) throws Exception;

    /**
     * Saves the user's own recipe (new or stored) with its ingredients (each a food with an amount in one of its
     * portions or grams, in their order), and computes it: its values, and the weights of its portions by count from
     * its final weight. Entries logged in a portion whose weight changed follow it, as in {@link #save}, and the user's
     * recipes using this one are computed again (and theirs, in turn).
     */
    Saved saveRecipe(Food recipe, List<RecipeIngredient> ingredients) throws Exception;

    /**
     * Sets one value of a food (not a recipe) with where it came from, then computes again the recipes using it (the
     * user's; everyone's for a shared food, which only an administrator changes). Returns how many recipes were
     * computed.
     *
     * @throws SecurityException when the food is neither the user's nor (for an administrator) shared
     */
    int setValue(Food food, Nutrient nutrient, Double amount, String valueSource) throws Exception;

    /**
     * Sets several values of a food (not a recipe) with where they came from, as {@link #setValue}, and computes the
     * recipes using it once. Returns how many recipes were computed.
     */
    int setValues(Food food, Map<Nutrient, Double> amounts, String valueSource) throws Exception;

    /**
     * Copies a food (the user's own or a shared one) into a new food of the user's with the name: its portions,
     * barcodes, notes and values (keeping where the values came from); a recipe with its ingredients.
     */
    Food duplicate(Food food, String name) throws Exception;

    /**
     * The user's own version of a shared food (a database's food they edit for themselves), made when they have none:
     * a copy of it with its values, portions and the user's description, which takes the original's place for the user
     * (search, barcodes, logging, recipes, stacks, the assistant). The user's diary entries and the ingredients of their
     * recipes move to the version, so a change of it changes their past days too.
     *
     * @throws IllegalArgumentException when the food is not a shared one
     */
    Food personalize(Food food) throws Exception;

    /**
     * Goes back from the user's version to the shared food it is based on: the user's diary entries and recipe
     * ingredients move back to the original (an entry in a portion it does not have keeps its grams), the recipes are
     * computed again and the version goes to the trash. Returns the original.
     *
     * @throws IllegalArgumentException when the food is not the user's version of a shared food that still exists
     */
    Food revert(Food version) throws Exception;

    /**
     * Merges the user's own food (not a recipe) into another one of the same kind (the user's or a database's, the user's
     * version of it when they have one): the user's diary entries, recipe ingredients and stack items move to it (an
     * entry in a portion it does not have keeps its grams; a supplement's entry keeps the values it was logged with), an
     * own target gets the barcodes it lacked, the recipes are computed again and the food goes to the trash. Returns the
     * target.
     *
     * @throws IllegalArgumentException when either is not such a food, or they are the same
     */
    Food merge(Food food, Food into) throws Exception;

    /** The categories of the user's foods, sorted, for picking one. */
    List<String> categories() throws Exception;

    /** The brands of the user's foods, sorted, for picking one. */
    List<String> brands() throws Exception;

    /** What refreshing a reference database's cached foods changed. */
    record Refreshed(int foods, int entriesUpdated, int recipesUpdated) {
    }

    /**
     * Refreshes the cached copies of a reference database's foods from its file (after an import of a new release):
     * name, category, portions and values. Every user's diary entries in a portion whose weight changed keep their
     * number of portions, and the recipes using a refreshed food are computed again. A cached food missing from the
     * file stays as it is. Administrators and the application's own work only.
     */
    Refreshed refreshCached(String source) throws Exception;
}
