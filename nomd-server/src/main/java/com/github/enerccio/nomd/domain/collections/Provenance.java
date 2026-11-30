package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * Where the numbers of a food came from. The evidence (a label photo, an email, a page) is kept as resources of the food.
 */
public enum Provenance {

    LABEL(NM_L.ENUM_PROVENANCE_LABEL),
    LABEL_PHOTO(NM_L.ENUM_PROVENANCE_LABEL_PHOTO),
    MANUFACTURER(NM_L.ENUM_PROVENANCE_MANUFACTURER),
    WEBSITE(NM_L.ENUM_PROVENANCE_WEBSITE),
    DATABASE(NM_L.ENUM_PROVENANCE_DATABASE),
    ESTIMATE(NM_L.ENUM_PROVENANCE_ESTIMATE),
    IMPORT(NM_L.ENUM_PROVENANCE_IMPORT);

    private final NM_L label;

    Provenance(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
