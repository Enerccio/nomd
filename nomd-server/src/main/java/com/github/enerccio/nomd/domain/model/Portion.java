package com.github.enerccio.nomd.domain.model;

/**
 * A named amount of a food: "1 large" = 50 g, "1 piece" = the package weight, "1 cup, cooked" = 158 g. A food keeps
 * its portions as a list ({@code Food.getPortions()}); diary entries and the food's default unit refer to one by its
 * {@code key}, which stays when the name is edited.
 *
 * @param key   stable id of the portion within its food
 * @param name  what the user sees ("1 large", "1 tablet")
 * @param grams    the weight of one portion; for a supplement, {@code null} (its values are per unit already). A
 *                 recipe's portion by count has the weight its count gives (the final weight over the count)
 * @param servings a recipe's portion by count: how many such portions the whole dish is ("a large cup" of a soup that
 *                 makes 6), its weight following the final weight; {@code null} for a portion of a fixed weight
 */
public record Portion(String key, String name, Double grams, Double servings) {

    /** A portion of a fixed weight. */
    public Portion(String key, String name, Double grams) {
        this(key, name, grams, null);
    }

    /** Whether the portion is a share of a recipe (by count), its weight following the recipe's. */
    public boolean isByCount() {
        return servings != null && servings > 0;
    }

    /** The portion with the weight its count gives for the recipe's final weight; itself for a fixed weight. */
    public Portion forFinalWeight(Double finalWeight) {
        if (!isByCount()) {
            return this;
        }
        return new Portion(key, name, finalWeight != null && finalWeight > 0 ? finalWeight / servings : null, servings);
    }
}
