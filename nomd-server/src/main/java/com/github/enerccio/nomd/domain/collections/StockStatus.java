package com.github.enerccio.nomd.domain.collections;

/** Whether a lot of the inventory is still there; one with nothing left is open and empty. */
public enum StockStatus {

    OPEN,
    /** Closed by throwing the rest away: nothing brings it back but undoing that. */
    THROWN_AWAY;
}
