package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.loc.NM_L;

/** How a nutrition label is drawn: the US "Nutrition Facts" box, or the European table with kJ and kcal. */
public enum LabelStyle {
    USA(NM_L.ENUM_LABEL_STYLE_USA),
    EUROPE(NM_L.ENUM_LABEL_STYLE_EUROPE);

    private final NM_L label;

    LabelStyle(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
