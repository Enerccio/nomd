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
            // the values are per unit: a portion is so many units (one when it has no count), its grams follow the
            // weight of one unit, else the portion's own weight
            double units = amount * (portion == null ? 1 : portion.unitCount());
            Double unitGrams = food.getUnitGrams();
            Double grams;
            if (portion != null && !portion.isOfUnits()) {
                grams = portion.grams() != null ? amount * portion.grams() : null;
            } else {
                grams = unitGrams != null && unitGrams > 0 ? units * unitGrams : null;
            }
            return new Resolved(grams, units, label);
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
