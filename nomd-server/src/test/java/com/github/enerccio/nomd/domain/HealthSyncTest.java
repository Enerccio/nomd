package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.HealthSyncService;
import com.github.enerccio.nomd.domain.service.HealthSyncService.Sample;
import com.github.enerccio.nomd.domain.service.HealthSyncService.Workout;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static com.github.enerccio.nomd.domain.service.HealthSyncService.APPLE_HEALTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The window of a health store's sync: what is added, changed and removed, and what is never touched. */
class HealthSyncTest extends NomdTestBase {

    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

    @Autowired
    private HealthSyncService healthSyncService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private DiaryDayService dayService;

    @BeforeEach
    void user() throws Exception {
        loginAs(createUser(uniqueName("health"), DEFAULT_PASSWORD, false));
    }

    private static Date at(LocalDate day, int hour) {
        return Date.from(LocalDateTime.of(day, java.time.LocalTime.of(hour, 0)).atZone(ZoneId.systemDefault()).toInstant());
    }

    private Date from() {
        return at(MONDAY, 0);
    }

    private Date to() {
        return at(MONDAY.plusDays(2), 0);
    }

    private List<Biometric> weights() throws Exception {
        return biometricService.findRange(Biometric.WEIGHT, from(), to()).stream().filter(b -> !b.isDeleted()).toList();
    }

    @Test
    void measurementsOfTheWindowBecomeTheStoresAndOthersStay() throws Exception {
        Biometric typed = biometricService.record(Biometric.WEIGHT, 80, "kg", at(MONDAY, 7));
        List<String> metrics = List.of(Biometric.WEIGHT, Biometric.AVERAGE_HEART_RATE);

        HealthSyncService.Result first = healthSyncService.syncBiometrics(APPLE_HEALTH, from(), to(), metrics, List.of(
                new Sample(Biometric.WEIGHT, 79.5, "kg", at(MONDAY, 8)),
                new Sample(Biometric.WEIGHT, 79.1, "kg", at(MONDAY.plusDays(1), 8)),
                new Sample(Biometric.AVERAGE_HEART_RATE, 64, "bpm", at(MONDAY, 0))));
        assertThat(first).isEqualTo(new HealthSyncService.Result(3, 0, 0, 0));
        assertThat(weights()).hasSize(3);

        // the same again: nothing; then Tuesday's weight changed and Monday's deleted in the store
        assertThat(healthSyncService.syncBiometrics(APPLE_HEALTH, from(), to(), metrics, List.of(
                new Sample(Biometric.WEIGHT, 79.5, "kg", at(MONDAY, 8)),
                new Sample(Biometric.WEIGHT, 79.1, "kg", at(MONDAY.plusDays(1), 8)),
                new Sample(Biometric.AVERAGE_HEART_RATE, 64, "bpm", at(MONDAY, 0)))))
                .isEqualTo(new HealthSyncService.Result(0, 0, 0, 0));
        HealthSyncService.Result second = healthSyncService.syncBiometrics(APPLE_HEALTH, from(), to(),
                List.of(Biometric.WEIGHT), List.of(new Sample(Biometric.WEIGHT, 78.9, "kg", at(MONDAY.plusDays(1), 8))));

        assertThat(second).isEqualTo(new HealthSyncService.Result(0, 1, 1, 0));
        assertThat(weights()).extracting(Biometric::getValue).containsExactlyInAnyOrder(80.0, 78.9);
        assertThat(weights()).filteredOn(b -> b.getUuid().equals(typed.getUuid())).hasSize(1);
        // the heart rate was not in the second sync's metrics: it stays
        assertThat(biometricService.findRange(Biometric.AVERAGE_HEART_RATE, from(), to())).hasSize(1);
    }

    @Test
    void workoutsOfTheDaysBecomeTheStoresButNotOnCompletedDays() throws Exception {
        LocalDate tuesday = MONDAY.plusDays(1);
        HealthSyncService.Result first = healthSyncService.syncWorkouts(APPLE_HEALTH, MONDAY, tuesday, List.of(
                new Workout("A", MONDAY, "07:30", "Running", 30.0, 300),
                new Workout("B", tuesday, "18:00", "Cycling", 60.0, 500)));
        assertThat(first).isEqualTo(new HealthSyncService.Result(2, 0, 0, 0));
        List<Exercise> logged = exerciseService.findDays(MONDAY, tuesday);
        assertThat(logged).extracting(Exercise::getName).containsExactly("Running", "Cycling");
        assertThat(logged.getFirst().getOrigin()).isEqualTo(APPLE_HEALTH + ":A");

        dayService.setCompleted(tuesday, true);
        // A runs longer, B is gone from the store, C is new on the completed Tuesday
        HealthSyncService.Result second = healthSyncService.syncWorkouts(APPLE_HEALTH, MONDAY, tuesday, List.of(
                new Workout("A", MONDAY, "07:30", "Running", 40.0, 380),
                new Workout("C", tuesday, "20:00", "Walking", 20.0, 80)));

        assertThat(second).isEqualTo(new HealthSyncService.Result(0, 1, 0, 2));
        assertThat(exerciseService.findDays(MONDAY, tuesday).stream().filter(e -> !e.isDeleted()))
                .extracting(Exercise::getName, Exercise::getEnergy)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("Running", 380.0),
                        org.assertj.core.groups.Tuple.tuple("Cycling", 500.0));
    }

    @Test
    void wrongSyncsAreRefused() {
        assertThatThrownBy(() -> healthSyncService.syncBiometrics("Apple Health", from(), to(), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> healthSyncService.syncBiometrics(APPLE_HEALTH, from(), to(), List.of(Biometric.WEIGHT),
                List.of(new Sample(Biometric.WEIGHT, 80, "kg", at(MONDAY.plusDays(5), 8)))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> healthSyncService.syncBiometrics(APPLE_HEALTH, from(), to(), List.of(Biometric.WEIGHT),
                List.of(new Sample(Biometric.HEART_RATE, 60, "bpm", at(MONDAY, 8)))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> healthSyncService.syncWorkouts(APPLE_HEALTH, MONDAY, MONDAY,
                List.of(new Workout(" ", MONDAY, null, null, null, 10))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
