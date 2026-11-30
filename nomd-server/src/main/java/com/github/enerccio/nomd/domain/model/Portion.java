package com.github.enerccio.nomd.domain.model;

/**
 * A named amount of a food: "1 large" = 50 g, "1 piece" = the package weight, "1 cup, cooked" = 158 g. A food keeps
 * its portions as a list ({@code Food.getPortions()}); diary entries and the food's default unit refer to one by its
 * {@code key}, which stays when the name is edited.
 *
 * @param key   stable id of the portion within its food
 * @param name  what the user sees ("1 large", "1 tablet")
 * @param grams the weight of one portion; for a supplement, {@code null} (its values are per unit already)
 */
public record Portion(String key, String name, Double grams) {

}
