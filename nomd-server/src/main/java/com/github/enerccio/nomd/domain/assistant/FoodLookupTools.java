package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** Finding the foods of what a photo shows: by name, by barcode, looking into one, and the codes of the nutrients. */
public interface FoodLookupTools extends FoodPhotoTools {

    @LLMFunction(name = "search_foods", description = "Finds foods by name in the user's own foods, recipes and the food "
            + "databases. Returns each food's id, name, brand, category and energy per 100 g; the other tools take "
            + "the id.")
    void searchFoods(FunctionContinuation continuation,
                     @LLMParam(description = "Words of the food's name, e.g. 'rye bread'") String query,
                     @LLMParam(description = "How many foods at most (default 10, at most 30)", required = false)
                     Integer limit);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, portions, "
            + "every known nutrient per 100 g and, for a recipe, its final weight and its ingredients with their ids.")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id: a number like 260411, or source:id for a database food") String id);

    @LLMFunction(name = "find_barcode", description = "Finds the foods with a barcode (EAN) in the user's own foods and "
            + "the food databases.")
    void findBarcode(FunctionContinuation continuation,
                     @LLMParam(description = "The barcode's digits") String barcode);

    @LLMFunction(name = "nutrient_codes", description = "Every nutrient nomd keeps, with its code: vitamins, "
            + "minerals and the rest beyond a label's usual lines, then the user's own nutrients (codes own_...). Call it "
            + "when a label (or a supplement's) prints such values, so that each goes into create_food with its code "
            + "and the unit the label prints.")
    void nutrientCodes(FunctionContinuation continuation);
}
