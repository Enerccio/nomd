package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.repository.DiaryDayRepository;
import java.time.LocalDate;
import java.util.List;

public interface DiaryDayService extends ExtendableService<DiaryDay, DiaryDayRepository> {

    /** The user's row of the day, {@code null} when there is none (not completed, no note). */
    DiaryDay findDay(LocalDate day) throws Exception;

    /** Marks the day completed or not, creating its row when needed. */
    DiaryDay setCompleted(LocalDate day, boolean completed) throws Exception;

    /**
     * Keeps the language model's evaluation of the day with the time it was written, creating the row when needed. Not a
     * change of the user's diary: a finished day takes it too.
     */
    DiaryDay setAiNote(LocalDate day, String note) throws Exception;

    /** Sets the note of the day, creating its row when needed. */
    DiaryDay setNote(LocalDate day, String note) throws Exception;

    /**
     * Sets the country the user spent the day in (ISO 3166-1 alpha-2, checked), {@code null} or blank: the one they
     * live in. The country of their settings is stored as none.
     */
    DiaryDay setCountry(LocalDate day, String country) throws Exception;

    /** The country of the day as set for it, else the one the user lives in; {@code null} when neither is set. */
    String countryOn(LocalDate day) throws Exception;

    /** The supplement stacks the user unticked on the day: they do not log themselves on it again. */
    java.util.Set<Long> findSkippedStacks(LocalDate day) throws Exception;

    /** Marks the stack unticked (skipped) on the day, or not. */
    void setStackSkipped(LocalDate day, long stack, boolean skipped) throws Exception;

    /**
     * The day's water.
     *
     * @param amount the ml drunk
     * @param goal   the ml aimed at: the user's own, else recommended from the body
     * @param glass  the ml the quick button adds
     */
    record Water(double amount, com.github.enerccio.nomd.domain.model.WaterTargets.Goal goal, double glass) {

        /** The share of the goal reached, 0 to beyond 1. */
        public double share() {
            return goal.amount() <= 0 ? 0 : amount / goal.amount();
        }
    }

    /** The water of the day against the goal. */
    Water water(LocalDate day) throws Exception;

    /** The ml of water of each day from and to that has some (both included). */
    java.util.Map<LocalDate, Double> findWater(LocalDate from, LocalDate to) throws Exception;

    /**
     * Sets the day's water (ml, 0 clears it), creating its row when needed.
     *
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     * @throws IllegalArgumentException                for a negative amount or one past {@link com.github.enerccio.nomd.domain.model.WaterTargets#LIMIT}
     */
    Water setWater(LocalDate day, double ml) throws Exception;

    /** Adds ml to the day's water (a negative amount takes some off, to 0 at least); same refusals as {@link #setWater}. */
    Water addWater(LocalDate day, double ml) throws Exception;

    /** The user's rows of the days from and to (both included), oldest first: their notes and evaluations. */
    List<DiaryDay> findRows(LocalDate from, LocalDate to) throws Exception;

    /** The user's completed days from and to (both included). */
    List<LocalDate> findCompletedDays(LocalDate from, LocalDate to) throws Exception;

}
