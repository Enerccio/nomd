package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import com.github.enerccio.nomd.domain.repository.FoodNutrientRepository;
import java.util.List;

public class JpaFoodNutrientRepository extends JpaExtendableRepository<FoodNutrient> implements FoodNutrientRepository {

    @Override
    protected Class<FoodNutrient> getEntityClass() {
        return FoodNutrient.class;
    }

    @Override
    public List<FoodNutrient> findByFood(Food food) throws Exception {
        if (food == null || food.getId() == null) {
            return List.of();
        }
        return hydrateAll(entityManager.createQuery("SELECT e FROM FoodNutrient e WHERE e.deleted = false"
                        + " AND e.food.id = :food ORDER BY e.id", FoodNutrient.class)
                .setParameter("food", food.getId())
                .getResultList());
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<FoodNutrient> hydrateAll(List<FoodNutrient> rows) throws Exception {
        for (FoodNutrient row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
