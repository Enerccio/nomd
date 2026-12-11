package com.github.enerccio.nomd.domain.energy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * The weight trend and the energy the user really spends, from the weigh-ins and the finished days.
 * <p>
 * Daily weigh-ins are noisy (water, salt, the time of day), so the <b>trend</b> is an exponentially weighted moving
 * average of them: each day it moves a tenth of the way to that day's reading and stays where it is on a day without
 * one; a reading after a gap of days counts for each of them (after {@code n} days it moves {@code 1 - 0.9^n} of the
 * way), so weighing once a week or after months away is followed as well as daily weighing. The <b>change per
 * week</b> is the slope of the trend over the last four weeks up to the last weigh-in. The <b>daily energy</b> is
 * adaptive: what was eaten on the finished days of four weeks, less the energy the trend's change stands for (7,700
 * kcal a kilogram) spread over those days. Both need weigh-ins enough in the four weeks (at least four, two weeks apart
 * from the first to the last); the energy also needs enough finished days, because an unfinished day may be missing
 * meals; the days not finished are taken to be like the finished ones.
 */
public final class WeightTrend {

    /** How far the trend moves to a day's reading. */
    public static final double SMOOTHING = 0.1;

    /** The days of the change per week and of the energy estimate. */
    public static final int WINDOW_DAYS = 28;

    /** The fewest finished days of a window for an energy estimate. */
    public static final int MIN_FINISHED_DAYS = 10;

    /** The fewest days from the first to the last weigh-in of a window for a change per week or an energy estimate. */
    public static final int MIN_SPAN_DAYS = 14;

    /** The fewest weigh-ins of a window for a change per week or an energy estimate. */
    public static final int MIN_READINGS = 4;

    /** A day of the trend: the weigh-in of the day, if any, and the trend. */
    public record Point(LocalDate day, Double reading, double trend) {
    }

    /**
     * The energy estimate of the days from and to: the finished days among them, the average eaten on those, how much
     * the trend changed over the days, and the daily energy that follows (kcal).
     */
    public record Estimate(LocalDate from, LocalDate to, int finishedDays, double averageEaten, double trendChange,
                           double dailyEnergy) {
    }

    /**
     * A week (Monday to Sunday): its finished days, the average eaten on them, the trend at its end and the change
     * from the last week before it with a weigh-in (none without a weigh-in in the week), and the energy estimate of
     * the four weeks up to its end; any may be missing.
     */
    public record Week(LocalDate start, int finishedDays, Double averageEaten, Double trend, Double change,
                       Estimate estimate) {
    }

    /**
     * The analysis: each day from the first weigh-in to today, the trend today, the day of the last weigh-in, the
     * change per week (kg), the energy estimate of the last four weeks ending on the last finished day, and the weeks,
     * the latest first.
     */
    public record Result(List<Point> points, Double trend, LocalDate lastReading, Double weeklyChange,
                         Estimate estimate, List<Week> weeks) {

        /** The trend of a day, {@code null} before the first weigh-in or after today. */
        public Double trendOn(LocalDate day) {
            if (points.isEmpty() || day.isBefore(points.getFirst().day()) || day.isAfter(points.getLast().day())) {
                return null;
            }
            return points.get((int) ChronoUnit.DAYS.between(points.getFirst().day(), day)).trend();
        }

        /** The change of weight a week (kg, negative when losing) eating this much a day, by the estimate. */
        public Double weeklyChangeEating(double kcalPerDay) {
            return estimate == null ? null : (kcalPerDay - estimate.dailyEnergy()) * 7 / EnergyCalculator.KCAL_PER_KG;
        }
    }

    private WeightTrend() {
    }

    /**
     * Analyses the weigh-ins (the last of each day, kg) and the energy eaten on the finished days (kcal) up to today.
     * A finished day with nothing logged is not in {@code eatenOnFinishedDays}: it is not counted as eating nothing.
     */
    public static Result analyze(Map<LocalDate, Double> weights, Map<LocalDate, Double> eatenOnFinishedDays,
                                 LocalDate today) {
        NavigableMap<LocalDate, Double> readings = new TreeMap<>(new TreeMap<>(weights).headMap(today, true));
        if (readings.isEmpty()) {
            return new Result(List.of(), null, null, null, null, weeks(List.of(), eatenOnFinishedDays, today));
        }
        List<Point> points = new ArrayList<>();
        double trend = readings.firstEntry().getValue();
        LocalDate previous = readings.firstKey().minusDays(1);
        for (LocalDate day = readings.firstKey(); !day.isAfter(today); day = day.plusDays(1)) {
            Double reading = readings.get(day);
            if (reading != null) {
                // the reading stands for each day since the one before
                long gap = ChronoUnit.DAYS.between(previous, day);
                trend += (1 - Math.pow(1 - SMOOTHING, gap)) * (reading - trend);
                previous = day;
            }
            points.add(new Point(day, reading, trend));
        }
        LocalDate lastFinished = null;
        for (LocalDate day : eatenOnFinishedDays.keySet()) {
            if (!day.isAfter(today) && (lastFinished == null || day.isAfter(lastFinished))) {
                lastFinished = day;
            }
        }
        Estimate estimate = lastFinished == null ? null : estimate(points, eatenOnFinishedDays, lastFinished);
        return new Result(points, points.getLast().trend(), readings.lastKey(), weeklyChange(points, today), estimate,
                weeks(points, eatenOnFinishedDays, today));
    }

