package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** How it is known which food a line of a receipt means. */
public enum ReceiptMatch {

    /** The user confirmed it for this text of the shop before. */
    REMEMBERED(NM_L.ENUM_RECEIPT_MATCH_REMEMBERED),
    /** It was scanned on the shopping trip. */
    SCANNED(NM_L.ENUM_RECEIPT_MATCH_SCANNED),
    /** The language model found it among the user's foods and the databases. */
    PROPOSED(NM_L.ENUM_RECEIPT_MATCH_PROPOSED),
    /** The user said it. */
    CHOSEN(NM_L.ENUM_RECEIPT_MATCH_CHOSEN);

    private final NM_L label;

    ReceiptMatch(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
