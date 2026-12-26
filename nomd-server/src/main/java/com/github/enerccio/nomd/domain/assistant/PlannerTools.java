package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/**
 * What the cooking planner can do: find foods for the ingredients, ask the user with answers to tap, and put a dish on a card
 * the user confirms. Nothing is saved by it.
 */
public interface PlannerTools {

    /** An answer to tap. */
    record ChoiceRequest(
            @JsonPropertyDescription("The answer, a few words in the user's language; for a recipe its name") String text,
            @JsonPropertyDescription("A few words more when they help to choose: the site and what is special about the recipe") String detail,
            @JsonPropertyDescription("For a recipe of the web: the address of its page, as the web search gave it") String url) {
    }

    /** A question to the user. */
    record QuestionRequest(
            @JsonPropertyDescription("The question, short, in the user's language") String question,
            @JsonPropertyDescription("Two to six answers to tap; the user may write another one") List<ChoiceRequest> choices,
            @JsonPropertyDescription("Whether several answers may be picked") Boolean several) {
    }

    /** An ingredient of a dish. */
    record IngredientRequest(
            @JsonPropertyDescription("The food's id from find_ingredients, inventory or food; left out only when no food fits") String food,
            @JsonPropertyDescription("The name of an ingredient no food fits, in the user's language")
            String name,
            @JsonPropertyDescription("Grams for the whole recipe, or the number of the portion when a portion is given")
            Double amount,
            @JsonPropertyDescription("The name of one of the food's portions when the amount counts portions")
            String portion,
            @JsonPropertyDescription("Only for a replacement: what the recipe has instead") String insteadOf,
            @JsonPropertyDescription("Only for a replacement: what it changes in the dish, a few words")
            String effect) {
    }

    /** Food at home that is an ingredient under another name. */
    record StandInRequest(
            @JsonPropertyDescription("The ingredient's food id") String ingredient,
            @JsonPropertyDescription("The number of the item at home (#12)") String item) {
    }

    @LLMFunction(name = "find_ingredients", description = "Finds foods for ingredients, all of them in one call: for each name "
            + "what is at home, then the user's foods and the food databases, with their ids, energy and portions.")
    void findIngredients(FunctionContinuation continuation,
                         @LLMParam(description = "A name for each ingredient, as a food database calls it (sour cream; beef, "
                                 + "minced, raw); add the name in the user's language after a | (sour cream|kyslá smotana)")
                         List<String> names);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: portions, every known nutrient, and for a "
            + "recipe its ingredients with their ids.")
    void food(FunctionContinuation continuation, @LLMParam(description = "The food's id") String id);

    @LLMFunction(name = "ask_user", description = "Shows the user questions with answers to tap, or recipes to choose from. "
            + "They answer in their next message: end your turn after it.")
    void askUser(FunctionContinuation continuation,
                 @LLMParam(description = "One to three questions") List<QuestionRequest> questions);

    @LLMFunction(name = "propose_dish", description = "Puts a dish on a card the user confirms, or changes the one of the "
            + "number: then a field left out keeps its value, and ingredients given replace all of them. Answers with the "
            + "portion's nutrients, what is at home and what has to be bought, or with what was wrong.")
    void proposeDish(FunctionContinuation continuation,
                     @LLMParam(description = "The number of the dish to change; left out for another dish", required = false)
                     Integer dish,
                     @LLMParam(description = "The dish's name in the user's language, translated "
                             + "when the page is in another one", required = false) String name,
                     @LLMParam(description = "The food id of the user's own recipe it is; without ingredients it is cooked as "
                             + "it is, with ingredients it is saved as a changed copy", required = false) String recipe,
                     @LLMParam(description = "The ingredients of the whole recipe", required = false)
                     List<IngredientRequest> ingredients,
                     @LLMParam(description = "How many portions the whole recipe makes", required = false) Double servings,
                     @LLMParam(description = "The steps, numbered, one a line, short, in your own words and the user's "
                             + "language", required = false) String steps,
                     @LLMParam(description = "The address of the page the recipe was read from", required = false)
                     String source,
                     @LLMParam(description = "Where a recipe without a page and not the user's own comes from: user (they told "
                             + "it to you) or model (you wrote it, only because they asked you to)", required = false)
                     String writtenBy,
                     @LLMParam(description = "How many portions are cooked; left out: all of the recipe", required = false)
                     Double portions,
                     @LLMParam(description = "The day it is cooked, YYYY-MM-DD, or none for some day", required = false)
                     String day,
                     @LLMParam(description = "Food at home that is an ingredient under another name", required = false)
                     List<StandInRequest> atHome);

    @LLMFunction(name = "drop_dish", description = "Takes a dish that is not confirmed off the user's cards.")
    void dropDish(FunctionContinuation continuation, @LLMParam(description = "The dish's number") Integer dish);
}
