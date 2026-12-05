package com.github.enerccio.nomd.domain.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.concurrent.Callable;

/**
 * The day the user's tracking starts (again), {@code UserSetting.trackingStart}: nothing dated before it is shown
 * anywhere (the diary, water, notes, exercise, measurements, statistics, the language model, the HTTP API), and the
 * user cannot change it, but it stays stored. The services clamp what they read with it and refuse what the user
 * changes before it ({@link BeforeStartException}); what the program itself follows up (a food's values that changed,
 * a recipe computed again) still changes the old entries.
 * <p>
 * {@link #everything} reads and writes as if there were no start: an import, an export, a backup, a health sync see
 * and keep all the data.
 */
public interface TrackingStartService {

    /** A change of a day before the start of the tracking; a closed day like a completed one. */
    class BeforeStartException extends DiaryEntryService.DayCompletedException {
        public BeforeStartException(LocalDate day, LocalDate start) {
            super(day, "The day " + day + " is before the start of the tracking (" + start + ")");
        }
    }

    /** The day the tracking starts, {@code null} when everything is shown (or inside {@link #everything}). */
    LocalDate start() throws Exception;

    /** The later of the day and the start: the first day a range from the day may show. */
    LocalDate clamp(LocalDate from) throws Exception;

    /** The later of the time and the start's midnight: the first time a range from it may show. */
    Date clamp(Date from) throws Exception;

    /** Whether the day is before the start (hidden). */
    boolean isHidden(LocalDate day) throws Exception;

    /** Whether the time is before the start's midnight (hidden). */
    boolean isHidden(Date time) throws Exception;

    /** Refuses a change of the user on a day before the start. */
    void checkOpen(LocalDate day) throws Exception;

    /** Runs the work as if there were no start (imports, exports, health sync). */
    <T> T everything(Callable<T> work) throws Exception;

    /** The start of the day as a time, as the measurements are kept. */
    static Date midnight(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
