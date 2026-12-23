package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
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

/** Calories saved: what a finished day leaves of its budget moves to the next day, once in a row. */
class SavedCaloriesTest extends NomdTestBase {

    private static final double LIMIT = 2000;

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

    private Food food(double energy) throws Exception {
        Food food = new Food();
        food.setName(uniqueName("food"));
        food.setKind(FoodKind.FOOD);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy), null);
        return food;
    }

    private Double budget(LocalDate day) throws Exception {
        return diaryDayService.budget(day, 0, energyProfileService.profile());
    }

    /** Logs in with a limit of 2000 kcal; the user's today. */
    private LocalDate start() throws Exception {
        login();
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), LIMIT);
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private void eat(LocalDate day, double kcal) throws Exception {
        diaryService.log(day, food(kcal), 100, null, null);
    }

    @Test
    void aFinishedDayMovesWhatItLeftToTheNextDay() throws Exception {
        LocalDate today = start();
        eat(today, 1600);
        // not before it is finished
        assertThat(diaryDayService.savingFor(today).available()).isNull();
        assertThatThrownBy(() -> diaryDayService.setSavedEnergy(today, 100))
                .isInstanceOf(DiaryDayService.SavingRefusedException.class);

        diaryDayService.setCompleted(today, true);
        assertThat(diaryDayService.savingFor(today).available()).isCloseTo(400, within(0.01));
        diaryDayService.setSavedEnergy(today, 300);
        assertThat(budget(today)).isCloseTo(2000, within(0.01));
        assertThat(budget(today.plusDays(1))).isCloseTo(2300, within(0.01));
        assertThat(budget(today.plusDays(2))).isCloseTo(2000, within(0.01));
        assertThat(diaryDayService.savingFor(today.plusDays(1)).received()).isCloseTo(300, within(0.01));

        // never more than it left, and taken back with 0
        diaryDayService.setSavedEnergy(today, 5000);
        assertThat(budget(today.plusDays(1))).isCloseTo(2400, within(0.01));
        diaryDayService.setSavedEnergy(today, 0);
        assertThat(budget(today.plusDays(1))).isCloseTo(2000, within(0.01));
    }

    @Test
    void notTwoDaysInARow() throws Exception {
        LocalDate today = start();
        LocalDate yesterday = today.minusDays(1);
        eat(yesterday, 1500);
        eat(today, 1500);
        diaryDayService.setCompleted(yesterday, true);
        diaryDayService.setSavedEnergy(yesterday, 500);
        diaryDayService.setCompleted(today, true);
        // 1000 kcal are left of the raised budget, but the day got calories saved before
        assertThat(diaryDayService.savingFor(today).available()).isNull();
        assertThat(diaryDayService.savingFor(today).blockedBy()).isEqualTo(yesterday);
        assertThatThrownBy(() -> diaryDayService.setSavedEnergy(today, 100))
                .isInstanceOfSatisfying(DiaryDayService.SavingRefusedException.class,
                        e -> assertThat(e.getBlockedBy()).isEqualTo(yesterday));
        // today is finished: what raised its budget stays
        assertThatThrownBy(() -> diaryDayService.setSavedEnergy(yesterday, 0))
                .isInstanceOf(DiaryDayService.SavingRefusedException.class);

        // the other way round: today saved, so yesterday cannot
        diaryDayService.setCompleted(today, false);
        diaryDayService.setSavedEnergy(yesterday, 0);
        diaryDayService.setCompleted(today, true);
        diaryDayService.setSavedEnergy(today, 200);
        diaryDayService.setCompleted(today, false);
        assertThat(diaryDayService.savingFor(yesterday).blockedBy()).isEqualTo(today);
    }

    @Test
    void onlyTodayAndYesterdayWithSomethingLeft() throws Exception {
        LocalDate today = start();
        LocalDate before = today.minusDays(2);
        eat(before, 1000);
        diaryDayService.setCompleted(before, true);
        assertThat(diaryDayService.savingFor(before)).isEqualTo(DiaryDayService.Saving.NONE);
        assertThatThrownBy(() -> diaryDayService.setSavedEnergy(before, 100))
                .isInstanceOf(DiaryDayService.SavingRefusedException.class);
        // over the budget: nothing to save
        eat(today, 2100);
        diaryDayService.setCompleted(today, true);
        assertThat(diaryDayService.savingFor(today).available()).isNull();
        assertThat(diaryDayService.savingFor(today).blockedBy()).isNull();
    }

    @Test
    void aReopenedDaySavesNothingUntilFinishedAndThenWhatItLeaves() throws Exception {
        LocalDate today = start();
        eat(today, 1500);
        diaryDayService.setCompleted(today, true);
        diaryDayService.setSavedEnergy(today, 500);
        diaryDayService.setCompleted(today, false);
        assertThat(budget(today.plusDays(1))).isCloseTo(2000, within(0.01));
        eat(today, 300);
        diaryDayService.setCompleted(today, true);
        assertThat(budget(today.plusDays(1))).isCloseTo(2200, within(0.01));
        // nothing left any more
        diaryDayService.setCompleted(today, false);
        eat(today, 300);
        diaryDayService.setCompleted(today, true);
        assertThat(diaryDayService.savingFor(today).moved()).isZero();
    }

    @Test
    void aCheatMealOnTheNextDayGoesOverTheRaisedBudgetOnly() throws Exception {
        LocalDate today = start();
        LocalDate yesterday = today.minusDays(1);
        eat(yesterday, 1500);
        diaryDayService.setCompleted(yesterday, true);
        diaryDayService.setSavedEnergy(yesterday, 500);
        diaryDayService.setCheat(today, true);
        eat(today, 3200);
        assertThat(diaryDayService.cheatFor(today).over()).isCloseTo(700, within(0.01));
    }
}
