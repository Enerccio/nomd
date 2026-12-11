package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.energy.WeightTrend;
import com.github.enerccio.nomd.domain.model.impl.Food;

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

    /** Days of finished diary a gap needs at least. */
    int GAP_MIN_DAYS = 3;

    /** Days back from today whose food is what the user usually eats. */
    int USUAL_DAYS = 90;

    /**
     * How the user usually eats a food: the amount and the portion most of the entries have (the portion's name, none for
     * grams or a supplement's units), what it weighs and its factor of the food's values (per 100 g, per unit).
     */
    record Usual(double amount, String portion, Double grams, double factor) {
    }

    /** A food the user eats that would close a gap: its usual amount, what that gives of the nutrient, on how many days. */
    record Suggestion(Food food, Usual usual, double amount, int days) {
    }

    /** A nutrient eaten below its target's minimum on average, with the user's foods that have the most of it. */
    record Gap(Nutrient nutrient, double average, double minimum, List<Suggestion> suggestions) {
    }

    /**
     * The gaps of the finished days from and to: nutrients with a target minimum eaten below it on average, the lowest
     * share first. None when fewer than {@link #GAP_MIN_DAYS} days are finished.
     */
    record Gaps(LocalDate from, LocalDate to, int finishedDays, List<Gap> gaps) {
    }

    /** A food's part of a nutrient eaten: how much, its share of all, on how many days. */
    record Source(Food food, double amount, double share, int days) {
    }

    /** The gaps of the finished days of the last {@code days} days up to today, with the foods of the last 90 days. */
    Gaps gaps(LocalDate today, int days) throws Exception;

    /** The foods that gave the nutrient eaten from and to (planned entries not), the most first. */
    List<Source> sources(Nutrient nutrient, LocalDate from, LocalDate to) throws Exception;
}
