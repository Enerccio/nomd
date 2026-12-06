package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/** What a review of the diary looks at: a week (Monday to Sunday), a calendar month, or any range of days. */
public enum ReviewPeriod {

    WEEK(NM_L.ENUM_REVIEW_PERIOD_WEEK),
    MONTH(NM_L.ENUM_REVIEW_PERIOD_MONTH),
    DAYS(NM_L.ENUM_REVIEW_PERIOD_DAYS);

    private final NM_L label;

    ReviewPeriod(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The first day of the period that holds the day (the day itself for {@link #DAYS}). */
    public LocalDate start(LocalDate day) {
        return switch (this) {
            case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> day.withDayOfMonth(1);
            case DAYS -> day;
        };
    }

    /** The last day of the period that holds the day (the day itself for {@link #DAYS}). */
    public LocalDate end(LocalDate day) {
        return switch (this) {
            case WEEK -> start(day).plusDays(6);
            case MONTH -> day.with(TemporalAdjusters.lastDayOfMonth());
            case DAYS -> day;
        };
    }

    /** The period of the code ("week", "MONTH"), {@code null} when it is none. */
    public static ReviewPeriod ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (ReviewPeriod period : values()) {
            if (period.name().equalsIgnoreCase(code.strip())) {
                return period;
            }
        }
        return null;
    }
}
