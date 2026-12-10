package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** The groups the markers of blood tests are shown in, in this order. */
public enum LabCategory {

    BLOOD_COUNT(NM_L.ENUM_LAB_CATEGORY_BLOOD_COUNT),
    DIFFERENTIAL(NM_L.ENUM_LAB_CATEGORY_DIFFERENTIAL),
    ELECTROLYTES(NM_L.ENUM_LAB_CATEGORY_ELECTROLYTES),
    KIDNEY(NM_L.ENUM_LAB_CATEGORY_KIDNEY),
    LIVER(NM_L.ENUM_LAB_CATEGORY_LIVER),
    GLUCOSE(NM_L.ENUM_LAB_CATEGORY_GLUCOSE),
    LIPIDS(NM_L.ENUM_LAB_CATEGORY_LIPIDS),
    THYROID(NM_L.ENUM_LAB_CATEGORY_THYROID),
    IRON(NM_L.ENUM_LAB_CATEGORY_IRON),
    VITAMINS(NM_L.ENUM_LAB_CATEGORY_VITAMINS),
    INFLAMMATION(NM_L.ENUM_LAB_CATEGORY_INFLAMMATION),
    HORMONES(NM_L.ENUM_LAB_CATEGORY_HORMONES),
    OTHER(NM_L.ENUM_LAB_CATEGORY_OTHER);

    private final NM_L label;

    LabCategory(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The category of the name ("LIPIDS", "lipids"), {@code null} when it is none. */
    public static LabCategory ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (LabCategory category : values()) {
            if (category.name().equalsIgnoreCase(code.strip())) {
                return category;
            }
        }
        return null;
    }
}
