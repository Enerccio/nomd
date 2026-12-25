package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** How much of a staple there is. */
public enum StapleLevel {

    HAVE(NM_L.ENUM_STAPLE_LEVEL_HAVE),
    LOW(NM_L.ENUM_STAPLE_LEVEL_LOW),
    OUT(NM_L.ENUM_STAPLE_LEVEL_OUT);

    private final NM_L label;

    StapleLevel(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
