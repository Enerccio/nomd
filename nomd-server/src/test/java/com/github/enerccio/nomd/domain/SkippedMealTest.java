package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.SkippedMeal;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A meal skipped on purpose, or planned to be. */
class SkippedMealTest extends NomdTestBase {

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private SettingService settingService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private Food food() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("food"));
        food.setKind(FoodKind.FOOD);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        return food;
    }

    @Test
    void theDaySaysWhetherAMealIsPlannedToBeSkippedOrIs() throws Exception {
        login();
        LocalDate today = today();
        diaryDayService.skipMeal(today, "Dinner", true);
        diaryDayService.skipMeal(today, "Breakfast", false);
        // in the order of the groups
        assertThat(diaryDayService.findSkippedMeals(today))
                .containsExactly(new SkippedMeal("Breakfast", false), new SkippedMeal("Dinner", true));
        diaryDayService.skipMeal(today, "Dinner", false);
        assertThat(diaryDayService.findSkippedMeals(today)).contains(new SkippedMeal("Dinner", false));

        // a day to come is only planned, one gone by only skipped
        diaryDayService.skipMeal(today.plusDays(1), "Lunch", false);
        diaryDayService.skipMeal(today.minusDays(1), "Lunch", true);
        assertThat(diaryDayService.findSkippedMeals(today.minusDays(1), today.plusDays(1)))
                .containsEntry(today.minusDays(1), List.of(new SkippedMeal("Lunch", false)))
                .containsEntry(today.plusDays(1), List.of(new SkippedMeal("Lunch", true))).hasSize(3);

        diaryDayService.unskipMeal(today, "Breakfast");
        assertThat(diaryDayService.findSkippedMeals(today)).containsExactly(new SkippedMeal("Dinner", false));
        assertThatThrownBy(() -> diaryDayService.skipMeal(today, "Second lunch", false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void foodLoggedMeansTheMealIsNotSkipped() throws Exception {
        login();
        LocalDate today = today();
        diaryDayService.skipMeal(today, "Lunch", true);
        DiaryEntry entry = diaryService.log(today, food(), 100, null, "Lunch");
        assertThat(diaryDayService.findSkippedMeals(today)).isEmpty();
        assertThatThrownBy(() -> diaryDayService.skipMeal(today, "Lunch", false))
                .isInstanceOf(IllegalArgumentException.class);
        diaryService.delete(entry, false);
        assertThat(diaryDayService.findSkippedMeals(today)).containsExactly(new SkippedMeal("Lunch", true));
    }

    @Test
    void finishingTheDayMakesThePlanASkippedMealAndKeepsIt() throws Exception {
        login();
        LocalDate today = today();
        diaryDayService.skipMeal(today, "Dinner", true);
        diaryDayService.setCompleted(today, true);
        assertThat(diaryDayService.findSkippedMeals(today)).containsExactly(new SkippedMeal("Dinner", false));
        assertThatThrownBy(() -> diaryDayService.unskipMeal(today, "Dinner"))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
    }
}
