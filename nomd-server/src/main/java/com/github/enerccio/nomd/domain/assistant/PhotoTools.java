package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/**
 * What the model logging food from photos can do: find foods, look into one, and propose the diary entries (each call
 * replaces the proposal; the user accepts it, changes it by talking, or discards it).
 */
public interface PhotoTools {

    /** An entry the model proposes. */
    record EntryRequest(
            @JsonPropertyDescription("The food's id from search_foods or food: a number, or source:id") String food,
            @JsonPropertyDescription("How much: grams, or the number of the portion when a portion is given") Double amount,
            @JsonPropertyDescription("The name of one of the food's portions (as food shows them) when the amount "
                    + "counts portions; leave it out for grams") String portion,
            @JsonPropertyDescription("A short note for the user, e.g. 'estimated from the photo'") String note) {
    }

    @LLMFunction(name = "search_foods", description = "Finds foods by name in the user's own foods, recipes and the food "
            + "databases. Returns each food's id, name, brand, category and energy per 100 g. Use the id with `food` "
            + "and `propose_entries`.")
    void searchFoods(FunctionContinuation continuation,
                     @LLMParam(description = "Words of the food's name, e.g. 'rye bread'") String query,
                     @LLMParam(description = "How many foods at most (default 10, at most 30)", required = false)
                     Integer limit);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, portions, "
            + "every known nutrient per 100 g and, for a recipe, its final weight and its ingredients with their ids.")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id: a number like 260411, or source:id for a database food") String id);

    @LLMFunction(name = "propose_entries", description = "Sets the diary entries proposed to the user, replacing any "
            + "proposed before. Answers with each entry's food, amount and calories, or with what was wrong (then "
            + "nothing is proposed: fix it and call again).")
    void proposeEntries(FunctionContinuation continuation,
                        @LLMParam(description = "The entries, all of them") List<EntryRequest> entries);
}
