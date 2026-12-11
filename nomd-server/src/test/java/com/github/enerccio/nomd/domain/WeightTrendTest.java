package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.energy.WeightTrend;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The weight trend, the change per week, the adaptive energy and the weeks, on made-up weigh-ins. */
class WeightTrendTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 1);

    @Test
    void aSteadyLossGivesItsRateAndTheEnergyItTakes() {
        // 0.1 kg a day for 90 days, 2,000 kcal eaten every finished day: 770 kcal a day more is spent than eaten
        Map<LocalDate, Double> weights = new TreeMap<>();
        Map<LocalDate, Double> eaten = new TreeMap<>();
        for (int i = 0; i < 90; i++) {
            LocalDate day = TODAY.minusDays(89 - i);
            weights.put(day, 90 - 0.1 * i);
            eaten.put(day, 2000.0);
        }
        WeightTrend.Result result = WeightTrend.analyze(weights, eaten, TODAY);
        assertEquals(90, result.points().size());
        assertEquals(-0.7, result.weeklyChange(), 0.02);
        WeightTrend.Estimate estimate = result.estimate();
        assertNotNull(estimate);
        assertEquals(TODAY, estimate.to());
        assertEquals(28, estimate.finishedDays());
        assertEquals(2000, estimate.averageEaten(), 0.01);
        assertEquals(2770, estimate.dailyEnergy(), 25);
        // eating the estimate keeps the weight; 770 kcal less a day loses 0.7 kg a week
        assertEquals(0, result.weeklyChangeEating(estimate.dailyEnergy()), 1e-9);
        assertEquals(-0.7, result.weeklyChangeEating(estimate.dailyEnergy() - 770), 1e-9);
        // the trend lags behind the readings while they fall
        assertTrue(result.trend() > weights.get(TODAY));
    }

    @Test
    void theTrendSmoothsTheNoiseAndStaysOnDaysWithoutAReading() {
        Map<LocalDate, Double> weights = new TreeMap<>();
        for (int i = 0; i < 60; i += 2) {
            // every other day, a kilogram up or down around 80
            weights.put(TODAY.minusDays(59 - i), i % 4 == 0 ? 81.0 : 79.0);
        }
        WeightTrend.Result result = WeightTrend.analyze(weights, Map.of(), TODAY);
        assertEquals(80, result.trend(), 0.3);
        assertEquals(0, result.weeklyChange(), 0.1);
        LocalDate gap = TODAY.minusDays(58);
        assertNull(result.points().get(1).reading());
        assertEquals(result.trendOn(gap.minusDays(1)), result.trendOn(gap), 1e-12);
        // no finished days: no energy estimate
        assertNull(result.estimate());
        assertNull(result.weeklyChangeEating(2000));
    }

    @Test
    void sparseWeighInsAreFollowedAndOldOnesGiveNoChange() {
        // weighed once a week, half a kilogram less each time, for 12 weeks
        Map<LocalDate, Double> weekly = new TreeMap<>();
        for (int i = 0; i < 12; i++) {
            weekly.put(TODAY.minusWeeks(11 - i), 90 - 0.5 * i);
        }
        WeightTrend.Result result = WeightTrend.analyze(weekly, Map.of(), TODAY);
        assertEquals(TODAY, result.lastReading());
        assertEquals(-0.5, result.weeklyChange(), 0.05);
        // a week's reading moves the trend about half of the way, so it lags about a week behind
        assertEquals(84.5 + 0.5, result.trend(), 0.25);

        // weighed long ago, then again after months away: the trend is near the new reading
        Map<LocalDate, Double> away = new TreeMap<>(Map.of(TODAY.minusDays(200), 100.0, TODAY.minusDays(100), 90.0));
        WeightTrend.Result back = WeightTrend.analyze(away, Map.of(), TODAY);
        assertEquals(90, back.trend(), 0.01);
        assertEquals(TODAY.minusDays(100), back.lastReading());
        // the weeks without a weigh-in have no trend; the change is from the last week weighed
        assertNull(back.weeks().getFirst().trend());
        WeightTrend.Week weighed = back.weeks().stream().filter(w -> w.trend() != null).findFirst().orElseThrow();
        assertEquals(-10, weighed.change(), 0.01);
        // nothing weighed in the last four weeks: no change a week, not a flat zero
        assertNull(back.weeklyChange());

        // three weigh-ins in four weeks are too few
        Map<LocalDate, Double> three = new TreeMap<>(Map.of(TODAY, 80.0, TODAY.minusDays(10), 81.0,
                TODAY.minusDays(20), 82.0));
        assertNull(WeightTrend.analyze(three, Map.of(), TODAY).weeklyChange());
    }

    @Test
    void tooFewFinishedDaysOrTooShortATrendGiveNoEstimate() {
        Map<LocalDate, Double> weights = new TreeMap<>();
        Map<LocalDate, Double> eaten = new TreeMap<>();
        for (int i = 0; i < 40; i++) {
            weights.put(TODAY.minusDays(i), 80.0);
            if (i % 4 == 0) {
                // nine finished days in the last four weeks: one too few
                eaten.put(TODAY.minusDays(i), 2200.0);
            }
        }
        WeightTrend.Result few = WeightTrend.analyze(weights, eaten, TODAY);
        assertNull(few.estimate());
        // ten days of weigh-ins: the trend is too short for a change per week
        Map<LocalDate, Double> short_ = new TreeMap<>();
        for (int i = 0; i < 10; i++) {
            short_.put(TODAY.minusDays(i), 80.0);
        }
        assertNull(WeightTrend.analyze(short_, Map.of(), TODAY).weeklyChange());
        // nothing at all
        WeightTrend.Result none = WeightTrend.analyze(Map.of(), Map.of(), TODAY);
        assertNull(none.trend());
        assertTrue(none.points().isEmpty());
        assertTrue(none.weeks().isEmpty());
    }

    @Test
    void theWeeksStartOnMondayTheLatestFirst() {
        Map<LocalDate, Double> weights = new TreeMap<>();
        Map<LocalDate, Double> eaten = new TreeMap<>();
        for (int i = 0; i < 21; i++) {
            LocalDate day = TODAY.minusDays(i);
            weights.put(day, 80.0);
            if (i < 3) {
                eaten.put(day, 1800.0 + i * 100);
            }
        }
        WeightTrend.Result result = WeightTrend.analyze(weights, eaten, TODAY);
        WeightTrend.Week latest = result.weeks().getFirst();
        assertEquals(DayOfWeek.MONDAY, latest.start().getDayOfWeek());
        assertTrue(!latest.start().isAfter(TODAY) && latest.start().plusDays(6).compareTo(TODAY) >= 0);
        // 2026-03-01 is a Sunday: the three finished days are in its week
        assertEquals(3, latest.finishedDays());
        assertEquals(1900, latest.averageEaten(), 1e-9);
        assertEquals(80, latest.trend(), 1e-9);
        assertEquals(0, latest.change(), 1e-9);
        WeightTrend.Week oldest = result.weeks().getLast();
        assertNull(oldest.change());
        assertNull(oldest.averageEaten());
        assertTrue(oldest.start().isBefore(latest.start()));
    }
}
