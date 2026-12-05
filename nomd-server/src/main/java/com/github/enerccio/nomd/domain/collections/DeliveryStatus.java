package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** Where a webhook's delivery of an event is: waiting for its (next) attempt, accepted, or given up. */
public enum DeliveryStatus {

    PENDING(NM_L.ENUM_DELIVERY_STATUS_PENDING),
    DELIVERED(NM_L.ENUM_DELIVERY_STATUS_DELIVERED),
    FAILED(NM_L.ENUM_DELIVERY_STATUS_FAILED);

    private final NM_L label;

    DeliveryStatus(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
