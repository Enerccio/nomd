package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * What the recipe assistant can do: what {@link LabelTools} can (find foods, look into one, create one from a label)
 * and change the recipe being edited: its ingredients, final weight, portions and name. The changes go into the editor;
 * the user saves the recipe.
 */
public interface RecipeTools extends LabelTools {

    @LLMFunction(name = "add_ingredient", description = "Adds an ingredient at the end of the recipe. The amount is "
            + "grams, or a number of one of the food's portions. Weighed in one of the user's containers (a bowl on the "
            + "scale), give the container: the amount is then what the scale shows and nomd takes the container's "
            + "weight off. Answers with the recipe as it is now, or with what was wrong.")
    void addIngredient(FunctionContinuation continuation,
                       @LLMParam(description = "The food's id from search_foods or food: a number, or source:id")
                       String food,
                       @LLMParam(description = "Grams, or the number of the portion when a portion is given")
                       Double amount,
                       @LLMParam(description = "The name of one of the food's portions when the amount counts "
                               + "portions; leave it out for grams", required = false) String portion,
                       @LLMParam(description = "The name of the user's container the food was weighed in, only "
                               + "when a photo shows it on the scale or the user says so; leave it out otherwise "
                               + "(a bare scale or a package is no container)", required = false) String container,
                       @LLMParam(description = "Whether the container's lid was on the scale too", required = false)
                       Boolean withLid);

    @LLMFunction(name = "change_ingredient", description = "Changes the amount (and unit) of an ingredient, or puts "
            + "another food in its place. Answers with the recipe as it is now, or with what was wrong.")
    void changeIngredient(FunctionContinuation continuation,
                          @LLMParam(description = "The ingredient's number in the recipe (1 the first)")
                          Integer number,
                          @LLMParam(description = "The new amount: grams, or the number of the portion")
                          Double amount,
                          @LLMParam(description = "The portion the amount counts; leave it out for grams",
                                  required = false) String portion,
                          @LLMParam(description = "Another food's id to put in its place; leave it out to keep the "
                                  + "food", required = false) String food,
                          @LLMParam(description = "The container it was weighed in, as for add_ingredient",
                                  required = false) String container,
                          @LLMParam(description = "Whether the container's lid was on the scale too", required = false)
                          Boolean withLid);

    @LLMFunction(name = "remove_ingredient", description = "Removes an ingredient. The others' numbers after it move "
            + "up by one. Answers with the recipe as it is now.")
    void removeIngredient(FunctionContinuation continuation,
                          @LLMParam(description = "The ingredient's number in the recipe (1 the first)")
                          Integer number);

    @LLMFunction(name = "set_final_weight", description = "Sets what the finished dish weighs (its values are divided "
            + "by it; the difference to the ingredients is the water cooked off or taken up). Weighed in one of the "
            + "user's containers (the pot it was cooked in), give the container: nomd takes its weight off. Without "
            + "grams the final weight is cleared (the ingredients' weight counts then).")
    void setFinalWeight(FunctionContinuation continuation,
                        @LLMParam(description = "Grams on the scale; leave it out to clear the final weight",
                                required = false) Double grams,
                        @LLMParam(description = "The name of the user's container the dish was weighed in, only "
                                + "when a photo shows it or the user says so; leave it out otherwise",
                                required = false) String container,
                        @LLMParam(description = "Whether the container's lid was on the scale too", required = false)
                        Boolean withLid);

    @LLMFunction(name = "set_portion", description = "Adds a portion of the recipe, or changes the one of that name: "
            + "either the dish divided into a number of portions (count: its weight follows the final weight), or a "
            + "portion of a fixed weight (grams). Without count and grams the portion is removed.")
    void setPortion(FunctionContinuation continuation,
                    @LLMParam(description = "The portion's name, e.g. '1 portion' or '1 slice'") String name,
                    @LLMParam(description = "Into how many such portions the whole dish is divided", required = false)
                    Double count,
                    @LLMParam(description = "The portion's weight in grams, for a portion of a fixed weight",
                            required = false) Double grams);

    @LLMFunction(name = "set_recipe_name", description = "Names the recipe.")
    void setRecipeName(FunctionContinuation continuation,
                       @LLMParam(description = "The recipe's name") String name);
}
