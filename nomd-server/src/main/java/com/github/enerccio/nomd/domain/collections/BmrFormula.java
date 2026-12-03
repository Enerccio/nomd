package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * The equations of the basal metabolic rate (kcal a day). The ones based on lean body mass need a body fat
 * measurement; {@link #CUSTOM} is a rate the user enters, {@link #AVERAGE} the mean of every equation that can be
 * computed. The equations are in {@code EnergyCalculator}.
 */
public enum BmrFormula {

    MIFFLIN_ST_JEOR(NM_L.ENUM_BMR_FORMULA_MIFFLIN_ST_JEOR, false),
    HARRIS_BENEDICT_ORIGINAL(NM_L.ENUM_BMR_FORMULA_HARRIS_BENEDICT_ORIGINAL, false),
    HARRIS_BENEDICT_REVISED(NM_L.ENUM_BMR_FORMULA_HARRIS_BENEDICT_REVISED, false),
    KATCH_MCARDLE(NM_L.ENUM_BMR_FORMULA_KATCH_MCARDLE, true),
    KATCH_MCARDLE_HYBRID(NM_L.ENUM_BMR_FORMULA_KATCH_MCARDLE_HYBRID, true),
    CUNNINGHAM(NM_L.ENUM_BMR_FORMULA_CUNNINGHAM, true),
    AVERAGE(NM_L.ENUM_BMR_FORMULA_AVERAGE, false),
    CUSTOM(NM_L.ENUM_BMR_FORMULA_CUSTOM, false);

    private final NM_L label;
    private final boolean needsBodyFat;

    BmrFormula(NM_L label, boolean needsBodyFat) {
        this.label = label;
        this.needsBodyFat = needsBodyFat;
    }

    public NM_L getLabel() {
        return label;
    }

    /** Whether the equation needs the share of body fat (it works from the lean body mass). */
    public boolean needsBodyFat() {
        return needsBodyFat;
    }

    /** Whether it is one equation (not the average or a rate the user enters). */
    public boolean isEquation() {
        return this != AVERAGE && this != CUSTOM;
    }
}
