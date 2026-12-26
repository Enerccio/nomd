package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What confirming a line of a receipt does to the inventory. */
public enum ReceiptEffect {

    /** It was not scanned: it is added and waits to be put away. */
    ADDS(NM_L.ENUM_RECEIPT_EFFECT_ADDS),
    /** It was scanned: only its price is filled in. */
    PRICES(NM_L.ENUM_RECEIPT_EFFECT_PRICES),
    /** It was scanned without a weight: it gets the weight and the price. */
    WEIGHS(NM_L.ENUM_RECEIPT_EFFECT_WEIGHS),
    /** Fewer were scanned than paid for: the rest is added. */
    ADDS_REST(NM_L.ENUM_RECEIPT_EFFECT_ADDS_REST),
    /** More were scanned than paid for: the price is filled in, the amount stays as scanned. */
    FEWER(NM_L.ENUM_RECEIPT_EFFECT_FEWER),
    /** Left out: not food, not readable, or the user does not want it. */
    NOTHING(NM_L.ENUM_RECEIPT_EFFECT_NOTHING);

    private final NM_L label;

    ReceiptEffect(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }

    /** Whether the receipt and what was scanned say the same: nothing the user has to look at. */
    public boolean isSame() {
        return this == PRICES;
    }
}
