package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.FoodRepository;

import java.util.List;
import java.util.Map;

/**
 * Foods, their nutrient values and recipes. The current user sees their own foods and the shared ones; only
 * administrators (or the application's own work) change shared foods.
 */
public interface FoodService extends ExtendableService<Food, FoodRepository> {

    /**
     * The user's and the shared foods with every word of the text at the start of a word of their name, brand or
     * aliases (diacritics do not matter; all foods when blank), the user's own first, then the best matches;
     * {@code limit <= 0} for all.
     */
    List<Food> search(String text, int limit) throws Exception;

    /**
     * Shared foods that may be what a name means, for matching: any word of the name counts, the foods sharing the
     * most (and the rarest) words first, words in the food's name weighing more than in its aliases.
     */
    List<Food> findSharedCandidates(String name, int limit) throws Exception;

    /**
     * The shared foods (the food databases) with every word of the text at the start of a word of their name, brand or
     * aliases, the best matches first; none for a text without words.
     */
    List<Food> searchShared(String text, int limit) throws Exception;

    List<Food> findByBarcode(String barcode) throws Exception;

    /** The visible food of a source's id (to find a food imported or fetched before), {@code null} when there is none. */
    Food findBySource(String source, String sourceId) throws Exception;

    /** The food of the uuid when the user may see it (their own or shared, not deleted), else {@code null}. */
    Food findVisible(String uuid) throws Exception;

    /**
     * The shared food (no owner) of a source's id, deleted or not, {@code null} when there is none: what a bulk import
     * of a food database updates.
     */
    Food findSharedBySource(String source, String sourceId) throws Exception;

    /** How many shared foods (not deleted) each source has, by source code. */
    Map<String, Long> countSharedBySource() throws Exception;

    /** Saves a food shared by every user (no owner): administrators and the application's own work only. */
    Food saveShared(Food food) throws Exception;

    /** The food's values, per 100 g (per unit for a supplement), in catalog order. */
    Map<Nutrient, Double> getNutrients(Food food) throws Exception;

    /** Where the food's values came from: the source all of them share, {@code null} when there are none or they differ. */
    String getValueSource(Food food) throws Exception;

    /**
     * Replaces the food's values. A nutrient not in the map becomes unknown.
     *
     * @param valueSource where the values came from, {@code null} for the food's own source
     */
    void setNutrients(Food food, Map<Nutrient, Double> values, String valueSource) throws Exception;

    /** The recipe's ingredients, in their order. */
    List<RecipeIngredient> getIngredients(Food recipe) throws Exception;

    /**
     * Replaces the recipe's ingredients (each with its food, and an amount in one of the food's portions or grams),
     * resolves their grams and computes the recipe.
     *
     * @return the recipe as saved
     */
    Food setIngredients(Food recipe, List<RecipeIngredient> ingredients) throws Exception;

    /**
     * Replaces the recipe's ingredients as they are given (food, grams, amount and note), without resolving portions
     * and without computing the recipe: for an import whose values come with the recipe.
     */
    void setIngredientsAsGiven(Food recipe, List<RecipeIngredient> ingredients) throws Exception;

    /**
     * Computes a recipe from its ingredients: the raw weight, and the values per 100 g of the cooked weight (the raw
     * weight when it was not weighed), stored as the recipe's values.
     *
     * @return the recipe as saved
     */
    Food computeRecipe(Food recipe) throws Exception;

    /** The recipes (visible to nobody in particular: the ids) that use the food, to compute them again after it changed. */
    List<Long> findRecipeIdsUsing(Food food) throws Exception;

}
