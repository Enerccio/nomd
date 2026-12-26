package com.github.enerccio.nomd.domain.planner;

/**
 * Food at home that the model takes for an ingredient of the dish.
 *
 * @param food     the ingredient, as in {@link DishLine#food()}
 * @param item     the uuid of the lot at home
 * @param accepted the user lets it stand: it is remembered when the dish is confirmed
 */
public record DishStandIn(String food, String item, boolean accepted) {
}
