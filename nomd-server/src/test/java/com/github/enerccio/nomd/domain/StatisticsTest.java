package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Food;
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
