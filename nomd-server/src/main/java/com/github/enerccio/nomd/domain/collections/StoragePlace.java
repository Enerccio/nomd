package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** Where cooked food is kept: how long it keeps depends on it. */
public enum StoragePlace {

    FRIDGE(NM_L.ENUM_STORAGE_PLACE_FRIDGE),
    FREEZER(NM_L.ENUM_STORAGE_PLACE_FREEZER),
    ROOM(NM_L.ENUM_STORAGE_PLACE_ROOM);

    private final NM_L label;

    StoragePlace(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
