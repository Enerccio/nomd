package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** The unit weights are shown and entered in; they are always stored in kilograms. */
public enum WeightUnit {

    KG(NM_L.ENUM_WEIGHT_UNIT_KG, 1.0),
    LB(NM_L.ENUM_WEIGHT_UNIT_LB, 0.45359237);

    private final NM_L label;
    private final double kilograms;

    WeightUnit(NM_L label, double kilograms) {
        this.label = label;
        this.kilograms = kilograms;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The weight in this unit as kilograms. */
    public double toKilograms(double value) {
        return value * kilograms;
    }

    /** Kilograms in this unit. */
    public double fromKilograms(double kg) {
        return kg / kilograms;
    }
}
