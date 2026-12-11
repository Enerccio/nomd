package com.github.enerccio.nomd.domain.collections;

import java.util.ArrayList;
import java.util.List;

/**
 * A unit a nutrient's value may be typed and shown in, other than the one it is stored in: the masses (g, mg, µg) of a
 * nutrient stored by mass, and international units where they convert (vitamin D: 1 µg = 40 IU; vitamin A as retinol:
 * 1 IU = 0.3 µg, for typing only: see {@link #shownIn}; vitamin E: 1 IU = 0.67 mg natural, 0.45 mg synthetic). Vitamin D is stored in IU, so it is typed in
 * µg or mg as well.
 *
 * @param key     the stable key remembered in the user's settings ({@code g}, {@code mg}, {@code ug}, {@code iu},
 *                {@code iu_natural}, {@code iu_synthetic})
 * @param symbol  as shown
 * @param toStored what one of this unit is in the stored unit
 */
public record InputUnit(String key, String symbol, double toStored) {

    /** The units a nutrient stored in the unit may be typed in, the stored one first; one only when there is no other. */
    public static List<InputUnit> of(String code, NutrientUnit stored) {
        List<InputUnit> units = new ArrayList<>();
        switch (stored) {
            case G, MG, UG -> {
                units.add(mass(stored, stored));
                for (NutrientUnit other : List.of(NutrientUnit.G, NutrientUnit.MG, NutrientUnit.UG)) {
                    if (other != stored) {
                        units.add(mass(other, stored));
                    }
                }
                if (Nutrient.VITAMIN_A.getCode().equals(code) || Nutrient.RETINOL.getCode().equals(code)) {
                    units.add(new InputUnit("iu", "IU", 0.3 / micrograms(stored)));
                } else if (Nutrient.VITAMIN_E.getCode().equals(code)) {
                    units.add(new InputUnit("iu_natural", "IU nat.", 0.67 * 1000 / micrograms(stored)));
                    units.add(new InputUnit("iu_synthetic", "IU syn.", 0.45 * 1000 / micrograms(stored)));
                }
            }
            case IU -> {
                units.add(new InputUnit("iu", "IU", 1));
                if (Nutrient.VITAMIN_D.getCode().equals(code)) {
                    units.add(new InputUnit("ug", "µg", 40));
                    units.add(new InputUnit("mg", "mg", 40_000));
                }
            }
            default -> units.add(new InputUnit(stored.name().toLowerCase(java.util.Locale.ROOT), stored.getSymbol(), 1));
        }
        return units;
    }

    /** The unit of the key among the nutrient's, else the stored one. */
    public static InputUnit find(String code, NutrientUnit stored, String key) {
        return pick(of(code, stored), key);
    }

    /**
     * The units a value is shown in when it is not typed (a food's value, a day's total): those it is typed in but
     * vitamin A's IU. Vitamin A counts retinol and the carotenes of plants together, and the retinol factor of its IU
     * turns the carotenes into far too few; retinol alone keeps its IU, which is exact.
     */
    public static List<InputUnit> shownIn(String code, NutrientUnit stored) {
        List<InputUnit> units = new ArrayList<>(of(code, stored));
        if (Nutrient.VITAMIN_A.getCode().equals(code)) {
            units.removeIf(unit -> unit.key().equals("iu"));
        }
        return units;
    }

    /** The unit of the key among those the nutrient is shown in, else the stored one. */
    public static InputUnit findShown(String code, NutrientUnit stored, String key) {
        return pick(shownIn(code, stored), key);
    }

    private static InputUnit pick(List<InputUnit> units, String key) {
        for (InputUnit unit : units) {
            if (unit.key().equals(key)) {
                return unit;
            }
        }
        return units.getFirst();
    }

    /** A value typed in this unit, in the stored one. */
    public double toStored(double value) {
        return value * toStored;
    }

    /** A stored value in this unit. */
    public double fromStored(double value) {
        return value / toStored;
    }

    private static InputUnit mass(NutrientUnit unit, NutrientUnit stored) {
        return new InputUnit(unit == NutrientUnit.UG ? "ug" : unit.name().toLowerCase(java.util.Locale.ROOT),
                unit.getSymbol(), micrograms(unit) / micrograms(stored));
    }

    private static double micrograms(NutrientUnit unit) {
        return switch (unit) {
            case G -> 1_000_000;
            case MG -> 1_000;
            case UG -> 1;
            default -> throw new IllegalArgumentException("Not a mass: " + unit);
        };
    }
}
