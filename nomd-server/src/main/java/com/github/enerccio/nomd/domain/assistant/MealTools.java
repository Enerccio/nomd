package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/** What the model answering "What should I eat?" can do: look into a food, and show its suggestions. */
public interface MealTools {

    /** A food of a suggestion. */
    record FoodRequest(
            @JsonPropertyDescription("The food's id in the inventory, a number") String food,
            @JsonPropertyDescription("How many packages or pieces of it (0.5 is half a package), for food that is counted "
                    + "in them") Double packages,
            @JsonPropertyDescription("Else grams (units of a supplement)") Double grams) {
    }

    /** A suggestion: one thing to eat, made of food at home. */
    record MealRequest(
            @JsonPropertyDescription("What it is, a few words in the user's language") String title,
            @JsonPropertyDescription("Why this one, one short sentence in the user's language: what ends soon, what it "
                    + "gives, how it is made in a few words") String why,
            @JsonPropertyDescription("The meal group it is for, by its name as in the diary") String meal,
            @JsonPropertyDescription("Every food in it, all of them from the inventory") List<FoodRequest> foods) {
    }

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: portions, every known nutrient per 100 g "
            + "and a recipe's ingredients. Only when a suggestion hangs on it: the inventory already says the calories and "
            + "macronutrients.")
    void food(FunctionContinuation continuation, @LLMParam(description = "The food's id") String id);

    @LLMFunction(name = "suggest_meals", description = "Shows the user your suggestions, the best first; a new call replaces "
            + "them. Answers with what each gives and leaves of the day's budget, or with what was wrong.")
    void suggestMeals(FunctionContinuation continuation,
                      @LLMParam(description = "One to four suggestions") List<MealRequest> meals);
}
