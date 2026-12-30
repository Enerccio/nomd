package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** A holiday: the day's limit is what the user burns in a day, so they maintain. */
class HolidayTest extends NomdTestBase {

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private SettingService settingService;

    /** A basal rate of 1500 kcal with the activity level and the limit; the user's today. */
    private LocalDate start(ActivityLevel level, Double limit) throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setBmrFormula(BmrFormula.CUSTOM);
        setting.setCustomBmr(1500.0);
        setting.setActivityLevel(level);
        energyProfileService.save(setting, limit);
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private Double budget(LocalDate day, double burned) throws Exception {
        return diaryDayService.budget(day, burned, energyProfileService.profile());
    }

    private void eat(LocalDate day, double kcal) throws Exception {
        Food food = new Food();
        food.setName(uniqueName("food"));
        food.setKind(FoodKind.FOOD);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal), null);
        diaryService.log(day, food, 100, null, null);
    }

    @Test
    void aHolidayRaisesTheLimitToWhatIsBurnedOnThatDayOnly() throws Exception {
        LocalDate today = start(ActivityLevel.SEDENTARY, 1300.0);
        double tdee = 1500 * ActivityLevel.SEDENTARY.getFactor();
        assertThat(budget(today, 0)).isEqualTo(1300);
        assertThat(diaryDayService.limitOn(today, 0, energyProfileService.profile()).raise()).isCloseTo(tdee - 1300, within(1e-6));

        diaryDayService.setHoliday(today, true);
        assertThat(budget(today, 0)).isCloseTo(tdee, within(1e-6));
        // sedentary counts no exercise: it is eaten back on top, as on other days
        assertThat(budget(today, 200)).isCloseTo(tdee + 200, within(1e-6));
        assertThat(budget(today.plusDays(1), 0)).isEqualTo(1300);

        diaryDayService.setHoliday(today, false);
        assertThat(budget(today, 0)).isEqualTo(1300);
    }

    @Test
    void anActivityLevelThatCountsExerciseIsNotRaisedByItAgain() throws Exception {
        ActivityLevel active = java.util.Arrays.stream(ActivityLevel.values())
                .max(java.util.Comparator.comparingDouble(ActivityLevel::getFactor)).orElseThrow();
        LocalDate today = start(active, 1300.0);
        diaryDayService.setHoliday(today, true);
        assertThat(budget(today, 200)).isCloseTo(1500 * active.getFactor(), within(1e-6));
        // more exercise than the level counts: the usual budget is higher, and a holiday never lowers it
        assertThat(budget(today, 5000)).isEqualTo(6300);
    }

    @Test
    void aHolidayNeverLowersALimitAndNeedsOne() throws Exception {
        LocalDate today = start(ActivityLevel.SEDENTARY, 3000.0);
        diaryDayService.setHoliday(today, true);
        assertThat(budget(today, 0)).isEqualTo(3000);
        assertThat(diaryDayService.limitOn(today, 0, energyProfileService.profile()).holidayRaises()).isFalse();
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), null);
        assertThat(budget(today, 0)).isNull();
        assertThat(diaryDayService.limitOn(today, 0, energyProfileService.profile()).raise()).isNull();
    }

    @Test
    void aHolidayPaysNothingOfACheatMeal() throws Exception {
        LocalDate today = start(ActivityLevel.SEDENTARY, 1300.0);
        diaryDayService.setCheat(today, true);
        eat(today, 1900);
        assertThat(budget(today.plusDays(1), 0)).isCloseTo(1300 - 600 / 7.0, within(1e-6));
        diaryDayService.setHoliday(today.plusDays(1), true);
        assertThat(diaryDayService.cheatDeficit(today.plusDays(1))).isZero();
        assertThat(budget(today.plusDays(1), 0)).isCloseTo(1500 * ActivityLevel.SEDENTARY.getFactor(), within(1e-6));
        // the six other days pay it all
        assertThat(budget(today.plusDays(2), 0)).isCloseTo(1200, within(1e-6));
        assertThat(diaryDayService.cheatFor(today).perDay()).isCloseTo(100, within(1e-6));
        assertThat(diaryDayService.cheatFor(today).remaining(today.plusDays(7))).isZero();
    }

    @Test
    void aFinishedDayKeepsItsHoliday() throws Exception {
        LocalDate today = start(ActivityLevel.SEDENTARY, 1300.0);
        diaryDayService.setCompleted(today, true);
        assertThatThrownBy(() -> diaryDayService.setHoliday(today, true))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
    }
}
