package com.github.enerccio.nomd.domain.collections;

/** Why food is taken off the inventory by hand. */
public enum StockTakeReason {

    THROWN_AWAY,
    /** There is none of the food any more: a correction, every lot of it is emptied. */
    RAN_OUT,
    /** Eaten or given away without logging it. */
    EATEN
}
