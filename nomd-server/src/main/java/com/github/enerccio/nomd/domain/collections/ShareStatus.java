package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What became of an offer. */
public enum ShareStatus {

    PENDING(NM_L.ENUM_SHARE_STATUS_PENDING),
    ACCEPTED(NM_L.ENUM_SHARE_STATUS_ACCEPTED),
    DECLINED(NM_L.ENUM_SHARE_STATUS_DECLINED);

    private final NM_L label;

    ShareStatus(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
