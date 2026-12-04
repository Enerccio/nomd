package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.Nutrient;

import java.util.List;

/**
 * When the diary warns about a day's amount of a macronutrient: below {@code below} or above {@code above} grams
 * (either may be missing). Kept in the user's settings.
 *
 * @param nutrient the nutrient's code ({@link Nutrient#getCode()})
 */
public record NutrientWarning(String nutrient, Double below, Double above) {

    /** The macronutrients the diary draws a bar of, in this order, each with its warnings. */
    public static final List<Nutrient> MACROS = List.of(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.FIBER);

    /** The warning of the nutrient in the list, else none set. */
    public static NutrientWarning of(List<NutrientWarning> warnings, Nutrient nutrient) {
        for (NutrientWarning warning : warnings) {
            if (nutrient.getCode().equals(warning.nutrient())) {
                return warning;
            }
        }
        return new NutrientWarning(nutrient.getCode(), null, null);
    }

    /** Whether the amount is outside the limits set. */
    public boolean warns(double amount) {
        return below != null && amount < below || above != null && amount > above;
    }
}
