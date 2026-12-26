package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/** Saving a recipe, for an agent outside whose user confirms its calls: what the cooking planner does with its card. */
public interface RecipeSaveTools {

    @LLMFunction(name = "save_recipe", description = "Saves a new recipe of the user's from foods nomd knows; its nutrients "
            + "are computed from them. Take the recipe from a page you read (give its address), from the user, or from one of "
            + "their recipes; never make one up unless they ask for it. Answers with the recipe's id (for plan_recipe).")
    void saveRecipe(FunctionContinuation continuation,
                    @LLMParam(description = "The recipe's name, in the user's language") String name,
                    @LLMParam(description = "The ingredients of the whole recipe") List<PlannerTools.IngredientRequest> ingredients,
                    @LLMParam(description = "How many portions the whole recipe makes") Double servings,
                    @LLMParam(description = "The steps, numbered, one a line, short, in your own words and the user's language")
                    String steps,
                    @LLMParam(description = "The address of the page the recipe was read from", required = false) String source,
                    @LLMParam(description = "The food id of the user's own recipe it is a changed copy of", required = false)
                    String recipe,
                    @LLMParam(description = "Without a page and an own recipe: user (they told it to you) or model (you wrote "
                            + "it, because they asked you to)", required = false) String writtenBy);
}
