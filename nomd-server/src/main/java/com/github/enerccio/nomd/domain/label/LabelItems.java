package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The lines a label may have: every nutrient of the catalog, and salt, which labels give instead of sodium (stored as
 * sodium: {@code sodium mg = salt g × 400}).
 */
public final class LabelItems {

    /** The item of salt, in grams. */
    public static final String SALT = "salt";

    /** Milligrams of sodium in a gram of salt (salt = sodium × 2.5). */
    public static final double SODIUM_MG_PER_SALT_G = 1000 / 2.5;

    /** kJ in a kcal. */
    public static final double KJ_PER_KCAL = 4.184;

    private LabelItems() {
    }

    /** Every item, in catalog order with salt after sodium. */
    public static List<String> all() {
        List<String> items = new ArrayList<>();
        for (Nutrient n : Nutrient.values()) {
            items.add(n.getCode());
            if (n == Nutrient.SODIUM) {
                items.add(SALT);
            }
        }
        return items;
    }

    /** Whether the item is one this version knows. */
    public static boolean isKnown(String item) {
        return SALT.equals(item) || Nutrient.ofCode(item) != null;
    }

    /** The nutrient the item's value is stored as. */
    public static Nutrient nutrientOf(String item) {
        return SALT.equals(item) ? Nutrient.SODIUM : Nutrient.ofCode(item);
    }

    /** The unit symbol the item is shown in. */
    public static String unitOf(String item) {
        return SALT.equals(item) ? "g" : nutrientOf(item).getUnit().getSymbol();
    }

    /** The nutrients the label's lines store their values as. */
    public static Set<Nutrient> nutrientsOf(LabelTemplate template) {
        Set<Nutrient> nutrients = EnumSet.noneOf(Nutrient.class);
        for (LabelRow row : template.rows()) {
            Nutrient n = nutrientOf(row.item());
            if (n != null) {
                nutrients.add(n);
            }
        }
        return nutrients;
    }

    /**
     * The item's value as the label shows it.
     *
     * @param values the food's values per 100 g (per unit)
     * @param factor what they are multiplied by (1 for 100 g, grams / 100 for a portion)
     * @return {@code null} when the value is unknown
     */
    public static Double value(String item, Map<Nutrient, Double> values, double factor) {
        Nutrient n = nutrientOf(item);
        Double value = n == null ? null : values.get(n);
        if (value == null) {
            return null;
        }
        return SALT.equals(item) ? value * factor / SODIUM_MG_PER_SALT_G : value * factor;
    }

    /** The stored value (per 100 g, per unit) of what the label shows for the item. */
    public static double stored(String item, double shown, double factor) {
        double value = SALT.equals(item) ? shown * SODIUM_MG_PER_SALT_G : shown;
        return value / factor;
    }
}
