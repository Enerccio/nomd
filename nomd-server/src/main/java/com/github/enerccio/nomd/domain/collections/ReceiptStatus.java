package com.github.enerccio.nomd.domain.collections;

/** How far a receipt is. */
public enum ReceiptStatus {

    /** It waits to be read. */
    WAITING,
    /** The language model reads it. */
    RUNNING,
    /** Nothing could be read, or the model failed; its photos stay and can be read again. */
    FAILED,
    /** Read: the user checks and confirms it. */
    DRAFT,
    /** Confirmed: its food is in the inventory. */
    DONE;

    public boolean isReading() {
        return this == WAITING || this == RUNNING;
    }
}
