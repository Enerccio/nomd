package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.FoodDescription;

import java.util.List;

public interface FoodDescriptionRepository extends ExtendableRepository<FoodDescription> {

    /** The user's description of the food with the uuid, {@code null} when there is none. */
    FoodDescription findByFood(User user, String foodUuid) throws Exception;

    /** All of the user's descriptions. */
    List<FoodDescription> findAllOf(User user) throws Exception;
}
