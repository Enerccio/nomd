package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface FoodNutrientRepository extends ExtendableRepository<FoodNutrient> {

    /** The values of the food (deleted or not), in no particular order. */
    List<FoodNutrient> findByFood(Food food) throws Exception;

    /**
     * Writes the rows (new ones, or read in this transaction) at once and forgets them: a change of a food that hundreds of
     * recipes use writes thousands, and each {@code save} checks everything the transaction has loaded.
     */
    void saveAll(Collection<FoodNutrient> rows) throws Exception;

    /** The amounts of the food by the nutrients' codes, read without loading the rows. */
    Map<String, Double> findAmounts(Food food) throws Exception;

}
