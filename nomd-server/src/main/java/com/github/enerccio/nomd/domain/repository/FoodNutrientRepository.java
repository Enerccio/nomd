package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import java.util.List;

public interface FoodNutrientRepository extends ExtendableRepository<FoodNutrient> {

    /** The values of the food (deleted or not), in no particular order. */
    List<FoodNutrient> findByFood(Food food) throws Exception;

}
