package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.RecipeIngredientRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class JpaRecipeIngredientRepository extends JpaExtendableRepository<RecipeIngredient> implements RecipeIngredientRepository {

    @Override
    protected Class<RecipeIngredient> getEntityClass() {
        return RecipeIngredient.class;
    }

    @Override
    public List<RecipeIngredient> findByRecipe(Food recipe) throws Exception {
        if (recipe == null || recipe.getId() == null) {
            return List.of();
        }
        List<RecipeIngredient> list = hydrateAll(entityManager.createQuery("SELECT e FROM RecipeIngredient e"
                        + " WHERE e.deleted = false AND e.recipe.id = :recipe ORDER BY e.id", RecipeIngredient.class)
                .setParameter("recipe", recipe.getId())
                .getResultList());
        List<RecipeIngredient> sorted = new ArrayList<>(list);
        sorted.sort(Comparator.comparingInt(RecipeIngredient::getPosition));
        return sorted;
    }

    @Override
    public List<Long> findRecipeIdsUsing(Food food) throws Exception {
        return entityManager.createQuery("SELECT DISTINCT e.recipe.id FROM RecipeIngredient e WHERE e.deleted = false"
                        + " AND e.recipe.deleted = false AND e.food.id = :food", Long.class)
                .setParameter("food", food.getId())
                .getResultList();
    }

    @Override
    public List<RecipeIngredient> findOfUserUsing(User user, Food food) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM RecipeIngredient e WHERE e.deleted = false"
                        + " AND e.recipe.deleted = false AND e.recipe.owner.id = :owner AND e.food.id = :food ORDER BY e.id",
                        RecipeIngredient.class)
                .setParameter("owner", user.getId())
                .setParameter("food", food.getId())
                .getResultList());
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<RecipeIngredient> hydrateAll(List<RecipeIngredient> rows) throws Exception {
        for (RecipeIngredient row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
