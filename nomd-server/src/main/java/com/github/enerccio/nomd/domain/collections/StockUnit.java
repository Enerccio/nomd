package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What the amount of a lot of the inventory counts. */
public enum StockUnit {

    /** Packages of a size; a fraction is an opened one. */
    PACKAGE(NM_L.ENUM_STOCK_UNIT_PACKAGE),
    /** Loose goods by weight. */
    GRAMS(NM_L.ENUM_STOCK_UNIT_GRAMS),
    /** Loose goods by the piece; a supplement's units. */
    PIECE(NM_L.ENUM_STOCK_UNIT_PIECE),
    /** A staple (salt, oil, flour): only whether it is there ({@link StapleLevel}), nothing is taken off it. */
    STAPLE(NM_L.ENUM_STOCK_UNIT_STAPLE);

    private final NM_L label;

    StockUnit(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
