package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * The tools of finding the user's own foods, supplements or recipes from a description: search them, look into one,
 * and show the ones found to the user.
 */
public interface FoodFinderTools extends FoodPhotoTools {

    @LLMFunction(name = "search_my_foods", description = "Searches the user's own foods, supplements or recipes (those "
            + "the search is about) by words of the name, brand, category, aliases or notes, the category, the day "
            + "made, the amount of a nutrient per 100 g and whether they have notes. Every part may be left out: none "
            + "lists them all. Returns each with its id, name, brand, category, the day made, kcal, protein, carbs and "
            + "fat per 100 g (per unit for a supplement) and the start of its notes; the newest first, or by name.")
    void searchMyFoods(FunctionContinuation continuation,
                       @LLMParam(description = "Words that must all be in the name, brand, category, aliases or "
                               + "notes, e.g. 'goulash'; one word finds more. Leave out for any", required = false)
                       String words,
                       @LLMParam(description = "The kind: food, supplement or recipe, among those searched; leave out "
                               + "for all of them", required = false) String kind,
                       @LLMParam(description = "A category, as `categories` lists them", required = false)
                       String category,
                       @LLMParam(description = "The first day made, an ISO date", required = false) String from,
                       @LLMParam(description = "The last day made (included), an ISO date", required = false)
                       String to,
                       @LLMParam(description = "A nutrient filtered by min and max per 100 g: energy, protein, carbs, "
                               + "fat, fiber, sugars, or any nutrient's code", required = false) String nutrient,
                       @LLMParam(description = "The least of the nutrient per 100 g (kcal for energy, g for "
                               + "macronutrients)", required = false) Double min,
                       @LLMParam(description = "The most of the nutrient per 100 g", required = false) Double max,
                       @LLMParam(description = "true for only those with notes", required = false) Boolean hasNote,
                       @LLMParam(description = "true to search forward from `from` (the oldest first); default "
                               + "false, back from `to` or today", required = false) Boolean forward,
                       @LLMParam(description = "date (default, the newest first) or name", required = false)
                       String sort,
                       @LLMParam(description = "How many at most (default 50, at most 200)", required = false)
                       Integer limit);

    @LLMFunction(name = "categories", description = "The categories of the user's foods searched, each with how many "
            + "foods it has.")
    void categories(FunctionContinuation continuation);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, "
            + "portions, its notes, every known nutrient per 100 g and, for a recipe, its final weight and its "
            + "ingredients with their amounts.")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id, as the search gives it") String id);

    @LLMFunction(name = "show_foods", description = "Shows the user the foods you found, in this order, as a list "
            + "they can open. Call it once you know which foods answer the user, before you answer; a new call "
            + "replaces the list.")
    void showFoods(FunctionContinuation continuation,
                   @LLMParam(description = "The ids of the foods, separated by commas, the best first") String ids);
}
