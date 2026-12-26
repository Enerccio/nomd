package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** Why the amount of a lot changed. The names are stored: never rename one. */
public enum StockMoveKind {

    BOUGHT(NM_L.ENUM_STOCK_MOVE_BOUGHT),
    /** Taken off by a diary entry, or by hand. */
    EATEN(NM_L.ENUM_STOCK_MOVE_EATEN),
    /** Taken off by a recipe that was cooked. */
    COOKED(NM_L.ENUM_STOCK_MOVE_COOKED),
    THROWN_AWAY(NM_L.ENUM_STOCK_MOVE_THROWN_AWAY),
    /** A package opened: it leaves its lot and is a lot of its own. */
    OPENED(NM_L.ENUM_STOCK_MOVE_OPENED),
    /** A part of the lot put somewhere else, or given another date: a lot of its own. */
    MOVED(NM_L.ENUM_STOCK_MOVE_MOVED),
    /** The user said how much there is. */
    CORRECTED(NM_L.ENUM_STOCK_MOVE_CORRECTED);

    private final NM_L label;

    StockMoveKind(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
