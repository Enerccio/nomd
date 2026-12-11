package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.github.enerccio.nomd.ui.components.stats.StatRange;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The diary over time: the nutrients by day, measurements by day, the first day, the streaks, the ranges. */
class StatisticsTest extends NomdTestBase {

    private static final LocalDate TODAY = LocalDate.of(2026, 7, 15);

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private NutrientTargetService targetService;

    private Food food(String name, Map<Nutrient, Double> values, Portion... portions) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(List.of(portions));
        food = foodService.save(food);
        foodService.setNutrients(food, values, null);
        return food;
    }

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private SettingService settingService;

    @Test
    void withoutTargetsTheMacronutrientsOfTheDailyLimitAreTheMinimums() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setAge(30, LocalDate.now());
        setting.setSex(Sex.MALE);
        setting.setHeight(180.0);
        setting.setBmrFormula(BmrFormula.MIFFLIN_ST_JEOR);
        setting.setAutomaticCalories(true);
        setting.setCalorieChange(500.0);
        setting.setTargetWeight(75.0);
        setting.setMacrosAutomatic(true);
        energyProfileService.save(setting, null);
        energyProfileService.enterWeight(80, null);
        assertThat(energyProfileService.profile().limit()).isCloseTo(1280, within(1e-9));
        Food oats = food("oats", Map.of(Nutrient.PROTEIN, 13.0, Nutrient.FIBER, 10.0, Nutrient.CARBS, 60.0,
                Nutrient.FAT, 7.0));
        for (int back = 1; back <= 3; back++) {
            diaryService.log(TODAY.minusDays(back), oats, 100, null, null);
            diaryDayService.setCompleted(TODAY.minusDays(back), true);
        }

        // where the diary warns below: protein 15 % of the limit, fiber 14 g a 1000 kcal (and carbohydrates, fat)
        Map<Nutrient, StatisticsService.Gap> gaps = new java.util.EnumMap<>(Nutrient.class);
        statisticsService.gaps(TODAY, 7).gaps().forEach(gap -> gaps.put(gap.nutrient(), gap));
        assertThat(gaps.get(Nutrient.PROTEIN).minimum()).isCloseTo(1280 * 0.15 / 4, within(1e-9));
        assertThat(gaps.get(Nutrient.FIBER).minimum()).isCloseTo(1280 / 1000.0 * 14, within(1e-9));
        assertThat(gaps.get(Nutrient.PROTEIN).suggestions()).extracting(s -> s.food().getId())
                .containsExactly(oats.getId());

        // the user's own target wins
        targetService.setTarget(Nutrient.FIBER, 5.0, null, null);
        assertThat(statisticsService.gaps(TODAY, 7).gaps()).extracting(StatisticsService.Gap::nutrient)
                .doesNotContain(Nutrient.FIBER).contains(Nutrient.PROTEIN);
    }

    @Test
    void aNutrientBelowItsMinimumOnTheFinishedDaysIsAGapWithTheFoodsTheUserEats() throws Exception {
        login();
        targetService.setTarget(Nutrient.MAGNESIUM, 400.0, null, null);
        targetService.setTarget(Nutrient.VITAMIN_C, 90.0, null, null);
        targetService.setTarget(Nutrient.PROTEIN, 5.0, null, null);
        Food oats = food("oats", Map.of(Nutrient.MAGNESIUM, 130.0, Nutrient.PROTEIN, 13.0));
        Food bread = food("rye bread", Map.of(Nutrient.MAGNESIUM, 40.0), new Portion("slice", "1 slice", 30.0));
        Food spinach = food("spinach", Map.of(Nutrient.MAGNESIUM, 80.0, Nutrient.VITAMIN_C, 28.0));
        for (int back = 1; back <= 4; back++) {
            diaryService.log(TODAY.minusDays(back), oats, 40, null, null);
            diaryService.log(TODAY.minusDays(back), bread, 2, "slice", null);
            diaryDayService.setCompleted(TODAY.minusDays(back), true);
        }
        // a day not finished counts for what the user eats, not for the averages
        diaryService.log(TODAY, spinach, 500, null, null);

        StatisticsService.Gaps result = statisticsService.gaps(TODAY, 7);

        assertThat(result.finishedDays()).isEqualTo(4);
        // the lowest share first; protein reached its minimum
        assertThat(result.gaps()).extracting(StatisticsService.Gap::nutrient)
                .containsExactly(Nutrient.VITAMIN_C, Nutrient.MAGNESIUM);
        StatisticsService.Gap magnesium = result.gaps().get(1);
        assertThat(magnesium.average()).isCloseTo(52 + 24, within(1e-9));
        assertThat(magnesium.minimum()).isEqualTo(400);
        // by what the usual amount gives and how often it is eaten
        assertThat(magnesium.suggestions()).extracting(s -> s.food().getId())
                .containsExactly(spinach.getId(), oats.getId(), bread.getId());
        StatisticsService.Suggestion usualBread = magnesium.suggestions().get(2);
        assertThat(usualBread.usual().amount()).isEqualTo(2);
        assertThat(usualBread.usual().portion()).isEqualTo("1 slice");
        assertThat(usualBread.amount()).isCloseTo(24, within(1e-9));
        assertThat(usualBread.days()).isEqualTo(4);
        assertThat(magnesium.suggestions().get(1).usual().grams()).isEqualTo(40.0);
        assertThat(result.gaps().getFirst().suggestions()).extracting(s -> s.food().getId())
                .containsExactly(spinach.getId());

        // where the magnesium came from, the most first
        List<StatisticsService.Source> sources = statisticsService.sources(Nutrient.MAGNESIUM, TODAY.minusDays(6), TODAY);
        assertThat(sources).extracting(s -> s.food().getId()).containsExactly(spinach.getId(), oats.getId(),
                bread.getId());
        assertThat(sources.getFirst().amount()).isCloseTo(400, within(1e-9));
        assertThat(sources.getFirst().share()).isCloseTo(400 / (400 + 4 * 76.0), within(1e-9));

        // too few finished days: no gaps
        assertThat(statisticsService.gaps(TODAY.minusDays(3), 2).gaps()).isEmpty();
    }

    private Food food(double energy, double protein, double fat) throws Exception {
        Food food = new Food();
        food.setName(uniqueName("oats"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.PROTEIN, protein, Nutrient.FAT, fat),
                null);
        return food;
    }

    private static Date at(LocalDate day, int hour) {
        return Date.from(day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant());
    }

    @Test
    void eachDayHasItsOwnSumsOfTheNutrientsAsked() throws Exception {
        login();
        Food oats = food(380, 13, 7);
        diaryService.log(TODAY.minusDays(2), oats, 100, null, null);
        diaryService.log(TODAY.minusDays(2), oats, 50, null, null);
        diaryService.log(TODAY, oats, 200, null, null);

        Map<LocalDate, Map<Nutrient, Double>> days = statisticsService.nutrientsByDay(TODAY.minusDays(3), TODAY,
                List.of(Nutrient.ENERGY, Nutrient.PROTEIN));

        assertThat(days).containsOnlyKeys(TODAY.minusDays(2), TODAY);
        assertThat(days.get(TODAY.minusDays(2)).get(Nutrient.ENERGY)).isCloseTo(570, within(0.01));
        assertThat(days.get(TODAY).get(Nutrient.PROTEIN)).isCloseTo(26, within(0.01));
        // only what was asked
        assertThat(days.get(TODAY)).doesNotContainKey(Nutrient.FAT);
        // a logged day without values of what was asked is there, empty
        assertThat(statisticsService.nutrientsByDay(TODAY, TODAY, List.of(Nutrient.VITAMIN_C)).get(TODAY)).isEmpty();
    }

    @Test
    void aTotalAFoodLacksIsCountedFromItsPartsWhenOnlyTheTotalIsAsked() throws Exception {
        login();
        Food flax = food("flax seeds", Map.of(Nutrient.ENERGY, 500.0, Nutrient.ALA, 22.0,
                Nutrient.FIBER_SOLUBLE, 7.0, Nutrient.FIBER_INSOLUBLE, 20.0));
        diaryService.log(TODAY, flax, 10, null, null);

        Map<Nutrient, Double> today = statisticsService.nutrientsByDay(TODAY, TODAY,
                List.of(Nutrient.OMEGA_3, Nutrient.FIBER)).get(TODAY);
        assertThat(today.get(Nutrient.OMEGA_3)).isCloseTo(2.2, within(1e-9));
        assertThat(today.get(Nutrient.FIBER)).isCloseTo(2.7, within(1e-9));
        // only what was asked, not the parts
        assertThat(today).containsOnlyKeys(Nutrient.OMEGA_3, Nutrient.FIBER);
    }

    @Test
    void aMeasurementByDayIsTheLastOfTheDayAndTheFirstDayIsTheEarliestDataOfAnyKind() throws Exception {
        login();
        assertThat(statisticsService.firstDay()).isNull();
        biometricService.record(Biometric.WEIGHT, 80, "kg", at(TODAY.minusDays(10), 7));
        biometricService.record(Biometric.WEIGHT, 79.5, "kg", at(TODAY.minusDays(10), 20));
        biometricService.record(Biometric.WAIST, 90, "cm", at(TODAY, 8));
        diaryService.log(TODAY.minusDays(3), food(100, 1, 1), 100, null, null);

        assertThat(statisticsService.metricByDay(Biometric.WEIGHT, TODAY.minusDays(30), TODAY))
                .containsExactly(Map.entry(TODAY.minusDays(10), 79.5));
        assertThat(statisticsService.metrics()).containsExactlyInAnyOrder(Biometric.WEIGHT, Biometric.WAIST);
        assertThat(statisticsService.firstDay()).isEqualTo(TODAY.minusDays(10));
    }

    @Test
    void streaksCountDaysInARowUpToTodayOrYesterday() throws Exception {
        login();
        Food oats = food(100, 1, 1);
        // logged: -9, -8, -7, -6 (a run of four), then -2, -1 (today still empty)
        for (int back : new int[]{9, 8, 7, 6, 2, 1}) {
            diaryService.log(TODAY.minusDays(back), oats, 100, null, null);
        }
        diaryDayService.setCompleted(TODAY.minusDays(1), true);
        diaryDayService.setCompleted(TODAY.minusDays(2), true);
        diaryDayService.setCompleted(TODAY.minusDays(8), true);

        StatisticsService.Streaks streaks = statisticsService.streaks(TODAY);

        assertThat(streaks).isEqualTo(new StatisticsService.Streaks(2, 4, 6, 3, 2));
        // a gap of a day ends the run
        assertThat(statisticsService.streaks(TODAY.plusDays(1)).current()).isZero();
    }

    @Test
    void theRangesStartOnMondayAndNeverReachPastToday() {
        LocalDate wednesday = LocalDate.of(2026, 7, 15);
        assertThat(StatRange.CURRENT_WEEK.from(wednesday, null)).isEqualTo(LocalDate.of(2026, 7, 13));
        assertThat(StatRange.CURRENT_WEEK.to(wednesday)).isEqualTo(wednesday);
        assertThat(StatRange.LAST_WEEK.from(wednesday, null)).isEqualTo(LocalDate.of(2026, 7, 6));
        assertThat(StatRange.LAST_WEEK.to(wednesday)).isEqualTo(LocalDate.of(2026, 7, 12));
        assertThat(StatRange.LAST_MONTH.from(wednesday, null)).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(StatRange.LAST_MONTH.to(wednesday)).isEqualTo(LocalDate.of(2026, 6, 30));
        assertThat(StatRange.LAST_TWO_MONTHS.from(wednesday, null)).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(StatRange.LAST_TWO_MONTHS.to(wednesday)).isEqualTo(wednesday);
        assertThat(StatRange.ALL.from(wednesday, LocalDate.of(2023, 2, 26))).isEqualTo(LocalDate.of(2023, 2, 26));
        assertThat(StatRange.ALL.from(wednesday, null)).isEqualTo(wednesday);
    }
}
