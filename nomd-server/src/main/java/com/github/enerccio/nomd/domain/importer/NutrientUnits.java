package com.github.enerccio.nomd.domain.importer;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;

import java.util.Locale;

/**
 * Converts a value of a food database to the unit of nomd's catalog: masses among each other, kJ to kcal, vitamin D
 * between µg and IU. Units are matched by their symbol in whatever case ("µg", "UG", "mcg", "kJ").
 */
public final class NutrientUnits {

    public static final double KJ_PER_KCAL = 4.184;
    /** 1 µg of vitamin D is 40 IU. */
    public static final double VITAMIN_D_IU_PER_UG = 40;

    private NutrientUnits() {
    }

    /** The amount in the nutrient's unit, {@code null} when the units do not convert. */
    public static Double convert(double amount, String unitName, Nutrient nutrient) {
        String unit = unitName == null ? "" : unitName.trim().toLowerCase(Locale.ROOT);
        NutrientUnit to = nutrient.getUnit();
        Double grams = switch (unit) {
            case "g" -> amount;
            case "mg" -> amount / 1e3;
            // the micro sign (U+00B5), the Greek mu (U+03BC) and the ASCII spellings
            case "µg", "μg", "ug", "mcg" -> amount / 1e6;
            default -> null;
        };
        if (grams != null) {
            return switch (to) {
                case G -> grams;
                case MG -> grams * 1e3;
                case UG -> grams * 1e6;
                case IU -> nutrient == Nutrient.VITAMIN_D ? grams * 1e6 * VITAMIN_D_IU_PER_UG : null;
                case KCAL -> null;
            };
        }
        return switch (unit) {
            case "kcal" -> to == NutrientUnit.KCAL ? amount : null;
            case "kj" -> to == NutrientUnit.KCAL ? amount / KJ_PER_KCAL : null;
            case "iu" -> to == NutrientUnit.IU ? amount : null;
            default -> null;
        };
    }
}
