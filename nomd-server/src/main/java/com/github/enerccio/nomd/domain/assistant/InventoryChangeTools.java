package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * What the model can change in the inventory. In nomd's own chats every change is a proposal that the user confirms; an
 * agent on the MCP endpoint makes it at once. The answer says which it was.
 */
public interface InventoryChangeTools {

    @LLMFunction(name = "inventory_add", description = "Adds food the user says they have or bought to the inventory. Only "
            + "what the user said: never food you suppose. The answer says whether it is done, or proposed to the user to "
            + "confirm.")
    void inventoryAdd(FunctionContinuation continuation,
                      @LLMParam(description = "The food's id from search_foods or food", required = false) String food,
                      @LLMParam(description = "What it is, only when search_foods finds no food for it",
                              required = false) String name,
                      @LLMParam(description = "How many of the unit (default 1)", required = false) Double amount,
                      @LLMParam(description = "package, piece, gram, or staple (salt, oil, flour: kept without an amount); "
                              + "left out: as the user kept this food before, else package", required = false) String unit,
                      @LLMParam(description = "Grams of ONE package or piece, when known", required = false)
                      Double packageGrams,
                      @LLMParam(description = "The user's place for it (a name inventory shows, or fridge, freezer, room); "
                              + "left out: it waits to be put away", required = false) String place,
                      @LLMParam(description = "Its date, YYYY-MM-DD, only when the user says it", required = false)
                      String until,
                      @LLMParam(description = "What the date is: use_by, best_before, or estimated", required = false)
                      String dateKind);

    @LLMFunction(name = "inventory_take", description = "Takes food off the inventory that is gone without being logged: "
            + "thrown away, eaten without logging it (also when one item is finished while other items of the food are "
            + "left), or ran out (there is none of that food anywhere at home any more: every item of it is emptied). Food that is "
            + "logged in the diary is taken off by itself: do not take it again. The answer says whether it is done, or "
            + "proposed to the user to confirm.")
    void inventoryTake(FunctionContinuation continuation,
                       @LLMParam(description = "The item's number from inventory, e.g. #12") String item,
                       @LLMParam(description = "thrown_away, ran_out or eaten") String reason,
                       @LLMParam(description = "How much, in what the item counts (packages, 0.5 is half of one; pieces; or "
                               + "grams); left out: all of it", required = false) Double amount);

    @LLMFunction(name = "recipe_cooked", description = "The user cooked one of their own recipes: takes its ingredients off the "
            + "inventory (the opened package first, then what ends soonest), as far as they are there; what is missing never "
            + "stands in the way. Only when the user says they cooked it; do not take the ingredients with inventory_take too. "
            + "What is eaten of the recipe is logged in the diary as before and takes nothing more. The answer says what it "
            + "takes and what was not there, and whether it is done, or proposed to the user to confirm.")
    void recipeCooked(FunctionContinuation continuation,
                      @LLMParam(description = "The recipe's food id") String recipe,
                      @LLMParam(description = "How much was cooked: of the whole recipe (default 1; 0.5 is half of it, 2 twice), or "
                              + "how many of the portion", required = false) Double amount,
                      @LLMParam(description = "One of the recipe's portions, by its name as food lists them; left out: the "
                              + "whole recipe", required = false) String portion,
                      @LLMParam(description = "true when some of it is kept for later: it is stored with the user's cooked "
                              + "recipes", required = false) Boolean store);

    @LLMFunction(name = "shopping_add", description = "Puts something on the user's shopping list. Only what the user asks "
            + "for; what a planned recipe lacks is on the list by itself (plan_recipe): do not add it too. One call for each "
            + "thing. The answer says whether it is done, or proposed to the user to confirm.")
    void shoppingAdd(FunctionContinuation continuation,
                     @LLMParam(description = "The food's id from search_foods, food or inventory", required = false) String food,
                     @LLMParam(description = "What it is in the user's words, when no food fits or it is nothing to eat",
                             required = false) String name,
                     @LLMParam(description = "How many of the unit; left out: no amount", required = false) Double amount,
                     @LLMParam(description = "package (default), piece or gram", required = false) String unit,
                     @LLMParam(description = "Grams of ONE package, only when the user says it", required = false)
                     Double packageGrams);

    @LLMFunction(name = "plan_recipe", description = "Plans one of the user's own recipes to be cooked: it reserves the food "
            + "at home it needs, and what is missing goes on the shopping list. It is not logged and counts no calories: food "
            + "planned to be eaten is logged as planned instead. Only when the user says they want to cook it. The answer says "
            + "what it takes and what is not there, and whether it is done, or proposed to the user to confirm.")
    void planRecipe(FunctionContinuation continuation,
                    @LLMParam(description = "The recipe's food id") String recipe,
                    @LLMParam(description = "The day, YYYY-MM-DD; left out: some day", required = false) String day,
                    @LLMParam(description = "How much: of the whole recipe (default 1; 0.5 is half of it, 2 twice), or how many "
                            + "of the portion", required = false) Double amount,
                    @LLMParam(description = "One of the recipe's portions, by its name as food lists them; left out: the "
                            + "whole recipe", required = false) String portion,
                    @LLMParam(description = "false when what is missing should not go on the shopping list", required = false)
                    Boolean shopping);

    @LLMFunction(name = "inventory_move", description = "Puts food of the inventory into another place, or puts away what "
            + "waits for it. The answer says whether it is done, or proposed to the user to confirm.")
    void inventoryMove(FunctionContinuation continuation,
                       @LLMParam(description = "The item's number from inventory, e.g. #12") String item,
                       @LLMParam(description = "The user's place it goes to (its name, or fridge, freezer, room)")
                       String place,
                       @LLMParam(description = "How much, in what the item counts; left out: all of it",
                               required = false) Double amount,
                       @LLMParam(description = "true when it is frozen now (into a freezer): its date no longer counts",
                               required = false) Boolean frozen,
                       @LLMParam(description = "Its date, YYYY-MM-DD, only when the user says it; left out: it keeps "
                               + "the one it has", required = false) String until,
                       @LLMParam(description = "What the date is: use_by, best_before, or estimated", required = false)
                       String dateKind);
}
