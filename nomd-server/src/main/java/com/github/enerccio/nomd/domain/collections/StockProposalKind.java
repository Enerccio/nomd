package com.github.enerccio.nomd.domain.collections;

/** What a change of the inventory does that the language model proposes. */
public enum StockProposalKind {

    /** Food comes home. */
    ADD,
    /** Food is gone: {@link StockTakeReason} says how. */
    TAKE,
    /** Food is put somewhere else, or away when it waits for that. */
    MOVE,
    /** A recipe was cooked: its ingredients are taken. */
    COOK,
    /** Put on the shopping list. */
    BUY,
    /** A recipe to be cooked, on a day or some day. */
    PLAN
}
