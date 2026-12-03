package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * How active a person is, as the factor the basal metabolic rate is multiplied by to give the total daily energy
 * expenditure (the common list of factors from 1.0 to 1.9).
 */
public enum ActivityLevel {

    IMMOBILE(NM_L.ENUM_ACTIVITY_LEVEL_IMMOBILE, 1.0),
    BEDRIDDEN(NM_L.ENUM_ACTIVITY_LEVEL_BEDRIDDEN, 1.05),
    CONFINED(NM_L.ENUM_ACTIVITY_LEVEL_CONFINED, 1.1),
    AT_HOME(NM_L.ENUM_ACTIVITY_LEVEL_AT_HOME, 1.16),
    SEDENTARY(NM_L.ENUM_ACTIVITY_LEVEL_SEDENTARY, 1.2),
    SLIGHTLY_ACTIVE(NM_L.ENUM_ACTIVITY_LEVEL_SLIGHTLY_ACTIVE, 1.375),
    LIGHTLY_ACTIVE(NM_L.ENUM_ACTIVITY_LEVEL_LIGHTLY_ACTIVE, 1.425),
    MODERATELY_ACTIVE(NM_L.ENUM_ACTIVITY_LEVEL_MODERATELY_ACTIVE, 1.55),
    VERY_ACTIVE(NM_L.ENUM_ACTIVITY_LEVEL_VERY_ACTIVE, 1.75),
    EXTREMELY_ACTIVE(NM_L.ENUM_ACTIVITY_LEVEL_EXTREMELY_ACTIVE, 1.9);

    private final NM_L label;
    private final double factor;

    ActivityLevel(NM_L label, double factor) {
        this.label = label;
        this.factor = factor;
    }

    public NM_L getLabel() {
        return label;
    }

    public double getFactor() {
        return factor;
    }
}
