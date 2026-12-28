package com.github.enerccio.nomd.domain.importer.off;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The catalog's nutrients as Open Food Facts names them, for a product sent to them: the same names the import reads
 * ({@link OpenFoodFactsReader#GRAMS}), without the {@code _100g}.
 */
public final class OpenFoodFactsValues {

    private static final String PER_100G = "_100g";
    /** Their name of each nutrient they know. */
    private static final Map<Nutrient, String> NAMES = new EnumMap<>(Nutrient.class);

    static {
        NAMES.put(Nutrient.ENERGY, "energy-kcal");
        NAMES.put(Nutrient.ALCOHOL, "alcohol");
        // the first name of a nutrient is the main one, the others are read when it is missing
        OpenFoodFactsReader.GRAMS.forEach((column, nutrient) -> NAMES.putIfAbsent(nutrient,
                column.substring(0, column.length() - PER_100G.length())));
    }

    private OpenFoodFactsValues() {
    }

    /** Whether they have such a value and the amount per 100 g can be: what the import would not leave out. */
    public static boolean sendable(Nutrient nutrient, Double amount) {
        if (amount == null || !NAMES.containsKey(nutrient) || amount.isNaN() || amount < 0) {
            return false;
        }
        return nutrient == Nutrient.ENERGY ? amount <= OpenFoodFactsReader.MAX_KCAL : shown(nutrient, amount) <= 100;
    }

    /** The form fields of the values per 100 g, each with its unit. */
    public static Map<String, String> fields(Map<Nutrient, Double> values) {
        Map<String, String> fields = new LinkedHashMap<>();
        values.forEach((nutrient, amount) -> {
            if (!sendable(nutrient, amount)) {
                throw new IllegalArgumentException("Not a value of a product: " + nutrient.getCode());
            }
            String field = "nutriment_" + NAMES.get(nutrient);
            // vitamins and minerals in mg, also the ones of µg: a unit every system writes the same way
            boolean milligrams = nutrient.getUnit() != NutrientUnit.G && nutrient.getUnit() != NutrientUnit.KCAL;
            double shown = shown(nutrient, amount);
            fields.put(field, plain(milligrams ? shown * 1000 : shown));
            fields.put(field + "_unit", nutrient == Nutrient.ENERGY ? "kcal" : nutrient == Nutrient.ALCOHOL ? "% vol"
                    : milligrams ? "mg" : "g");
        });
        return fields;
    }

    /** The values per 100 g of a product's {@code nutriments}, in the catalog's units. */
    public static Map<Nutrient, Double> read(JsonObject nutriments) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        Double kcal = number(nutriments.get("energy-kcal" + PER_100G));
        Double kj = number(nutriments.get("energy" + PER_100G));
        if (kcal != null || kj != null) {
            values.put(Nutrient.ENERGY, kcal != null ? kcal : kj / NutrientUnits.KJ_PER_KCAL);
        }
        OpenFoodFactsReader.GRAMS.forEach((column, nutrient) -> {
            Double grams = number(nutriments.get(column));
            Double value = grams == null ? null : NutrientUnits.convert(grams, "g", nutrient);
            if (value != null) {
                values.putIfAbsent(nutrient, value);
            }
        });
        Double alcohol = number(nutriments.get("alcohol" + PER_100G));
        if (alcohol != null) {
            values.put(Nutrient.ALCOHOL, alcohol * OpenFoodFactsReader.ETHANOL_DENSITY);
        }
        return values;
    }

    /** kcal, % vol of alcohol, grams of the rest. */
    private static double shown(Nutrient nutrient, double amount) {
        if (nutrient == Nutrient.ALCOHOL) {
            return amount / OpenFoodFactsReader.ETHANOL_DENSITY;
        }
        return switch (nutrient.getUnit()) {
            case KCAL, G -> amount;
            case MG -> amount / 1e3;
            case UG -> amount / 1e6;
            case IU -> amount / NutrientUnits.VITAMIN_D_IU_PER_UG / 1e6;
        };
    }

    /** Four significant digits: more than a label prints, without the noise of the conversions. */
    private static String plain(double value) {
        return new BigDecimal(value).round(new MathContext(4)).stripTrailingZeros().toPlainString();
    }

    private static Double number(JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        try {
            double number = value.getAsDouble();
            return Double.isFinite(number) ? number : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
