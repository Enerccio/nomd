package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;

import java.util.Map;

/**
 * nomd's carbohydrates are the total, fiber included (as USDA and Cronometer; the importers of the European databases
 * add the fiber). A European label prints the available ones, without fiber: they are stored as the total, the
 * available carbohydrates plus the fiber. When the label has no fiber, they are stored as printed and the food is marked
 * ({@code Food.carbsWithoutFiber}) until the fiber becomes known (typed, or estimated by the language model).
 */
public final class Carbs {

    private Carbs() {
    }

    /**
     * The available carbohydrates (without fiber), as a European label shows them: the carbohydrates minus the fiber,
     * the carbohydrates themselves when the fiber is unknown (a marked food's are without it already).
     *
     * @param values per 100 g
     * @return {@code null} when the carbohydrates are unknown
     */
    public static Double available(Map<Nutrient, Double> values) {
        Double carbs = values.get(Nutrient.CARBS);
        if (carbs == null) {
            return null;
        }
        Double fiber = values.get(Nutrient.FIBER);
        return fiber == null ? carbs : Math.max(0, carbs - fiber);
    }

    /**
     * Stores a European label's carbohydrates (without fiber) as the total: plus the fiber when the values have it.
     *
     * @param values    per 100 g, changed
     * @param available the label's carbohydrates per 100 g, {@code null} to remove them
     * @return whether the stored carbohydrates are without fiber (the fiber is unknown)
     */
    public static boolean storeAvailable(Map<Nutrient, Double> values, Double available) {
        if (available == null) {
            values.remove(Nutrient.CARBS);
            return false;
        }
        Double fiber = values.get(Nutrient.FIBER);
        values.put(Nutrient.CARBS, available + (fiber == null ? 0 : fiber));
        return fiber == null;
    }

    /**
     * The values' fiber may have become known: carbohydrates without fiber get it.
     *
     * @param values       per 100 g, changed
     * @param withoutFiber whether the carbohydrates are without fiber
     * @return whether they still are (the fiber is still unknown)
     */
    public static boolean fiberKnown(Map<Nutrient, Double> values, boolean withoutFiber) {
        if (!withoutFiber || !values.containsKey(Nutrient.CARBS)) {
            return false;
        }
        Double fiber = values.get(Nutrient.FIBER);
        if (fiber == null) {
            return true;
        }
        values.put(Nutrient.CARBS, values.get(Nutrient.CARBS) + fiber);
        return false;
    }
}
