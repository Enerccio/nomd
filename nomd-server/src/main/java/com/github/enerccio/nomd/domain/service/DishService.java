package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.planner.DishStandIn;
import com.github.enerccio.nomd.domain.planner.PlannedDish;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The dishes the cooking planner proposes: checked, computed against the food at home and the day, and saved once the user
 * confirms them, all of it or nothing.
 */
public interface DishService {

    /** The id a dish keeps of a food: its uuid, or {@code source:sourceId} of a database's food nobody used yet. */
    static String idOf(Food food) {
        return food.getId() != null ? food.getUuid() : food.getSource() + ":" + food.getSourceId();
    }

    /** The food of an id of a dish that the user may see, {@code null} when it is gone. */
    Food food(String id) throws Exception;

    /**
     * Food at home for an ingredient.
     *
     * @param lot {@code null} when it is gone by now
     */
    record StandIn(DishStandIn standIn, Food ingredient, StockService.Lot lot) {
    }

    /**
     * A dish as it is shown before it is confirmed.
     *
     * @param recipe  the user's recipe it is based on, or was saved as; {@code null} for a new one
     * @param rows    the ingredients of the whole recipe
     * @param stock   what so much of it takes, against the food at home that no other plan needs; water is left out
     * @param portion the nutrients of a portion (of the whole recipe when its portions are not known)
     * @param unknown the ingredients whose calories nobody knows
     * @param day     the day it is cooked, never one that is over; {@code null}: some day
     * @param left    the calories left of that day's budget (today's without a day) after a portion, {@code null} without one
     */
    record Card(PlannedDish dish, Food recipe, List<RecipeIngredient> rows, List<StockAdvisorService.Ingredient> stock,
                List<StandIn> standIns, Map<Nutrient, Double> portion, List<Food> unknown, LocalDate day, Double left) {
    }

    /**
     * The dish when it can be shown and confirmed.
     *
     * @throws IllegalArgumentException when it can't, which says why
     */
    PlannedDish check(PlannedDish dish) throws Exception;

    Card card(PlannedDish dish) throws Exception;

    /** The card in a few lines for the model. */
    String text(Card card) throws Exception;

    /** Saves the recipe of the dish: a new one, or a changed copy of the user's. */
    Food save(PlannedDish dish) throws Exception;

    /**
     * Confirms a dish of a conversation: saves its recipe, remembers what stands for what, and plans it. All of it is done,
     * or nothing. One confirmed before stays as it is, and is the answer.
     *
     * @param plan     it is planned; a recipe of the user's own as it is can only be planned
     * @param shopping what it lacks goes on the shopping list
     */
    PlannedDish confirm(String chat, int number, boolean plan, boolean shopping) throws Exception;
}
