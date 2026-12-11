package com.github.enerccio.nomd.ui.components.stats;

import com.github.enerccio.nomd.loc.NM_L;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/** The spans of days the graphs show; weeks start on Monday, no range reaches past today. */
public enum StatRange {
    ALL(NM_L.ENUM_RANGE_ALL),
    CURRENT_WEEK(NM_L.ENUM_RANGE_CURRENT_WEEK),
    LAST_WEEK(NM_L.ENUM_RANGE_LAST_WEEK),
    THIS_MONTH(NM_L.ENUM_RANGE_THIS_MONTH),
    LAST_MONTH(NM_L.ENUM_RANGE_LAST_MONTH),
    /** The month before this one and this month up to today. */
    LAST_TWO_MONTHS(NM_L.ENUM_RANGE_LAST_TWO_MONTHS),
    /** The three months up to today. */
    LAST_THREE_MONTHS(NM_L.ENUM_RANGE_LAST_THREE_MONTHS),
    /** The year up to today. */
    LAST_YEAR(NM_L.ENUM_RANGE_LAST_YEAR),
    /** Picked by the user. */
    CUSTOM(NM_L.ENUM_RANGE_CUSTOM);

    private final NM_L label;

    StatRange(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The first day; for all the time the first day with data (today without any). Not for Custom. */
    public LocalDate from(LocalDate today, LocalDate firstDay) {
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return switch (this) {
            case ALL -> firstDay == null || firstDay.isAfter(today) ? today : firstDay;
            case CURRENT_WEEK -> monday;
            case LAST_WEEK -> monday.minusWeeks(1);
            case THIS_MONTH -> today.withDayOfMonth(1);
            case LAST_MONTH, LAST_TWO_MONTHS -> today.withDayOfMonth(1).minusMonths(1);
            case LAST_THREE_MONTHS -> today.minusMonths(3).plusDays(1);
            case LAST_YEAR -> today.minusYears(1).plusDays(1);
            case CUSTOM -> throw new IllegalStateException("A custom range is picked");
        };
    }

    /** The last day. Not for Custom. */
    public LocalDate to(LocalDate today) {
        return switch (this) {
            case LAST_WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1);
            case LAST_MONTH -> today.withDayOfMonth(1).minusDays(1);
            case CUSTOM -> throw new IllegalStateException("A custom range is picked");
            default -> today;
        };
    }
}
