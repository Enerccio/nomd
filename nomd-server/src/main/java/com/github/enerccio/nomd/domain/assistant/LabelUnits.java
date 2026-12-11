package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.nomd.domain.collections.InputUnit;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;

import java.util.Locale;

/**
 * Turns a value read from a label, in the unit the label prints, into the unit nomd stores the nutrient in, so that
 * the language model only copies what it sees and never converts: µg, mg and g into one another, international units
 * where they convert (vitamin A as retinol, vitamin D; vitamin E as natural or synthetic), kJ and kcal.
 */
public final class LabelUnits {

    /** kJ in one kcal. */
    public static final double KJ_PER_KCAL = 4.184;

    private LabelUnits() {
    }

    /**
     * The value in the stored unit.
     *
     * @param code   the nutrient's code (for its international units)
     * @param stored the unit the nutrient is stored in
     * @param value  the number as printed
     * @param unit   the unit as printed; {@code null} or blank means the stored one
     * @throws IllegalArgumentException for a unit the nutrient cannot be given in, saying which it can
     */
    public static double toStored(String code, NutrientUnit stored, double value, String unit) {
        String key = key(unit);
        if (key == null) {
            return value;
        }
        if (stored == NutrientUnit.KCAL) {
            return switch (key) {
                case "kcal" -> value;
                case "kj" -> value / KJ_PER_KCAL;
                default -> throw refused(code, unit, "kcal or kJ");
            };
        }
        if (key.equals("iu") && hasTwoInternationalUnits(code)) {
            throw new IllegalArgumentException(code + " in IU: say which, 'IU natural' (d-alpha-tocopherol) or "
                    + "'IU synthetic' (dl-alpha-tocopherol), as the label's form of the vitamin shows; when it does not "
                    + "say, 'IU synthetic'");
        }
        StringBuilder allowed = new StringBuilder();
        for (InputUnit input : InputUnit.of(code, stored)) {
            if (input.key().equals(key)) {
                return input.toStored(value);
            }
            if (!allowed.isEmpty()) {
                allowed.append(", ");
            }
            allowed.append(input.symbol());
        }
        throw refused(code, unit, allowed.toString());
    }

    /** A value of energy in kJ from a number printed in {@code unit} (kJ when none is given). */
    public static double kilojoules(double value, String unit) {
        String key = key(unit);
        if (key == null || key.equals("kj")) {
            return value;
        }
        if (key.equals("kcal")) {
            return value * KJ_PER_KCAL;
        }
        throw refused("energy_kj", unit, "kJ or kcal");
    }

    /** Grams of salt from a number printed in {@code unit} (grams when none is given). */
    public static double saltGrams(double value, String unit) {
        return toStored("salt", NutrientUnit.G, value, unit);
    }

    private static boolean hasTwoInternationalUnits(String code) {
        return InputUnit.of(code, NutrientUnit.MG).stream().anyMatch(input -> input.key().equals("iu_natural"));
    }

    private static IllegalArgumentException refused(String code, String unit, String allowed) {
        return new IllegalArgumentException(code + " cannot be given in '" + unit + "': give it in " + allowed
                + ", as the label prints it");
    }

    /** The {@link InputUnit} key of a unit as a label or the model writes it, {@code null} for none. */
    static String key(String unit) {
        if (unit == null || unit.isBlank()) {
            return null;
        }
        String text = unit.strip().toLowerCase(Locale.ROOT).replace("μ", "µ").replace(".", "")
                .replaceAll("\\s+", " ");
        return switch (text) {
            case "g", "gram", "grams" -> "g";
            case "mg", "milligram", "milligrams" -> "mg";
            case "µg", "ug", "mcg", "microgram", "micrograms" -> "ug";
            case "iu", "ie", "ui", "me", "international unit", "international units" -> "iu";
            case "iu natural", "iu nat", "natural iu" -> "iu_natural";
            case "iu synthetic", "iu syn", "synthetic iu" -> "iu_synthetic";
            case "kcal", "cal" -> "kcal";
            case "kj" -> "kj";
            default -> text;
        };
    }
}
