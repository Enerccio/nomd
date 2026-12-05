package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.HealthSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.github.enerccio.nomd.domain.webhook.WebhookEvents;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class HealthSyncServiceImpl implements HealthSyncService {

    private static final Logger log = LoggerFactory.getLogger(HealthSyncServiceImpl.class);

    private static final String CODE = "[a-z0-9_]{1,32}";

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    // a new weight or body measurement from the phone is an event of the webhooks
    @Autowired
    @Lazy
    private WebhookEvents webhookEvents;

    @Override
    @CommonTx
    public Result syncBiometrics(String source, Date from, Date to, Collection<String> metrics, List<Sample> samples)
            throws Exception {
        // what the phone has is kept also before the start of the tracking (hidden there), and not twice
        return trackingStart.everything(() -> biometrics(source, from, to, metrics, samples));
    }

    private Result biometrics(String source, Date from, Date to, Collection<String> metrics, List<Sample> samples)
            throws Exception {
        code(source, "source");
        if (from == null || to == null || !from.before(to)) {
            throw new IllegalArgumentException("The window must start before it ends");
        }
        Set<String> covered = new LinkedHashSet<>();
        for (String metric : metrics) {
            covered.add(code(metric, "metric"));
        }
        Map<String, Sample> wanted = new HashMap<>();
        for (Sample sample : samples) {
            if (sample == null || sample.at() == null || !covered.contains(sample.metric())) {
                throw new IllegalArgumentException("A sample is not of a metric of the sync: " + sample);
            }
            if (sample.at().before(from) || !sample.at().before(to)) {
                throw new IllegalArgumentException("A sample is outside the window: " + sample);
            }
            if (Double.isNaN(sample.value()) || Double.isInfinite(sample.value())) {
                throw new IllegalArgumentException("A sample has no value: " + sample);
            }
            // the same metric at the same time twice (two devices): the last one
            wanted.put(key(sample.metric(), sample.at()), sample);
        }
        int added = 0;
        int changed = 0;
        int removed = 0;
        for (String metric : covered) {
            for (Biometric old : biometricService.findRange(metric, from, to)) {
                if (old.isDeleted() || !source.equals(old.getOrigin())) {
                    continue;
                }
                Sample sample = wanted.remove(key(metric, old.getMeasuredAt()));
                if (sample == null) {
                    biometricService.delete(old, false);
                    removed++;
                } else if (old.getValue() != sample.value() || !Objects.equals(old.getUnit(), unit(sample))) {
                    old.setValue(sample.value());
                    old.setUnit(unit(sample));
                    biometricService.save(old);
                    changed++;
                }
            }
        }
        for (Sample sample : wanted.values()) {
            Biometric biometric = new Biometric();
            biometric.setMetric(sample.metric());
            biometric.setMeasuredAt(sample.at());
            biometric.setValue(sample.value());
            biometric.setUnit(unit(sample));
            biometric.setOrigin(source);
            Biometric saved = biometricService.save(biometric);
            if (WebhookEvents.SYNCED_METRICS.contains(saved.getMetric())) {
                webhookEvents.biometricRecorded(saved);
            }
            added++;
        }
        log.debug("Synced measurements of {} ({} to {}): {} added, {} changed, {} removed", source, from, to, added,
                changed, removed);
        return new Result(added, changed, removed, 0);
    }

    @Override
    @CommonTx
    public Result syncWorkouts(String source, LocalDate from, LocalDate to, List<Workout> workouts) throws Exception {
        return trackingStart.everything(() -> workouts(source, from, to, workouts));
    }

    private Result workouts(String source, LocalDate from, LocalDate to, List<Workout> workouts) throws Exception {
        code(source, "source");
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("The days must not end before they start");
        }
        String prefix = source + ":";
        Map<String, Workout> wanted = new HashMap<>();
        for (Workout workout : workouts) {
            if (workout == null || workout.id() == null || workout.id().isBlank() || workout.day() == null) {
                throw new IllegalArgumentException("A workout has no id or day: " + workout);
            }
            if (workout.day().isBefore(from) || workout.day().isAfter(to)) {
                throw new IllegalArgumentException("A workout is outside the days: " + workout);
            }
            if (Double.isNaN(workout.energy()) || Double.isInfinite(workout.energy()) || workout.energy() < 0) {
                throw new IllegalArgumentException("A workout has no energy: " + workout);
            }
            wanted.put(prefix + workout.id().strip(), workout);
        }
        int added = 0;
        int changed = 0;
        int removed = 0;
        int kept = 0;
        Map<LocalDate, Boolean> completed = new HashMap<>();
        for (Exercise old : exerciseService.findDays(from, to)) {
            if (old.isDeleted() || old.getOrigin() == null || !old.getOrigin().startsWith(prefix)) {
                continue;
            }
            Workout workout = wanted.remove(old.getOrigin());
            boolean oldClosed = closed(completed, old.getDay());
            if (workout == null) {
                if (oldClosed) {
                    kept++;
                } else {
                    exerciseService.delete(old, false);
                    removed++;
                }
            } else if (differs(old, workout)) {
                if (oldClosed || closed(completed, workout.day())) {
                    kept++;
                } else {
                    fill(old, workout);
                    exerciseService.save(old);
                    changed++;
                }
            }
        }
        for (Map.Entry<String, Workout> entry : wanted.entrySet()) {
            Workout workout = entry.getValue();
            if (closed(completed, workout.day())) {
                kept++;
                continue;
            }
            Exercise exercise = new Exercise();
            exercise.setOrigin(entry.getKey());
            exercise.setPosition(exerciseService.findDays(workout.day(), workout.day()).size());
            fill(exercise, workout);
            exerciseService.save(exercise);
            added++;
        }
        log.debug("Synced workouts of {} ({} to {}): {} added, {} changed, {} removed, {} kept", source, from, to,
                added, changed, removed, kept);
        return new Result(added, changed, removed, kept);
    }

    private boolean closed(Map<LocalDate, Boolean> completed, LocalDate day) throws Exception {
        Boolean known = completed.get(day);
        if (known == null) {
            known = diaryEntryService.isCompleted(day);
            completed.put(day, known);
        }
        return known;
    }

    private static boolean differs(Exercise exercise, Workout workout) {
        return !workout.day().equals(exercise.getDay()) || exercise.getEnergy() != workout.energy()
                || !Objects.equals(exercise.getMinutes(), workout.minutes())
                || !Objects.equals(exercise.getTime(), blankToNull(workout.time()))
                || !Objects.equals(exercise.getName(), blankToNull(workout.name()));
    }

    private static void fill(Exercise exercise, Workout workout) {
        exercise.setDay(workout.day());
        exercise.setEnergy(workout.energy());
        exercise.setMinutes(workout.minutes() == null || workout.minutes() < 0 ? null : workout.minutes());
        exercise.setTime(blankToNull(workout.time()));
        exercise.setName(blankToNull(workout.name()));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static String unit(Sample sample) {
        return blankToNull(sample.unit());
    }

    private static String key(String metric, Date at) {
        return metric + "\n" + at.getTime();
    }

    private static String code(String text, String what) {
        if (text == null || !text.matches(CODE)) {
            throw new IllegalArgumentException("Not a " + what + " code (a-z, 0-9, _): " + text);
        }
        return text;
    }
}
