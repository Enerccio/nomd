package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class DiaryTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 15);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.BiometricService biometricService;

    private Food food(FoodKind kind, Map<Nutrient, Double> values, Portion... portions) throws Exception {
        Food food = new Food();
        food.setName(uniqueName("food"));
        food.setKind(kind);
        food.setPortions(List.of(portions));
        food = foodService.save(food);
        foodService.setNutrients(food, values, null);
        return food;
    }

    @Test
    void totalsSumTheDay() throws Exception {
        login();
        Food apple = food(FoodKind.FOOD, Map.of(Nutrient.ENERGY, 52.0, Nutrient.FIBER, 2.4));
        Food bread = food(FoodKind.FOOD, Map.of(Nutrient.ENERGY, 250.0, Nutrient.SODIUM, 500.0),
                new Portion("slice", "1 slice", 40.0));
        Food vitaminD = food(FoodKind.SUPPLEMENT, Map.of(Nutrient.VITAMIN_D, 1000.0), new Portion("tab", "1 tablet", null));

        diaryService.log(DAY, apple, 150, null, "Snacks");
        DiaryEntry slices = diaryService.log(DAY, bread, 2, "slice", "Breakfast");
        diaryService.log(DAY, vitaminD, 2, "tab", null);
        diaryService.log(DAY.plusDays(1), apple, 1000, null, null);

        assertThat(slices.getGrams()).isEqualTo(80.0);
        assertThat(slices.getUnitLabel()).isEqualTo("1 slice");
        assertThat(diaryService.findDay(DAY)).hasSize(3);
        Map<Nutrient, Double> totals = diaryService.totals(DAY, DAY);
        assertThat(totals.get(Nutrient.ENERGY)).isCloseTo(52 * 1.5 + 250 * 0.8, within(1e-9));
        assertThat(totals.get(Nutrient.FIBER)).isCloseTo(2.4 * 1.5, within(1e-9));
        assertThat(totals.get(Nutrient.SODIUM)).isCloseTo(400, within(1e-9));
        assertThat(totals.get(Nutrient.VITAMIN_D)).isCloseTo(2000, within(1e-9));
        assertThat(totals).doesNotContainKey(Nutrient.PROTEIN);

        // the last amount is remembered as the suggestion
        assertThat(foodService.find(bread).getLastAmount()).isEqualTo(2.0);
        assertThat(foodService.find(bread).getLastPortion()).isEqualTo("slice");
    }

    @Test
    void aTotalAFoodLacksCountsFromItsParts() throws Exception {
        login();
        // salmon gives omega-3 itself (and less than its parts: it stays), the capsule only its parts
        Food salmon = food(FoodKind.FOOD, Map.of(Nutrient.OMEGA_3, 2.0, Nutrient.ALA, 0.1, Nutrient.EPA, 1.0,
                Nutrient.DHA, 1.5));
        Food capsule = food(FoodKind.SUPPLEMENT, Map.of(Nutrient.ALA, 0.15, Nutrient.EPA, 0.072, Nutrient.DHA, 0.048,
                Nutrient.LA, 0.19), new Portion("cap", "1 capsule", null));
        diaryService.log(DAY, salmon, 100, null, null);
        diaryService.log(DAY, capsule, 2, "cap", null);

        Map<Nutrient, Double> totals = diaryService.totals(DAY, DAY);
        assertThat(totals.get(Nutrient.OMEGA_3)).isCloseTo(2.0 + 2 * 0.27, within(1e-9));
        assertThat(totals.get(Nutrient.ALA)).isCloseTo(0.1 + 0.3, within(1e-9));
        assertThat(totals.get(Nutrient.OMEGA_6)).isCloseTo(0.38, within(1e-9));
        // polyunsaturated from the omega-3 and omega-6 each food has, counted or given
        assertThat(totals.get(Nutrient.POLYUNSATURATED)).isCloseTo(2.0 + 2 * 0.27 + 0.38, within(1e-9));
        assertThat(diaryService.findDay(DAY)).allSatisfy(entry ->
                assertThat(foodService.getEntryNutrients(entry)).containsKey(Nutrient.OMEGA_3));
        // the food keeps what it was given
        assertThat(foodService.getNutrients(capsule)).doesNotContainKey(Nutrient.OMEGA_3);
    }

    @Test
    void deletedFoodsStillCount() throws Exception {
        login();
        Food food = food(FoodKind.FOOD, Map.of(Nutrient.PROTEIN, 20.0));
        diaryService.log(DAY, food, 100, null, null);
        foodService.delete(food, false);
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.PROTEIN)).isCloseTo(20, within(1e-9));
    }

    @Test
    void otherUsersDiariesAreSeparate() throws Exception {
        login();
        Food food = food(FoodKind.FOOD, Map.of(Nutrient.ENERGY, 100.0));
        diaryService.log(DAY, food, 100, null, null);
        login();
        assertThat(diaryService.findDay(DAY)).isEmpty();
        assertThat(diaryService.totals(DAY, DAY)).isEmpty();
    }

    @Test
    void completedDays() throws Exception {
        login();
        dayService.setCompleted(DAY, true);
        dayService.setNote(DAY.plusDays(1), "travel");
        assertThat(dayService.findCompletedDays(DAY.minusDays(3), DAY.plusDays(3))).containsExactly(DAY);
        assertThat(dayService.findDay(DAY.plusDays(1)).getNote()).isEqualTo("travel");
        assertThat(dayService.findDay(DAY.plusDays(1)).isCompleted()).isFalse();
    }

    @Test
    void waterIsKeptByDayAgainstARecommendedGoal() throws Exception {
        login();
        DiaryDayService.Water empty = dayService.water(DAY);
        assertThat(empty.amount()).isZero();
        assertThat(empty.goal().automatic()).isTrue();
        assertThat(empty.glass()).isEqualTo(250);

        dayService.addWater(DAY, 250);
        dayService.addWater(DAY, 250);
        assertThat(dayService.water(DAY).amount()).isEqualTo(500);
        // taking off never goes below nothing
        assertThat(dayService.addWater(DAY, -2000).amount()).isZero();
        assertThat(dayService.setWater(DAY, 1800).amount()).isEqualTo(1800);
        dayService.setWater(DAY.plusDays(2), 700);
        assertThat(dayService.findWater(DAY.minusDays(1), DAY.plusDays(3))).containsOnly(
                java.util.Map.entry(DAY, 1800.0), java.util.Map.entry(DAY.plusDays(2), 700.0));
        assertThatThrownBy(() -> dayService.setWater(DAY, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> dayService.setWater(DAY, 1e6)).isInstanceOf(IllegalArgumentException.class);

        // water is a day's own; a note or finishing keeps it, and the goal follows a weight measured
        dayService.setNote(DAY, "hot day");
        assertThat(dayService.water(DAY).amount()).isEqualTo(1800);
        biometricService.record(com.github.enerccio.nomd.domain.model.impl.Biometric.WEIGHT, 80, "kg",
                java.util.Date.from(DAY.atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant()));
        assertThat(dayService.water(DAY).goal().amount()).isEqualTo(2650);
        assertThat(dayService.water(DAY).goal().source()).isEqualTo(com.github.enerccio.nomd.domain.model.WaterTargets.Source.WEIGHT);

        // a finished day refuses it, a reopened day takes it again; another user has none
        dayService.setCompleted(DAY, true);
        assertThatThrownBy(() -> dayService.addWater(DAY, 250)).isInstanceOf(DiaryEntryService.DayCompletedException.class);
        assertThat(dayService.water(DAY).amount()).isEqualTo(1800);
        dayService.setCompleted(DAY, false);
        assertThat(dayService.addWater(DAY, 250).amount()).isEqualTo(2050);
        login();
        assertThat(dayService.water(DAY).amount()).isZero();
    }

    @Test
    void dayBoundary() {
        UserSetting setting = new UserSetting();
        assertThat(setting.dayOf(LocalDateTime.of(DAY, LocalTime.of(1, 30)))).isEqualTo(DAY.minusDays(1));
        assertThat(setting.dayOf(LocalDateTime.of(DAY, LocalTime.of(4, 0)))).isEqualTo(DAY);
        setting.setDayStart(LocalTime.MIDNIGHT);
        assertThat(setting.dayOf(LocalDateTime.of(DAY, LocalTime.of(1, 30)))).isEqualTo(DAY);
    }
}
