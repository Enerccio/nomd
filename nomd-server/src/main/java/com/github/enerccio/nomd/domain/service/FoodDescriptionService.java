package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodDescription;
import com.github.enerccio.nomd.domain.repository.FoodDescriptionRepository;

import java.util.Map;

/**
 * The user's own descriptions of foods for the language model ({@link FoodDescription}): of any food they see, their
 * own or a shared one. The model is given a food's description with its name wherever the food appears (the day, the
 * lookups, the estimates), and goes by it rather than by the name.
 */
public interface FoodDescriptionService extends ExtendableService<FoodDescription, FoodDescriptionRepository> {

    /** The longest description kept, in characters. */
    int MAX_LENGTH = 500;

    /** The user's description of the food, {@code null} when there is none (or the food is not saved). */
    String describe(Food food) throws Exception;

    /** All of the user's descriptions by the food's uuid. */
    Map<String, String> all() throws Exception;

    /**
     * Sets the user's description of the food (stripped, at most {@link #MAX_LENGTH} characters); blank removes it.
     * The food must be one the user sees.
     */
    void setDescription(Food food, String text) throws Exception;
}
