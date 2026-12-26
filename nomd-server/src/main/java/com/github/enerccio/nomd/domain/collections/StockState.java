package com.github.enerccio.nomd.domain.collections;

/** Whether the inventory has anything to eat or cook from. */
public enum StockState {

    /** There is food. */
    FOOD,
    /** The user keeps an inventory, and there is nothing in it. */
    EMPTY,
    /** The user has never put anything into it. */
    UNUSED,
    /** Everything in it is past its use by. */
    SPOILED
}
