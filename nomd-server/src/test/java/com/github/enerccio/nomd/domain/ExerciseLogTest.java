package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.nomd.domain.exercise.Activity;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Exercise logged from the activities with the weight of the day, and the body's measurements entered by hand. */
class ExerciseLogTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 8, 1);
    private static final ZoneId ZONE = ZoneId.systemDefault();

    @TempDir
    Path folder;

    @Autowired
    private ActivityCatalog activityCatalog;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private ResourceService resourceService;

    @BeforeEach
    void activities() throws Exception {
        // made-up activities in the Compendium's shape
        activityCatalog.setFile(folder.resolve("activities.json"));
        activityCatalog.store(List.of(
                new Activity("90001", "Rowing", 4.0, "Rowing, easy pace"),
                new Activity("90002", "Rowing", 8.0, "Rowing, vigorous pace"),
                new Activity("90003", "Rowing", 6.0, "Rowing, general"),
                new Activity("90010", "Walking", 3.0, "Walking the dog")));
    }

    @AfterEach
    void noActivities() {
        activityCatalog.setFile(null);
    }

    private Date at(LocalDate day, int hour) {
        return Date.from(day.atTime(hour, 0).atZone(ZONE).toInstant());
    }

    @Test
    void activitiesAreGroupedIntoFamiliesWhoseVariantsAreTheEfforts() throws Exception {
        List<ActivityCatalog.Family> families = activityCatalog.families();
        assertThat(families).extracting(ActivityCatalog.Family::name).containsExactly("Rowing", "Walking the dog");
        ActivityCatalog.Family rowing = families.getFirst();
        assertThat(rowing.variants()).extracting(Activity::met).containsExactly(4.0, 6.0, 8.0);
        assertThat(rowing.usual().code()).isEqualTo("90003");
        assertThat(ActivityCatalog.matches(rowing, "row VIGOROUS")).isTrue();
        assertThat(ActivityCatalog.matches(rowing, "dog")).isFalse();
    }

    @Test
    void theEnergyFollowsTheWeightOfTheDay() throws Exception {
        login();
        assertThatThrownBy(() -> exerciseService.log(DAY, "90002", 30, "07:00", null))
                .isInstanceOf(ExerciseService.NoWeightException.class);
        // a weight measured later is used when there is none before
        biometricService.record(Biometric.WEIGHT, 80, "kg", at(DAY.plusDays(5), 8));
        assertThat(biometricService.weightOn(DAY)).isEqualTo(80.0);
        biometricService.record(Biometric.WEIGHT, 70, "kg", at(DAY, 7));
        assertThat(biometricService.weightOn(DAY)).isEqualTo(70.0);
        assertThat(biometricService.weightOn(DAY.plusDays(6))).isEqualTo(80.0);

        Exercise rowing = exerciseService.log(DAY, "90002", 30, "07:30", null);
        // net: (8 − 1) × 70 kg × 0.5 h
        assertThat(rowing.getEnergy()).isCloseTo(245.0, within(1e-9));
        assertThat(rowing.getName()).isEqualTo("Rowing, vigorous pace");
        assertThat(rowing.getWeight()).isEqualTo(70.0);
        assertThat(rowing.getTime()).isEqualTo("07:30");

        Exercise changed = exerciseService.change(rowing, "90001", 60, "08:00", null);
        assertThat(changed.getEnergy()).isCloseTo(3 * 70.0, within(1e-9));
        // a watch's number wins
        assertThat(exerciseService.change(changed, null, 60, "08:00", 400.0).getEnergy()).isEqualTo(400.0);

        Exercise walk = exerciseService.log(DAY, "90010", 45, null, null);
        assertThat(exerciseService.findDays(DAY, DAY)).hasSize(2);
        exerciseService.remove(List.of(walk));
        assertThat(exerciseService.findDays(DAY, DAY)).extracting(Exercise::getActivity).containsExactly("90001");
        assertThatThrownBy(() -> exerciseService.log(DAY, "00000", 10, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aCompletedDayRefusesExercise() throws Exception {
        login();
        LocalDate day = DAY.plusDays(10);
        biometricService.record(Biometric.WEIGHT, 70, "kg", at(day, 7));
        Exercise walk = exerciseService.log(day, "90010", 20, null, null);
        diaryDayService.setCompleted(day, true);
        assertThatThrownBy(() -> exerciseService.log(day, "90010", 20, null, null))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
        assertThatThrownBy(() -> exerciseService.change(walk, null, 30, null, null))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
        assertThatThrownBy(() -> exerciseService.remove(List.of(walk)))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
    }

    @Test
    void aBodyPhotoIsAnImageLinkedToItsMeasurement() throws Exception {
        login();
        LocalDate day = DAY.plusDays(20);
        BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(image, "png", png);
        Biometric photo = biometricService.recordPhoto("front.png", png.toByteArray(), at(day, 9));
        assertThat(photo.getMetric()).isEqualTo(Biometric.BODY_PHOTO);
        assertThat(resourceService.findImage(photo.getPhoto())).isNotNull();
        assertThat(biometricService.findDay(day)).extracting(Biometric::getPhoto).containsExactly(photo.getPhoto());
        assertThatThrownBy(() -> biometricService.recordPhoto("x.png", new byte[]{1, 2, 3}, at(day, 9)))
                .isInstanceOf(IllegalArgumentException.class);

        Biometric waist = biometricService.record(Biometric.WAIST, 80, "cm", at(day, 8));
        assertThat(biometricService.change(waist, 79, at(day, 10)).getValue()).isEqualTo(79.0);
    }
}
