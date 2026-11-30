package com.github.enerccio.nomd.domain.model;

import java.time.LocalDate;

/**
 * Days are stored as ISO strings ({@code 2026-11-30}): SQLite has no date type, and the string sorts and compares as
 * the date does. The day of an entry is the user's day (see the day boundary), not the calendar day of its time.
 */
public final class DayKeys {

    private DayKeys() {
    }

    public static String of(LocalDate day) {
        return day == null ? null : day.toString();
    }

    public static LocalDate parse(String day) {
        return day == null || day.isBlank() ? null : LocalDate.parse(day);
    }
}
