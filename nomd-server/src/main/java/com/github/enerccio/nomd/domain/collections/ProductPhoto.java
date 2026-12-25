package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What a photo of an unknown product shows. */
public enum ProductPhoto {

    FRONT(NM_L.ENUM_PRODUCT_PHOTO_FRONT),
    /** The nutrition table. */
    LABEL(NM_L.ENUM_PRODUCT_PHOTO_LABEL),
    DATE(NM_L.ENUM_PRODUCT_PHOTO_DATE);

    private final NM_L label;

    ProductPhoto(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
