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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** A cheat meal: what its day eats over the budget comes off the seven days after it; one at a time. */
class CheatMealTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 10);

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

    @Test
    void whatTheCheatMealEatsOverItsBudgetComesOffTheNextSevenDays() throws Exception {
        login();
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), 2000.0);
        // 2700 kcal on the cheat meal's day: 700 over
        diaryService.log(DAY, food(300), 900, null, null);
        diaryDayService.setCheat(DAY, true);

        DiaryDayService.Cheat cheat = diaryDayService.cheatFor(DAY);
        assertThat(cheat.day()).isEqualTo(DAY);
        assertThat(cheat.over()).isCloseTo(700, within(0.01));
        assertThat(cheat.perDay()).isCloseTo(100, within(0.01));
        assertThat(cheat.until()).isEqualTo(DAY.plusDays(7));
        // its own day keeps the whole budget; the seven after it have 100 kcal less, the eighth all again
        assertThat(budget(DAY)).isCloseTo(2000, within(0.01));
        assertThat(budget(DAY.plusDays(1))).isCloseTo(1900, within(0.01));
        assertThat(budget(DAY.plusDays(7))).isCloseTo(1900, within(0.01));
        assertThat(budget(DAY.plusDays(8))).isCloseTo(2000, within(0.01));
        assertThat(budget(DAY.minusDays(1))).isCloseTo(2000, within(0.01));
        assertThat(diaryDayService.cheatFor(DAY.plusDays(3)).day()).isEqualTo(DAY);
        assertThat(diaryDayService.cheatFor(DAY.plusDays(8))).isNull();

        // more eaten that day: more taken off
        diaryService.log(DAY, food(100), 700, null, null);
        assertThat(diaryDayService.cheatDeficit(DAY.plusDays(2))).isCloseTo(200, within(0.01));

        // taken back: the budgets are whole again
        diaryDayService.setCheat(DAY, false);
        assertThat(diaryDayService.cheatFor(DAY.plusDays(1))).isNull();
        assertThat(budget(DAY.plusDays(1))).isCloseTo(2000, within(0.01));
    }

    @Test
    void aCheatMealUnderTheBudgetTakesNothingOff() throws Exception {
        login();
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), 2000.0);
        diaryService.log(DAY, food(100), 500, null, null);
        diaryDayService.setCheat(DAY, true);
        assertThat(diaryDayService.cheatFor(DAY).over()).isZero();
        assertThat(budget(DAY.plusDays(1))).isCloseTo(2000, within(0.01));
    }

    @Test
    void onlyOneCheatMealWithinSevenDays() throws Exception {
        login();
        diaryDayService.setCheat(DAY, true);
        assertThat(diaryDayService.cheatNear(DAY)).isNull();
        assertThat(diaryDayService.cheatNear(DAY.plusDays(7))).isEqualTo(DAY);
        assertThat(diaryDayService.cheatNear(DAY.minusDays(7))).isEqualTo(DAY);
        assertThat(diaryDayService.cheatNear(DAY.plusDays(8))).isNull();
        assertThatThrownBy(() -> diaryDayService.setCheat(DAY.plusDays(3), true))
                .isInstanceOf(DiaryDayService.CheatActiveException.class);
        assertThatThrownBy(() -> diaryDayService.setCheat(DAY.minusDays(2), true))
                .isInstanceOf(DiaryDayService.CheatActiveException.class);
        diaryDayService.setCheat(DAY.plusDays(8), true);
        assertThat(diaryDayService.findDay(DAY.plusDays(8)).isCheat()).isTrue();
    }

    @Test
    void repayingEarlyLowersTheDaysAfterAndEndsTheDebtSooner() throws Exception {
        login();
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), 2000.0);
        diaryService.log(DAY, food(300), 900, null, null);
        diaryDayService.setCheat(DAY, true);

        // 200 more on the first day: 300 off it, the 400 left shared by the six days after
        diaryDayService.setCheatRepay(DAY.plusDays(1), 200);
        DiaryDayService.Cheat cheat = diaryDayService.cheatFor(DAY.plusDays(1));
        assertThat(cheat.deficit(DAY.plusDays(1))).isCloseTo(300, within(0.01));
        assertThat(cheat.repaid(DAY.plusDays(1))).isCloseTo(200, within(0.01));
        assertThat(cheat.remaining(DAY.plusDays(1))).isCloseTo(400, within(0.01));
        assertThat(budget(DAY.plusDays(2))).isCloseTo(2000 - 400 / 6.0, within(0.01));
        // another cheat meal waits while the debt is not paid off
        assertThatThrownBy(() -> diaryDayService.setCheat(DAY.plusDays(3), true))
                .isInstanceOf(DiaryDayService.CheatActiveException.class);

        // all of the rest on the second day (more than is left counts as all of it): paid off
        diaryDayService.setCheatRepay(DAY.plusDays(2), 5000);
        cheat = diaryDayService.cheatFor(DAY.plusDays(2));
        assertThat(cheat.deficit(DAY.plusDays(2))).isCloseTo(400, within(0.01));
        assertThat(cheat.remaining(DAY.plusDays(2))).isZero();
        assertThat(cheat.until()).isEqualTo(DAY.plusDays(2));
        assertThat(budget(DAY.plusDays(3))).isCloseTo(2000, within(0.01));
        // so a new cheat meal may come right after it
        assertThat(diaryDayService.cheatNear(DAY.plusDays(3))).isNull();
        diaryDayService.setCheat(DAY.plusDays(3), true);
        assertThat(diaryDayService.cheatFor(DAY.plusDays(4)).day()).isEqualTo(DAY.plusDays(3));
    }

    @Test
    void onlyADayAfterACheatMealRepays() throws Exception {
        login();
        assertThatThrownBy(() -> diaryDayService.setCheatRepay(DAY, 100))
                .isInstanceOf(DiaryDayService.NoCheatDebtException.class);
        diaryDayService.setCheat(DAY, true);
        assertThatThrownBy(() -> diaryDayService.setCheatRepay(DAY, 100))
                .isInstanceOf(DiaryDayService.NoCheatDebtException.class);
        assertThatThrownBy(() -> diaryDayService.setCheatRepay(DAY.plusDays(1), -1))
                .isInstanceOf(IllegalArgumentException.class);
        diaryDayService.setCheatRepay(DAY.plusDays(1), 100);
        // taking the cheat meal back takes back what was repaid of it
        diaryDayService.setCheat(DAY, false);
        assertThat(diaryDayService.findDay(DAY.plusDays(1)).getCheatRepay()).isZero();
    }

    @Test
    void aFinishedDayIsNotChanged() throws Exception {
        login();
        diaryDayService.setCompleted(DAY, true);
        assertThatThrownBy(() -> diaryDayService.setCheat(DAY, true))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
    }
}