    /**
     * The slope of the trend a week over the last four weeks, from their first weigh-in to their last; {@code null}
     * without weigh-ins enough.
     */
    private static Double weeklyChange(List<Point> points, LocalDate today) {
        LocalDate from = today.minusDays(WINDOW_DAYS - 1);
        List<Point> readings = points.stream().filter(p -> !p.day().isBefore(from) && p.reading() != null).toList();
        if (!enoughReadings(readings)) {
            return null;
        }
        LocalDate first = readings.getFirst().day();
        LocalDate last = readings.getLast().day();
        List<Point> window = points.stream().filter(p -> !p.day().isBefore(first) && !p.day().isAfter(last)).toList();
        // least squares over the days
        double n = window.size();
        double sumX = 0;
        double sumY = 0;
        double sumXY = 0;
        double sumXX = 0;
        for (int i = 0; i < window.size(); i++) {
            double y = window.get(i).trend();
            sumX += i;
            sumY += y;
            sumXY += i * y;
            sumXX += (double) i * i;
        }
        double slope = (n * sumXY - sumX * sumY) / (n * sumXX - sumX * sumX);
        return slope * 7;
    }

    /**
     * The estimate of the four weeks ending on the day: the trend from the day before them (or the first weigh-in)
     * to the day, and the finished days among them; {@code null} when there are too few of either.
     */
    static Estimate estimate(List<Point> points, Map<LocalDate, Double> eaten, LocalDate to) {
        if (points.isEmpty()) {
            return null;
        }
        LocalDate first = points.getFirst().day();
        LocalDate last = points.getLast().day();
        if (to.isAfter(last) || to.isBefore(first)) {
            return null;
        }
        LocalDate before = to.minusDays(WINDOW_DAYS);
        if (before.isBefore(first)) {
            before = first;
        }
        long span = ChronoUnit.DAYS.between(before, to);
        LocalDate start = before;
        List<Point> readings = points.stream()
                .filter(p -> p.day().isAfter(start) && !p.day().isAfter(to) && p.reading() != null).toList();
        if (span < MIN_SPAN_DAYS || !enoughReadings(readings)) {
            return null;
        }
        double sum = 0;
        int finished = 0;
        for (LocalDate day = before.plusDays(1); !day.isAfter(to); day = day.plusDays(1)) {
            Double kcal = eaten.get(day);
            if (kcal != null) {
                sum += kcal;
                finished++;
            }
        }
        if (finished < MIN_FINISHED_DAYS) {
            return null;
        }
        double change = trendOn(points, to) - trendOn(points, before);
        double average = sum / finished;
        double daily = average - change * EnergyCalculator.KCAL_PER_KG / span;
        return new Estimate(before.plusDays(1), to, finished, average, change, daily);
    }

    /** At least four weigh-ins, two weeks or more from the first to the last. */
    private static boolean enoughReadings(List<Point> readings) {
        return readings.size() >= MIN_READINGS
                && ChronoUnit.DAYS.between(readings.getFirst().day(), readings.getLast().day()) >= MIN_SPAN_DAYS;
    }

    private static double trendOn(List<Point> points, LocalDate day) {
        return points.get((int) ChronoUnit.DAYS.between(points.getFirst().day(), day)).trend();
    }

    /** The weeks from the first weigh-in or finished day to today's, the latest first. */
    private static List<Week> weeks(List<Point> points, Map<LocalDate, Double> eaten, LocalDate today) {
        LocalDate first = points.isEmpty() ? null : points.getFirst().day();
        for (LocalDate day : eaten.keySet()) {
            if (!day.isAfter(today) && (first == null || day.isBefore(first))) {
                first = day;
            }
        }
        List<Week> weeks = new ArrayList<>();
        if (first == null) {
            return weeks;
        }
        Double previousTrend = null;
        LocalDate thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (LocalDate start = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
             !start.isAfter(thisWeek); start = start.plusWeeks(1)) {
            LocalDate end = start.plusDays(6).isAfter(today) ? today : start.plusDays(6);
            double sum = 0;
            int finished = 0;
            for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                Double kcal = eaten.get(day);
                if (kcal != null) {
                    sum += kcal;
                    finished++;
                }
            }
            Double trend = null;
            if (!points.isEmpty() && !end.isBefore(points.getFirst().day())) {
                LocalDate weekStart = start;
                boolean weighed = points.stream().anyMatch(p -> p.reading() != null && !p.day().isBefore(weekStart)
                        && !p.day().isAfter(end));
                trend = weighed ? trendOn(points, end) : null;
            }
            Double change = trend != null && previousTrend != null ? trend - previousTrend : null;
            weeks.add(new Week(start, finished, finished == 0 ? null : sum / finished, trend, change,
                    estimate(points, eaten, end)));
            if (trend != null) {
                previousTrend = trend;
            }
        }
        return new ArrayList<>(weeks.reversed());
    }
}
