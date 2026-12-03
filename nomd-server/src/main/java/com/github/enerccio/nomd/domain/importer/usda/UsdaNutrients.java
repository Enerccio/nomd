package com.github.enerccio.nomd.domain.importer.usda;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * FoodData Central's nutrients and nomd's catalog. A value is matched by its nutrient number to
 * {@link Nutrient#getUsdaNumber()} and converted to the catalog's unit. Where a food lacks the number the catalog uses,
 * the same quantity under another number stands in for it (see {@link #FALLBACKS}); nothing is computed from other
 * nutrients, and a nutrient the food does not report stays unknown.
 */
public final class UsdaNutrients {

    private static final Pattern INTEGER = Pattern.compile("^\\d+$");

    /**
     * The same quantity under another number, taken only when the food has no value under the catalog's own number,
     * in this order.
     */
    static final List<Fallback> FALLBACKS = List.of(
            // Foundation Foods carry metabolizable energy by Atwater factors instead of 208 since October 2020
            new Fallback(Nutrient.ENERGY, "958"),     // Energy (Atwater Specific Factors), kcal
            new Fallback(Nutrient.ENERGY, "957"),     // Energy (Atwater General Factors), kcal
            new Fallback(Nutrient.ENERGY, "268"),     // Energy, kJ
            new Fallback(Nutrient.CARBS, "205.2"),    // Carbohydrate, by summation
            new Fallback(Nutrient.SUGARS, "269.3"),   // Sugars, Total
            new Fallback(Nutrient.FAT, "298"),        // Total fat (NLEA)
            new Fallback(Nutrient.VITAMIN_D, "328"),  // Vitamin D (D2 + D3), µg
            // Foundation Foods give the cis isomers where SR Legacy gave the named fatty acids; in foods all-cis 20:5 and
            // 22:6 are EPA and DHA, cis 18:2 is LA; cis 18:3 also holds the little GLA (as 619 does)
            new Fallback(Nutrient.EPA, "837"),        // PUFA 20:5 c
            new Fallback(Nutrient.DHA, "839"),        // PUFA 22:6 c
            new Fallback(Nutrient.LA, "831"),         // PUFA 18:2 c
            new Fallback(Nutrient.ALA, "833"),        // PUFA 18:3 c
            new Fallback(Nutrient.ALA, "619"),        // 18:3 undifferentiated: SR Legacy's ALA where 851 is missing
            new Fallback(Nutrient.LA, "618"),         // 18:2 undifferentiated: SR Legacy's LA where 675 is missing
            // Foundation Foods report cysteine, SR Legacy cystine (two cysteines): the same grams within 1 %
            new Fallback(Nutrient.CYSTINE, "526"));

    /** Nutrient ids whose rows may come without a number, to their numbers. */
    private static final Map<Long, String> NUMBERS_OF_IDS = Map.of(
            1008L, "208",
            1062L, "268",
            2047L, "957",
            2048L, "958");

    record Fallback(Nutrient nutrient, String number) {
    }

    /**
     * The values of a food in the catalog's units.
     *
     * @param values   per 100 g
     * @param unmapped the nutrients the catalog has no place for, as "number name"
     * @param problems values left out for another reason (a unit that does not convert)
     */
    public record Values(Map<Nutrient, Double> values, Set<String> unmapped, List<String> problems) {
    }

    private UsdaNutrients() {
    }

    private record Row(String number, String name, String unit, double amount) {
    }

    public static Values map(List<UsdaFood.FoodNutrient> nutrients) {
        Map<String, Row> rows = new LinkedHashMap<>();
        if (nutrients != null) {
            for (UsdaFood.FoodNutrient value : nutrients) {
                if (value == null || value.nutrient() == null || value.amount() == null || value.amount() < 0
                        || value.amount().isNaN() || value.amount().isInfinite()) {
                    continue;
                }
                String number = number(value.nutrient());
                if (number != null) {
                    rows.putIfAbsent(number, new Row(number, value.nutrient().name(), value.nutrient().unitName(), value.amount()));
                }
            }
        }

        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        Set<String> unmapped = new LinkedHashSet<>();
        List<String> problems = new ArrayList<>();
        Set<String> fallbackNumbers = new LinkedHashSet<>();
        for (Fallback fallback : FALLBACKS) {
            fallbackNumbers.add(fallback.number());
        }
        for (Row row : rows.values()) {
            Nutrient nutrient = INTEGER.matcher(row.number()).matches() ? Nutrient.ofUsdaNumber(Integer.parseInt(row.number())) : null;
            if (nutrient == null) {
                if (!fallbackNumbers.contains(row.number())) {
                    unmapped.add(row.number() + " " + (row.name() == null ? "?" : row.name()));
                }
                continue;
            }
            put(values, problems, nutrient, row);
        }
        for (Fallback fallback : FALLBACKS) {
            Row row = rows.get(fallback.number());
            if (row != null && !values.containsKey(fallback.nutrient())) {
                put(values, problems, fallback.nutrient(), row);
            }
        }
        return new Values(values, unmapped, problems);
    }

    private static void put(Map<Nutrient, Double> values, List<String> problems, Nutrient nutrient, Row row) {
        Double converted = convert(row.amount(), row.unit(), nutrient);
        if (converted == null) {
            problems.add(row.number() + " " + row.name() + ": unit \"" + row.unit() + "\" is not " + nutrient.getUnit().getSymbol());
        } else {
            values.put(nutrient, converted);
        }
    }

    /** The row's nutrient number, from its id when the number is missing; {@code null} when neither is known. */
    static String number(UsdaFood.Nutrient nutrient) {
        String number = nutrient.number() == null ? null : nutrient.number().trim();
        if (number != null && number.endsWith(".0")) {
            number = number.substring(0, number.length() - 2);
        }
        if (number != null && !number.isEmpty()) {
            return number;
        }
        return nutrient.id() == null ? null : NUMBERS_OF_IDS.get(nutrient.id());
    }

    /** The amount in the nutrient's unit, {@code null} when the units do not convert. */
    static Double convert(double amount, String unitName, Nutrient nutrient) {
        return NutrientUnits.convert(amount, unitName, nutrient);
    }
}
