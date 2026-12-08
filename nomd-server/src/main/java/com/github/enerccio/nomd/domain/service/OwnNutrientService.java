package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.repository.OwnNutrientRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The nutrients a user tracks for themselves ({@link OwnNutrient}): made, changed and removed in the settings, their
 * values on the user's own foods, and the day's sums of them.
 */
public interface OwnNutrientService extends ExtendableService<OwnNutrient, OwnNutrientRepository> {

    /** The user's own nutrients, in the order made. */
    List<OwnNutrient> findOwn() throws Exception;

    /** The user's own nutrient of the code, {@code null} when they have none. */
    OwnNutrient findByCode(String code) throws Exception;

    /**
     * Makes (no code yet: it gets one) or changes the user's own nutrient.
     *
     * @throws IllegalArgumentException without a name, or with a unit other than g, mg, µg or IU
     */
    OwnNutrient saveOwn(OwnNutrient nutrient) throws Exception;

    /** Removes it (to the trash); the values stay on the foods and count again when it is restored. */
    void remove(OwnNutrient nutrient) throws Exception;

    /** The food's values of the user's own nutrients (code to amount per 100 g, per unit for a supplement). */
    Map<String, Double> values(Food food) throws Exception;

    /**
     * Sets the values of the user's own nutrients on their own food: those given replace all of them ({@code null} or
     * missing: none). Codes not of the user's own nutrients are ignored.
     */
    void setValues(Food food, Map<String, Double> values) throws Exception;

    /** The sums of the user's own nutrients they ate on the days from and to (both included): code to amount. */
    Map<String, Double> totals(LocalDate from, LocalDate to) throws Exception;
}
