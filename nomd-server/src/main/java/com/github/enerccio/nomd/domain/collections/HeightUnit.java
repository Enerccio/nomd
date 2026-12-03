package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** The unit heights are shown and entered in: centimetres, or feet and inches; they are stored in centimetres. */
public enum HeightUnit {

    CM(NM_L.ENUM_HEIGHT_UNIT_CM),
    FEET(NM_L.ENUM_HEIGHT_UNIT_FEET);

    public static final double CM_PER_INCH = 2.54;

    private final NM_L label;

    HeightUnit(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
