package com.github.enerccio.nomd.domain.planner;

/**
 * An ingredient of a dish.
 *
 * @param food      the food: its uuid, or {@code source:sourceId} of a database's food nobody used yet; {@code null}: no
 *                  database has it, confirming the dish makes a food of the name without values
 * @param name      the name of an ingredient without a food
 * @param amount    grams, or a number of the portion
 * @param portion   the key of the food's portion, {@code null} for grams
 * @param insteadOf what the recipe has, when this is a replacement; {@code null} when it is not
 * @param effect    what the replacement changes
 */
public record DishLine(String food, String name, Double amount, String portion, String insteadOf, String effect) {
}
