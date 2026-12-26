package com.github.enerccio.nomd.domain.collections;

/** Why something is on the shopping list. The names are stored: never rename one. */
public enum ShoppingItemOrigin {

    /** The user put it there. */
    HAND,
    /** It ran out or runs low, and the user took the offer. */
    RAN_OUT,
    /** Planned recipes lack it. */
    PLAN;
}
