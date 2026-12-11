package com.github.enerccio.nomd.domain.model;

/**
 * A named amount of a food: "1 large" = 50 g, "1 piece" = the package weight, "1 cup, cooked" = 158 g. A food keeps
 * its portions as a list ({@code Food.getPortions()}); diary entries and the food's default unit refer to one by its
 * {@code key}, which stays when the name is edited.
 *
 * @param key   stable id of the portion within its food
 * @param name  what the user sees ("1 large", "1 tablet")
 * @param grams    the weight of one portion, {@code null} when unknown. A recipe's portion by count has the weight its
 *                 count gives (the final weight over the count); a supplement's portion of units the weight they give
 *                 (the units times the weight of one)
 * @param servings a recipe's portion by count: how many such portions the whole dish is ("a large cup" of a soup that
 *                 makes 6), its weight following the final weight; {@code null} for a portion of a fixed weight
 * @param units    a supplement's portion: how many units it is ("1 serving" of 2 capsules, "1 package" of 240);
 *                 {@code null} for one unit (a supplement's portion without units is one unit of the portion's weight)
 */
public record Portion(String key, String name, Double grams, Double servings, Double units) {

    /** A portion of a fixed weight. */
    public Portion(String key, String name, Double grams) {
        this(key, name, grams, null, null);
    }

    /** A portion of a fixed weight or a recipe's by count. */
    public Portion(String key, String name, Double grams, Double servings) {
        this(key, name, grams, servings, null);
    }

    /** A supplement's portion of so many units, weighing them when the weight of one is known. */
    public static Portion ofUnits(String key, String name, double units, Double unitGrams) {
        return new Portion(key, name, unitGrams != null && unitGrams > 0 ? units * unitGrams : null, null, units);
    }

    /** How many units of a supplement the portion is: its units, else one. */
    public double unitCount() {
        return units != null && units > 0 ? units : 1;
    }

    /** Whether the portion is a supplement's count of units. */
    public boolean isOfUnits() {
        return units != null && units > 0;
    }

    /** The portion renamed, the rest kept. */
    public Portion withName(String newName) {
        return new Portion(key, newName, grams, servings, units);
    }

    /** A supplement's portion of units with the weight they give for the weight of one; itself otherwise. */
    public Portion forUnitGrams(Double unitGrams) {
        if (!isOfUnits()) {
            return this;
        }
        return new Portion(key, name, unitGrams != null && unitGrams > 0 ? units * unitGrams : null, null, units);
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
