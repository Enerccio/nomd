package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.LabCategory;

import java.util.UUID;

/**
 * A marker of blood tests the user tracks beyond nomd's catalog ({@code LabMarker}): its code is stored in the results,
 * so renaming it keeps them.
 *
 * @param code     {@link #PREFIX} and a random part, never a code of the catalog
 * @param name     what the user calls it
 * @param unit     the unit a new result starts with, {@code null} for none
 * @param category the group it is shown in, {@code null} for Other
 */
public record OwnLabMarker(String code, String name, String unit, LabCategory category) {

    /** The start of every own marker's code. */
    public static final String PREFIX = "own_";

    /** A new marker's code. */
    public static String newCode() {
        return PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    public LabCategory categoryOrOther() {
        return category == null ? LabCategory.OTHER : category;
    }
}
