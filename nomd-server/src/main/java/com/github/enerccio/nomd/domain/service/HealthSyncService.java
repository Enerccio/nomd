package com.github.enerccio.nomd.domain.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/**
 * Measurements and workouts from a phone's health store (Apple Health, later Health Connect), synced by the phone app.
 * The phone sends everything it has for a window; what nomd has of that source in the window is made the same: new
 * values are added, changed ones changed, and the rows the store no longer has removed. Rows of other origins (typed,
 * imported) are never touched. Measurements carry the source as their origin, workouts {@code source:id} (the id of
 * the workout in the store).
 */
public interface HealthSyncService {

    /** The origin of what comes from Apple Health. */
    String APPLE_HEALTH = "apple_health";

    /** The origin of what comes from Android's Health Connect. */
    String HEALTH_CONNECT = "health_connect";

    /** A value of a metric at a time (a daily aggregate: the day's start), in the metric's unit. */
    record Sample(String metric, double value, String unit, Date at) {
    }

    /** A workout of the store: its id there, the day and start time ("HH:mm") on the phone, minutes and energy (kcal). */
    record Workout(String id, LocalDate day, String time, String name, Double minutes, double energy) {
    }

    /** What a sync did; {@code kept}: changes left out because their day is completed. */
    record Result(int added, int changed, int removed, int kept) {
    }

    /**
     * Makes the user's measurements of the source of the metrics, measured from (included) to (excluded), the samples.
     *
     * @throws IllegalArgumentException when the source or a metric is not a code, or a sample is outside the window or of
     *                                  another metric
     */
    Result syncBiometrics(String source, Date from, Date to, Collection<String> metrics, List<Sample> samples)
            throws Exception;

    /**
     * Makes the user's exercise of the source on the days from and to (both included) the workouts; a completed day is
     * left as it is.
     *
     * @throws IllegalArgumentException when the source is not a code, or a workout has no id or is outside the days
     */
    Result syncWorkouts(String source, LocalDate from, LocalDate to, List<Workout> workouts) throws Exception;
}
