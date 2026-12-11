package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.energy.WeightTrend;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The user's diary over time, for the dashboard and the statistics: the nutrients of each day, the energy burned, a
 * measurement's values by day, the first day with data and the streaks of logging and finishing days.
 */
public interface StatisticsService {

    /**
     * Days in a row with something logged and days finished.
     *
     * @param current       logged days in a row up to today, or up to yesterday while today is still empty
     * @param longest       the most logged days in a row ever
     * @param logged        days with food logged
     * @param finished      days finished
     * @param finishedRun   finished days in a row up to today, or up to yesterday while today is not finished
     */
    record Streaks(int current, int longest, int logged, int finished, int finishedRun) {
    }

    /** The nutrients eaten each day from and to (both included); a day logged without a value of them is empty. */
    Map<LocalDate, Map<Nutrient, Double>> nutrientsByDay(LocalDate from, LocalDate to, Collection<Nutrient> nutrients)
            throws Exception;

    /** The kcal of the exercise of each day from and to that has any. */
    Map<LocalDate, Double> burnedByDay(LocalDate from, LocalDate to) throws Exception;

    /** The measurement of each day from and to that has one: the last of the day. */
    Map<LocalDate, Double> metricByDay(String metric, LocalDate from, LocalDate to) throws Exception;

    /** The metrics the user has measured, except photos. */
    List<String> metrics() throws Exception;

    /** The first day with food logged or a measurement, {@code null} when there is neither. */
    LocalDate firstDay() throws Exception;

    /** The streaks up to today. */
    Streaks streaks(LocalDate today) throws Exception;

    /**
     * The weight trend and the energy the user spends, from the weigh-ins and the food eaten on the finished days (a
     * finished day has nothing planned left), up to today ({@link WeightTrend}).
     */
    WeightTrend.Result trend(LocalDate today) throws Exception;
}
