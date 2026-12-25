package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What the date of a lot means. */
public enum StockDateKind {

    /** Safety, printed on the package: past it the food is spoiled. */
    USE_BY(NM_L.LABEL_USE_BY),
    /** Quality, printed on the package: past it the food is mostly still good. */
    BEST_BEFORE(NM_L.ENUM_STOCK_DATE_BEST_BEFORE),
    /** No date is printed: an estimate of the language model or the user. */
    ESTIMATED(NM_L.ENUM_STOCK_DATE_ESTIMATED);

    private final NM_L label;

    StockDateKind(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
