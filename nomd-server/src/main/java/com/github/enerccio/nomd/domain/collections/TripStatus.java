package com.github.enerccio.nomd.domain.collections;

/** Whether a shopping trip goes on. */
public enum TripStatus {

    /** In the shop: what is scanned is in the basket, not in the stock yet. */
    OPEN,
    /** Bought: its food is in the stock, waiting to be put away. */
    DONE;
}
