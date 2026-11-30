package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * The state of a batch of cooked food: still there, eaten up, or thrown away (recorded, not logged as eaten).
 */
public enum BatchStatus {

    OPEN(NM_L.ENUM_BATCH_STATUS_OPEN),
    FINISHED(NM_L.ENUM_BATCH_STATUS_FINISHED),
    DISCARDED(NM_L.ENUM_BATCH_STATUS_DISCARDED);

    private final NM_L label;

    BatchStatus(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
