package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.model.impl.Food;

/**
 * Turns an amount as entered (2 of the portion "1 large", 150 g, 1 tablet) into grams and into the factor the food's
 * values are multiplied by.
 */
public final class Amounts {

    /**
     * @param grams     grams eaten, {@code null} for a supplement (counted in units)
     * @param factor    what the food's values (per 100 g, or per unit) are multiplied by
     * @param unitLabel the portion's name, {@code null} for grams
     */
    public record Resolved(Double grams, double factor, String unitLabel) {
    }

    private Amounts() {
    }

    /**
     * @param amount     how many portions, or grams when {@code portionKey} is {@code null}; units for a supplement
     * @param portionKey the key of one of the food's portions, or {@code null}
     * @throws IllegalArgumentException for an unknown portion, a portion without grams on a per-100-g food, or a
     *                                  negative amount
     */
    public static Resolved resolve(Food food, double amount, String portionKey) {
        if (amount < 0 || Double.isNaN(amount) || Double.isInfinite(amount)) {
            throw new IllegalArgumentException("Not an amount: " + amount);
        }
        Portion portion = null;
        if (portionKey != null) {
            portion = food.getPortion(portionKey);
            if (portion == null) {
                throw new IllegalArgumentException("The food has no portion " + portionKey);
            }
        }
        String label = portion == null ? null : portion.name();
        if (food.isPerUnit()) {
            // a portion of a supplement may still say what one unit weighs; the values stay per unit
            Double grams = portion != null && portion.grams() != null ? amount * portion.grams() : null;
            return new Resolved(grams, amount, label);
        }
        double grams;
        if (portion == null) {
            grams = amount;
        } else if (portion.grams() == null) {
            throw new IllegalArgumentException("The portion " + portion.name() + " has no weight");
        } else {
            grams = amount * portion.grams();
        }
        return new Resolved(grams, grams / 100.0, label);
    }
}
