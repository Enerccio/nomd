package com.github.enerccio.nomd.domain.collections;

/** How far a row of the shopping list is. The names are stored: never rename one. */
public enum ShoppingItemStatus {

    /** To be bought. */
    OPEN,
    /** In the basket of the trip that goes on. */
    TICKED,
    /** Bought; kept for a while to know what the user's words mean. */
    BOUGHT,
    /** The user took it off the list although planned recipes lack it: it does not come back for them. */
    DISMISSED;
}
