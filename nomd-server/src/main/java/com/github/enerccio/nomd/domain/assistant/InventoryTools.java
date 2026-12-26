package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** What the model can look up of the food the user has at home. Answers are text, a line for each item. */
public interface InventoryTools {

    @LLMFunction(name = "inventory", description = "The food the user has at home: each item with its number (#12), its "
            + "food id, what is left (packages of a size, grams or pieces), the place or that it waits to be put away, and "
            + "its date; then the cooked recipes stored. What is past its use by is listed apart as spoiled: never suggest "
            + "it. Says so when the inventory is empty or not used. Look here before you say what the user could eat, "
            + "cook or should buy. Food that is planned for something says so. The amounts are roughly right and need not be exact.")
    void inventory(FunctionContinuation continuation,
                   @LLMParam(description = "all (default), expiring (ends within days, or past it), waiting (to be put "
                           + "away), leftovers (cooked recipes stored) or used_up (what the user had and has no more)",
                           required = false) String part,
                   @LLMParam(description = "Only this place: its name, or fridge, freezer, room", required = false)
                   String place,
                   @LLMParam(description = "Only food with these words in its name, brand, category or note",
                           required = false) String words);

    @LLMFunction(name = "shopping_list", description = "What the user wants to buy, with how much and the planned recipes it is "
            + "for; what is in the basket already; the recipes planned to cook, by day, with what each takes of the food at "
            + "home and what is not there; and what ran out but is not on the list. What planned recipes lack is on the list by "
            + "itself.")
    void shoppingList(FunctionContinuation continuation);

    @LLMFunction(name = "cookable_recipes", description = "The user's own recipes against the food at home, the best match "
            + "first: how many of the ingredients there are, and which are there only partly or missing, with their food "
            + "ids. Only the same food matches, and what the user said stands for it: something alike at home (another cut, another brand) is yours to notice "
            + "with `inventory`, and to call a guess.")
    void cookableRecipes(FunctionContinuation continuation,
                         @LLMParam(description = "How many recipes (default 10, at most 40)", required = false)
                         Integer limit);
}
