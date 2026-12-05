package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The start of the tracking: nothing dated before it is read, the user changes nothing there, the program's own
 * follow-ups still reach it, and an export, an import or a health sync see everything.
 */
class TrackingStartTest extends NomdTestBase {

    private static final LocalDate OLD = LocalDate.of(2026, 3, 10);
    private static final LocalDate START = LocalDate.of(2026, 6, 1);
    private static final LocalDate NEW = LocalDate.of(2026, 6, 5);

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DataTransferService transferService;

    @Autowired
    private TrackingStartService trackingStart;

    private void start(LocalDate day) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setTrackingStart(day);
        settingService.save(setting);
    }

    private Food bread() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("bread"));
        food.setPortions(List.of(new Portion("slice", "1 slice", 40.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 250.0), null);
        return food;
    }

    @Test
    void nothingBeforeTheStartIsShownButItIsKept() throws Exception {
        login();
        Food bread = bread();
        diaryService.log(OLD, bread, 2, "slice", null);
        diaryService.log(NEW, bread, 1, "slice", null);
        dayService.setWater(OLD, 800);
        dayService.setNote(OLD, "an old note");
        biometricService.record(Biometric.WEIGHT, 120, "kg", TrackingStartService.midnight(OLD));
        biometricService.record(Biometric.BLOOD_PRESSURE_SYSTOLIC, 130, "mmHg", TrackingStartService.midnight(OLD));

        start(START);

        assertThat(diaryService.findDays(OLD, NEW)).extracting(DiaryEntry::getDay).containsOnly(NEW);
        assertThat(diaryService.findDay(OLD)).isEmpty();
        assertThat(diaryService.findLoggedDays(OLD, NEW)).containsExactly(NEW);
        assertThat(diaryService.totals(OLD, NEW).get(Nutrient.ENERGY)).isEqualTo(100.0);
        assertThat(dayService.findDay(OLD)).isNull();
        assertThat(dayService.water(OLD).amount()).isZero();
        assertThat(dayService.findWater(OLD, NEW)).isEmpty();
        assertThat(biometricService.findDay(OLD)).isEmpty();
        assertThat(biometricService.latest(Biometric.WEIGHT, TrackingStartService.midnight(NEW))).isNull();
        assertThat(biometricService.weightOn(NEW)).isNull();
        assertThat(statisticsService.firstDay()).isEqualTo(START);
        assertThat(statisticsService.metrics()).doesNotContain(Biometric.BLOOD_PRESSURE_SYSTOLIC);
        assertThat(statisticsService.streaks(NEW).logged()).isEqualTo(1);

        // without a start everything is there again
        start(null);
        assertThat(diaryService.findDays(OLD, NEW)).hasSize(2);
        assertThat(dayService.findDay(OLD).getNote()).isEqualTo("an old note");
        assertThat(biometricService.weightOn(NEW)).isEqualTo(120.0);
    }

    @Test
    void theUserChangesNothingBeforeTheStart() throws Exception {
        login();
        Food bread = bread();
        DiaryEntry old = diaryService.log(OLD, bread, 2, "slice", null);
        start(START);

        assertThatThrownBy(() -> diaryService.log(OLD, bread, 1, "slice", null))
                .isInstanceOf(TrackingStartService.BeforeStartException.class)
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
        assertThatThrownBy(() -> diaryService.change(old, 3, "slice", null))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        assertThatThrownBy(() -> diaryService.remove(List.of(old)))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        assertThatThrownBy(() -> diaryService.copy(List.of(diaryService.log(NEW, bread, 1, "slice", null)), OLD, null))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        assertThatThrownBy(() -> dayService.setWater(OLD, 250))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        assertThatThrownBy(() -> dayService.setNote(OLD, "late"))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        assertThatThrownBy(() -> dayService.setCompleted(OLD, true))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        assertThatThrownBy(() -> biometricService.record(Biometric.WEIGHT, 100, "kg", TrackingStartService.midnight(OLD)))
                .isInstanceOf(TrackingStartService.BeforeStartException.class);
        // the start itself is open
        assertThat(diaryService.log(START, bread, 1, "slice", null).getDay()).isEqualTo(START);
    }

    @Test
    void theProgramsFollowUpsStillReachTheOldEntries() throws Exception {
        login();
        Food bread = bread();
        DiaryEntry old = diaryService.log(OLD, bread, 2, "slice", null);
        start(START);

        // the slice weighs more now: the old entry follows its portion, as an entry after the start would
        Food edited = foodService.find(bread.getId());
        edited.setPortions(List.of(new Portion("slice", "1 slice", 50.0)));
        assertThat(foodEditService.save(edited, null).entriesUpdated()).isEqualTo(1);

        start(null);
        assertThat(diaryService.find(old.getId()).getGrams()).isEqualTo(100.0);
    }

    @Test
    void anExportAndAnImportSeeEverything() throws Exception {
        login();
        Food bread = bread();
        diaryService.log(OLD, bread, 2, "slice", null);
        start(START);

        String json = transferService.exportData();
        assertThat(json).contains(OLD.toString());

        // read back as another user with the same start: kept, still hidden
        login();
        start(START);
        transferService.importData(json);
        assertThat(diaryService.findDays(OLD, NEW)).isEmpty();
        assertThat(trackingStart.everything(() -> diaryService.findDays(OLD, NEW))).hasSize(1);
    }
}
