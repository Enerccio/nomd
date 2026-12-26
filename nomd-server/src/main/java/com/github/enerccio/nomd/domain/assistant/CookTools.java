package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/** What the model answering "What can I cook?" can do: look into a recipe, and show the ones it picks. */
public interface CookTools {

    /** What covers an ingredient that is missing, or there only partly. */
    record CoverRequest(
            @JsonPropertyDescription("The food id of the ingredient") String ingredient,
            @JsonPropertyDescription("The number of the item at home that covers it (#12); left out when the dish works "
                    + "without the ingredient") String item,
            @JsonPropertyDescription("same_kind: it is the same kind of food under another name (your guess, the user sees "
                    + "it as one); replacement: another food instead of it, or doing without it") String kind,
            @JsonPropertyDescription("A few words in the user's language when there is something to say: how much, what "
                    + "changes") String note) {
    }

    /** A recipe picked. */
    record CookRequest(
            @JsonPropertyDescription("The recipe's food id") String recipe,
            @JsonPropertyDescription("Why this one, one short sentence in the user's language") String why,
            @JsonPropertyDescription("What covers its missing ingredients, where something at home does")
            List<CoverRequest> covers) {
    }

    @LLMFunction(name = "food", description = "Shows a recipe or food by its id: a recipe's ingredients with their amounts, "
            + "every known nutrient per 100 g.")
    void food(FunctionContinuation continuation, @LLMParam(description = "The food's id") String id);

    @LLMFunction(name = "pick_recipes", description = "Shows the user the recipes you pick, the best first; a new call "
            + "replaces them. Answers with what is still missing of each, or with what was wrong.")
    void pickRecipes(FunctionContinuation continuation,
                     @LLMParam(description = "One to six recipes of the list") List<CookRequest> recipes);
}
