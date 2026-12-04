package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Hints that a food's values do not make nutritional sense: the energy far from what its macronutrients give, more
 * than 100 g of nutrients in 100 g, a part bigger than its whole. Only hints: labels round, and some foods are odd.
 */
public final class NutritionCheck {

    /** What is wrong. */
    public enum Kind {
        /** The energy is well below what the macronutrients give: args the energy, the low and high estimate. */
        ENERGY_LOW,
        /** The energy is well above it: the same args. */
        ENERGY_HIGH,
        /** The macronutrients weigh more than 100 g in 100 g: the grams. */
        OVER_WEIGHT,
        /** The parts are more than their whole: their sum and the whole's amount. */
        PART_OVER_WHOLE
    }

    /**
     * @param kind      what is wrong
     * @param amounts   the numbers of the hint (kcal or grams)
     * @param nutrients for a {@link Kind#PART_OVER_WHOLE}: the whole, then its parts
     */
    public record Hint(Kind kind, List<Double> amounts, List<Nutrient> nutrients) {
    }

    /** How far the energy may be from the estimate, relatively and absolutely (kcal per 100 g). */
    static final double ENERGY_TOLERANCE = 0.15;
    static final double ENERGY_SLACK = 5;

    private NutritionCheck() {
    }

    /**
     * @param values  per 100 g (per unit when {@code perUnit})
     * @param perUnit a supplement: the weight is not checked
     */
    public static List<Hint> check(Map<Nutrient, Double> values, boolean perUnit) {
        List<Hint> hints = new ArrayList<>();
        Double energy = values.get(Nutrient.ENERGY);
        double protein = value(values, Nutrient.PROTEIN);
        double fat = value(values, Nutrient.FAT);
        double carbs = value(values, Nutrient.CARBS);
        double alcohol = value(values, Nutrient.ALCOHOL);
        double fiber = value(values, Nutrient.FIBER);
        double polyols = value(values, Nutrient.SUGAR_ALCOHOL);
        boolean anyMacro = values.containsKey(Nutrient.PROTEIN) || values.containsKey(Nutrient.FAT)
                || values.containsKey(Nutrient.CARBS) || values.containsKey(Nutrient.ALCOHOL);
        if (energy != null && anyMacro) {
            // carbohydrates with fibre (USA) or without it (Europe, fibre then 2 kcal/g); polyols give 2.4, not 4
            double base = 4 * protein + 9 * fat + 7 * alcohol;
            double low = base + 4 * Math.max(0, carbs - fiber) - 1.6 * polyols;
            double high = base + 4 * carbs + 2 * fiber;
            if (energy < low * (1 - ENERGY_TOLERANCE) - ENERGY_SLACK) {
                hints.add(new Hint(Kind.ENERGY_LOW, List.of(energy, Math.max(0, low), high), List.of()));
            } else if (energy > high * (1 + ENERGY_TOLERANCE) + ENERGY_SLACK) {
                hints.add(new Hint(Kind.ENERGY_HIGH, List.of(energy, Math.max(0, low), high), List.of()));
            }
        }
        if (!perUnit) {
            // fibre may or may not be in the carbohydrates: not counted
            double weight = protein + fat + carbs + alcohol;
            if (weight > 101) {
                hints.add(new Hint(Kind.OVER_WEIGHT, List.of(weight), List.of()));
            }
        }
        partOverWhole(hints, values, Nutrient.FAT, Nutrient.SATURATED, Nutrient.MONOUNSATURATED,
                Nutrient.POLYUNSATURATED, Nutrient.TRANS);
        partOverWhole(hints, values, Nutrient.CARBS, Nutrient.SUGARS);
        partOverWhole(hints, values, Nutrient.CARBS, Nutrient.STARCH);
        partOverWhole(hints, values, Nutrient.SUGARS, Nutrient.ADDED_SUGARS);
        return hints;
    }

    private static void partOverWhole(List<Hint> hints, Map<Nutrient, Double> values, Nutrient whole, Nutrient... parts) {
        Double total = values.get(whole);
        if (total == null) {
            return;
        }
        double sum = 0;
        for (Nutrient part : parts) {
            sum += value(values, part);
        }
        if (sum > total * 1.02 + 0.1) {
            List<Nutrient> nutrients = new ArrayList<>();
            nutrients.add(whole);
            nutrients.addAll(List.of(parts));
            hints.add(new Hint(Kind.PART_OVER_WHOLE, List.of(sum, total), nutrients));
        }
    }

    private static double value(Map<Nutrient, Double> values, Nutrient nutrient) {
        Double v = values.get(nutrient);
        return v == null ? 0 : v;
    }
}
