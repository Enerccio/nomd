package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import java.util.List;

public interface RecipeIngredientRepository extends ExtendableRepository<RecipeIngredient> {

    /** The ingredients of the recipe, in their order. */
    List<RecipeIngredient> findByRecipe(Food recipe) throws Exception;

    /** The ids of the recipes (not deleted) that use the food. */
    List<Long> findRecipeIdsUsing(Food food) throws Exception;

    /** The ingredients (not deleted) of the user's recipes (not deleted) that are the food. */
    List<RecipeIngredient> findOfUserUsing(User user, Food food) throws Exception;

}
