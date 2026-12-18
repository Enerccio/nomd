package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/**
 * What a model mapping a food to measured foods of the databases can do, to copy the vitamins and minerals the food
 * lacks: look up foods and propose the references (a food, or a mix by shares). It never gives a number: nomd copies the
 * references' values, and the user confirms them.
 */
public interface MicroTools extends FoodPhotoTools {

    /** A measured food of the databases and its share of the mix. */
    record Reference(
            @JsonPropertyDescription("The database food's id from search_foods, e.g. 'usda:174036'") String food,
            @JsonPropertyDescription("Its share of the food in percent; the shares sum to 100 (100 for a single food)")
            Double share) {
    }

    @LLMFunction(name = "search_foods", description = "Finds foods by name in the user's own foods, recipes and the food "
            + "databases. Returns each food's id, name, brand, category and energy per 100 g. Only foods of the "
            + "databases can be references; read one's values with `food`.")
    void searchFoods(FunctionContinuation continuation,
                     @LLMParam(description = "Words of the food's name in English, e.g. 'beef ground 85% lean raw'")
                     String query,
                     @LLMParam(description = "How many foods at most (default 10, at most 30)", required = false)
                     Integer limit);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, portions "
            + "and every known nutrient per 100 g.")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id: a number like 260411, or source:id for a database food") String id);

    @LLMFunction(name = "propose_references", description = "Proposes the measured foods of the databases whose "
            + "vitamins, minerals and caffeine are copied to the food: one food, or a mix by shares for a food made of several "
            + "(e.g. 80 % pork shoulder and 20 % pork fat). nomd computes the values from them, only for the nutrients "
            + "the food lacks and every reference knows; the user sees them and saves the ones they check. Calling it "
            + "again replaces the proposal. Answers with the values it gives, or with what was wrong.")
    void proposeReferences(FunctionContinuation continuation,
                           @LLMParam(description = "The reference foods with their shares") List<Reference> references,
                           @LLMParam(description = "Codes of nutrients to leave out (e.g. vitamin_d when the product "
                                   + "may be fortified differently, sodium when it is salted unlike the reference)",
                                   required = false) List<String> skip);
}
