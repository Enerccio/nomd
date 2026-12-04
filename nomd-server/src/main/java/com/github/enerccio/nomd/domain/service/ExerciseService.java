package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.ExerciseRepository;
import java.time.LocalDate;
import java.util.List;

public interface ExerciseService extends ExtendableService<Exercise, ExerciseRepository> {

    /** The weight is not known: the energy of an activity can't be computed. */
    class NoWeightException extends IllegalStateException {
        public NoWeightException() {
            super("No weight to compute the energy of the exercise with");
        }
    }

    /** The user's exercise of the days from and to (both included). */
    List<Exercise> findDays(LocalDate from, LocalDate to) throws Exception;

    /**
     * Logs an activity of the catalog done on the day for the minutes, started at the time ("HH:mm", may be null). The
     * energy is the activity's net energy (above resting) with the user's weight of the day, unless it is given (a
     * watch's number).
     *
     * @throws NoWeightException                       when the energy is not given and the user has no weight
     * @throws IllegalArgumentException                when the activity is not in the catalog
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     */
    Exercise log(LocalDate day, String activityCode, double minutes, String time, Double energy) throws Exception;

    /**
     * Changes the user's exercise: the activity (null keeps the one it has, or its name when it has none), the minutes,
     * the time and the energy (null computes it again).
     */
    Exercise change(Exercise exercise, String activityCode, double minutes, String time, Double energy)
            throws Exception;

    /** Deletes the user's exercise (soft). */
    void remove(List<Exercise> exercises) throws Exception;

}
