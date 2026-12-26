package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What a line of a receipt is; only food goes to the inventory. */
public enum ReceiptLineKind {

    FOOD(NM_L.LABEL_FOOD),
    /** Money for a bottle or a crate, paid or given back. */
    DEPOSIT(NM_L.ENUM_RECEIPT_LINE_DEPOSIT),
    NOT_FOOD(NM_L.ENUM_RECEIPT_LINE_NOT_FOOD),
    /** Something was bought, the text cannot be read. */
    UNREADABLE(NM_L.ENUM_RECEIPT_LINE_UNREADABLE);

    private final NM_L label;

    ReceiptLineKind(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
