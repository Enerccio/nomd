package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * What a model estimating the missing values of foods (water, fiber, sugars) can do: look up foods (similar foods of the
 * databases have them measured) and propose a missing value of each food it was given. Nothing is stored: the user
 * confirms each proposal.
 */
public interface EstimateTools extends FoodPhotoTools {

    @LLMFunction(name = "search_foods", description = "Finds foods by name in the user's own foods, recipes and the food "
            + "databases. Returns each food's id, name, brand, category and energy per 100 g. Use the id with `food` to "
            + "see a similar food's measured values.")
    void searchFoods(FunctionContinuation continuation,
                     @LLMParam(description = "Words of the food's name, e.g. 'canned tomatoes'") String query,
                     @LLMParam(description = "How many foods at most (default 10, at most 30)", required = false)
                     Integer limit);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, portions "
            + "and every known nutrient per 100 g.")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id: a number like 260411, or source:id for a database food") String id);

    @LLMFunction(name = "propose_value", description = "Proposes one missing value of one of the foods you were asked "
            + "about, in grams per 100 g. The user checks it before it is kept. Call it once for every missing value you "
            + "can estimate; leave out one you cannot.")
    void proposeValue(FunctionContinuation continuation,
                      @LLMParam(description = "The food's id as given") String food,
                      @LLMParam(description = "The nutrient: water, fiber or sugars (only one the food is missing)")
                      String nutrient,
                      @LLMParam(description = "Grams per 100 g") Double grams,
                      @LLMParam(description = "One short sentence: what the estimate rests on (the similar "
                              + "database food and its value, or the food's values)") String reason);
}
