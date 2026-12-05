package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.exercise.Activity;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.ExerciseRepository;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

public class ExerciseServiceImpl extends ExtendableServiceImpl<Exercise, ExerciseRepository> implements ExerciseService {

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private com.github.enerccio.nomd.loc.UserLanguage userLanguage;

    @Autowired
    private ActivityCatalog activityCatalog;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Override
    @CommonTxReadOnly
    public List<Exercise> findDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findByDays(currentUser, trackingStart.clamp(from), to);
    }

    @Override
    @CommonTx
    public Exercise log(LocalDate day, String activityCode, double minutes, String time, Double energy)
            throws Exception {
        checkOpen(day);
        Activity activity = activityCatalog.find(activityCode);
        if (activity == null) {
            throw new IllegalArgumentException("Not an activity of the catalog: " + activityCode);
        }
        Exercise exercise = new Exercise();
        exercise.setDay(day);
        exercise.setOrigin(ActivityCatalog.SOURCE);
        exercise.setPosition(findDays(day, day).size());
        fill(exercise, activity, minutes, time, energy);
        return save(exercise);
    }

    @Override
    @CommonTx
    public Exercise change(Exercise exercise, String activityCode, double minutes, String time, Double energy)
            throws Exception {
        Exercise own = exercise == null || exercise.getUuid() == null ? null : findForUser(exercise.getUuid());
        if (own == null) {
            throw new IllegalArgumentException("Not an exercise of the user");
        }
        checkOpen(own.getDay());
        Activity activity = activityCatalog.find(activityCode == null ? own.getActivity() : activityCode);
        if (activityCode != null && activity == null) {
            throw new IllegalArgumentException("Not an activity of the catalog: " + activityCode);
        }
        if (activity == null) {
            // an imported exercise: its name stays, the energy is what is given (else the old one, scaled)
            own.setTime(time);
            double old = own.getMinutes() == null || own.getMinutes() <= 0 ? 0 : own.getMinutes();
            own.setEnergy(energy != null ? energy : old > 0 ? own.getEnergy() * minutes / old : own.getEnergy());
            own.setMinutes(minutes);
            return save(own);
        }
        fill(own, activity, minutes, time, energy);
        return save(own);
    }

    @Override
    @CommonTx
    public void remove(List<Exercise> exercises) throws Exception {
        for (Exercise exercise : exercises) {
            Exercise own = exercise == null || exercise.getUuid() == null ? null : findForUser(exercise.getUuid());
            if (own != null) {
                checkOpen(own.getDay());
                delete(own, false);
            }
        }
    }

    private void fill(Exercise exercise, Activity activity, double minutes, String time, Double energy)
            throws Exception {
        if (minutes <= 0) {
            throw new IllegalArgumentException("The minutes must be more than 0");
        }
        exercise.setActivity(activity.code());
        // the name the user reads: the activity translated into their language when an administrator translated it
        exercise.setName(activityCatalog.describe(activity, userLanguage.code()));
        exercise.setMet(activity.met());
        exercise.setMinutes(minutes);
        exercise.setTime(time);
        if (energy != null) {
            exercise.setEnergy(Math.max(0, energy));
            exercise.setWeight(null);
            return;
        }
        Double weight = biometricService.weightOn(exercise.getDay());
        if (weight == null) {
            throw new NoWeightException();
        }
        exercise.setWeight(weight);
        exercise.setEnergy(Activity.netEnergy(activity.met(), weight, minutes));
    }

    private void checkOpen(LocalDate day) throws Exception {
        trackingStart.checkOpen(day);
        if (diaryEntryService.isCompleted(day)) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
    }
}
