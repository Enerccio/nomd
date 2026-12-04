package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The order of a diary group's entries: by the place the user gave them, those without one after, as logged. */
public final class DiaryOrder {

    private DiaryOrder() {
    }

    /** The entries (in the order logged) sorted by their place; a new list. */
    public static List<DiaryEntry> sort(List<DiaryEntry> entries) {
        List<DiaryEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(entry -> entry.getPosition() == null ? Integer.MAX_VALUE : entry.getPosition()));
        return sorted;
    }
}
