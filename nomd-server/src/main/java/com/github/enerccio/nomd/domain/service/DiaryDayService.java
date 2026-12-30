package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.repository.DiaryDayRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface DiaryDayService extends ExtendableService<DiaryDay, DiaryDayRepository> {

    /** The user's row of the day, {@code null} when there is none (not completed, no note). */
    DiaryDay findDay(LocalDate day) throws Exception;

    /** Marks the day completed or not, creating its row when needed. */
    DiaryDay setCompleted(LocalDate day, boolean completed) throws Exception;

    /**
     * Keeps the language model's evaluation of the day with the time it was written, creating the row when needed. Not a
     * change of the user's diary: a finished day takes it too.
     */
    DiaryDay setAiNote(LocalDate day, String note) throws Exception;

    /** The longest opinion of a day, characters. */
    int MAX_OPINION = 4000;

    /**
     * Sets what the user tells the evaluator about the day (blank: nothing), creating its row when needed. Not a change
     * of what was eaten: a finished day takes it too.
     *
     * @throws IllegalArgumentException when it is longer than {@link #MAX_OPINION}
     */
    DiaryDay setOpinion(LocalDate day, String opinion) throws Exception;

    /** Sets the note of the day, creating its row when needed. */
    DiaryDay setNote(LocalDate day, String note) throws Exception;

    /**
     * Sets the country the user spent the day in (ISO 3166-1 alpha-2, checked), {@code null} or blank: the one they
     * live in. The country of their settings is stored as none.
     */
    DiaryDay setCountry(LocalDate day, String country) throws Exception;

    /** The country of the day as set for it, else the one the user lives in; {@code null} when neither is set. */
    String countryOn(LocalDate day) throws Exception;

    /** The supplement stacks the user unticked on the day: they do not log themselves on it again. */
    java.util.Set<Long> findSkippedStacks(LocalDate day) throws Exception;

    /** Marks the stack unticked (skipped) on the day, or not. */
    void setStackSkipped(LocalDate day, long stack, boolean skipped) throws Exception;

    /**
     * The meals skipped on the day or planned to be, in the order of the user's groups. A meal with food logged is not
     * skipped, whatever was marked; a plan to skip counts as skipped once its day is over or finished.
     */
    List<com.github.enerccio.nomd.domain.model.SkippedMeal> findSkippedMeals(LocalDate day) throws Exception;

    /** The skipped meals of the days from and to (both included) that have some, as {@link #findSkippedMeals(LocalDate)}. */
    Map<LocalDate, List<com.github.enerccio.nomd.domain.model.SkippedMeal>> findSkippedMeals(LocalDate from, LocalDate to)
            throws Exception;

    /**
     * Marks a meal skipped on the day, or planned to be: on a day to come it is always planned, on one gone by always
     * skipped.
     *
     * @param group the key (or name) of one of the user's groups
     * @throws IllegalArgumentException                when there is no such group or the meal has food logged
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     */
    void skipMeal(LocalDate day, String group, boolean planned) throws Exception;

    /**
     * Takes back that a meal is skipped or planned to be.
     *
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     */
    void unskipMeal(LocalDate day, String group) throws Exception;

    /**
     * The day's water.
     *
     * @param amount the ml drunk
     * @param goal   the ml aimed at: the user's own, else recommended from the body
     * @param glass  the ml the quick button adds
     */
    record Water(double amount, com.github.enerccio.nomd.domain.model.WaterTargets.Goal goal, double glass) {

        /** The share of the goal reached, 0 to beyond 1. */
        public double share() {
            return goal.amount() <= 0 ? 0 : amount / goal.amount();
        }
    }

    /** The water of the day against the goal. */
    Water water(LocalDate day) throws Exception;

    /** The ml of water of each day from and to that has some (both included). */
    java.util.Map<LocalDate, Double> findWater(LocalDate from, LocalDate to) throws Exception;

    /**
     * Sets the day's water (ml, 0 clears it), creating its row when needed.
     *
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     * @throws IllegalArgumentException                for a negative amount or one past {@link com.github.enerccio.nomd.domain.model.WaterTargets#LIMIT}
     */
    Water setWater(LocalDate day, double ml) throws Exception;

    /** Adds ml to the day's water (a negative amount takes some off, to 0 at least); same refusals as {@link #setWater}. */
    Water addWater(LocalDate day, double ml) throws Exception;

    /**
     * A cheat meal: the day that has it and the energy it ate over its budget (0 when it did not go over), its debt,
     * which is taken off the budgets of the {@link #DAYS} days after it. Each of them pays what is left of the debt
     * shared among it and the days still to come, plus what the user repays on it beyond that ({@code repays}), so
     * the days pay equal parts until the user repays more and the debt is paid off sooner. A holiday has no share: the
     * other days pay it.
     *
     * @param paying   how many of the {@link #DAYS} days have a share (all but the holidays)
     * @param deficits what each of the {@link #DAYS} days after it pays, kcal, the first day first
     * @param repays   what of that the user repaid on top of the day's share, kcal
     */
    record Cheat(LocalDate day, double over, List<Double> deficits, List<Double> repays, int paying) {

        /** The days after a cheat meal that make up for it. */
        public static final int DAYS = 7;

        /** Less than this is paid off, kcal. */
        private static final double PAID = 0.5;

        /** The cheat meal of the day with what the user repays on the days after it (by day, kcal). */
        public static Cheat of(LocalDate day, double over, Map<LocalDate, Double> repay) {
            return of(day, over, repay, java.util.Set.of());
        }

        /** The same, with the holidays among the days after it: they have no share of the debt. */
        public static Cheat of(LocalDate day, double over, Map<LocalDate, Double> repay, java.util.Set<LocalDate> holidays) {
            int paying = 0;
            for (int i = 1; i <= DAYS; i++) {
                paying += holidays.contains(day.plusDays(i)) ? 0 : 1;
            }
            int toCome = paying;
            List<Double> deficits = new java.util.ArrayList<>();
            List<Double> repays = new java.util.ArrayList<>();
            double paid = 0;
            for (int i = 1; i <= DAYS; i++) {
                double left = Math.max(0, over - paid);
                double share = holidays.contains(day.plusDays(i)) ? 0 : left / toCome--;
                double extra = Math.clamp(repay.getOrDefault(day.plusDays(i), 0.0), 0, left - share);
                deficits.add(share + extra);
                repays.add(extra);
                paid += share + extra;
            }
            return new Cheat(day, over, List.copyOf(deficits), List.copyOf(repays), paying);
        }

        /** What the cheat meal takes off each day after it that is no holiday when nothing is repaid early, kcal. */
        public double perDay() {
            return paying == 0 ? 0 : over / paying;
        }

        /** What it takes off the day's budget, kcal: 0 on its own day and outside its days. */
        public double deficit(LocalDate other) {
            int i = index(other);
            return i < 0 ? 0 : deficits.get(i);
        }

        /** What the user repaid on the day on top of its share, kcal. */
        public double repaid(LocalDate other) {
            int i = index(other);
            return i < 0 ? 0 : repays.get(i);
        }

        /** The debt left after the day, kcal: all of it on the cheat meal's day, 0 once paid off. */
        public double remaining(LocalDate other) {
            double left = over;
            for (int i = 1; i <= DAYS && !day.plusDays(i).isAfter(other); i++) {
                left -= deficits.get(i - 1);
            }
            return left < PAID ? 0 : left;
        }

        /** The last day that makes up for it: earlier than {@link #DAYS} days when repaid early. */
        public LocalDate until() {
            for (int i = DAYS; i >= 1; i--) {
                if (deficits.get(i - 1) >= PAID) {
                    return day.plusDays(i);
                }
            }
            return day.plusDays(DAYS);
        }

        /** Whether the debt was paid off before the day, so a new cheat meal may come. */
        public boolean paidBefore(LocalDate other) {
            return over >= PAID && remaining(other.minusDays(1)) == 0;
        }

        private int index(LocalDate other) {
            long i = java.time.temporal.ChronoUnit.DAYS.between(day, other);
            return i < 1 || i > DAYS ? -1 : (int) i - 1;
        }
    }

    /** Refused: no cheat meal before the day lowers its budget, so there is nothing to repay on it. */
    class NoCheatDebtException extends IllegalStateException {

        public NoCheatDebtException(LocalDate day) {
            super("No cheat meal before " + day + " to repay");
        }
    }

    /**
     * Refused: another cheat meal is within {@link Cheat#DAYS} days of the day and not paid off, so their days would
     * overlap.
     */
    class CheatActiveException extends IllegalStateException {

        private final LocalDate other;

        public CheatActiveException(LocalDate day, LocalDate other) {
            super("The cheat meal of " + other + " is still made up for: " + day + " cannot have one");
            this.other = other;
        }

        /** The day of the cheat meal in the way. */
        public LocalDate getOther() {
            return other;
        }
    }

    /**
     * Marks the day as having a cheat meal, or not, creating its row when needed.
     *
     * @throws CheatActiveException                    when another cheat meal is within {@link Cheat#DAYS} days of it
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     */
    DiaryDay setCheat(LocalDate day, boolean cheat) throws Exception;

    /**
     * What the user repays on a day of a cheat meal before it, on top of the day's share, kcal (0: nothing more); the
     * days after it pay less, or nothing once the debt is paid off.
     *
     * @throws NoCheatDebtException                    when no cheat meal before the day lowers its budget
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     */
    DiaryDay setCheatRepay(LocalDate day, double kcal) throws Exception;

    /**
     * The cheat meal that concerns the day: the day's own, else the one of the {@link Cheat#DAYS} days before it, which
     * lowers its budget; {@code null} when there is none.
     */
    Cheat cheatFor(LocalDate day) throws Exception;

    /** What a cheat meal in the {@link Cheat#DAYS} days before the day takes off its budget, kcal (0 when none). */
    double cheatDeficit(LocalDate day) throws Exception;

    /**
     * The day of a cheat meal within {@link Cheat#DAYS} days before the day that is not paid off before it, or within
     * {@link Cheat#DAYS} days after it (not the day itself), {@code null} when there is none: while there is one, the
     * day cannot have a cheat meal.
     */
    LocalDate cheatNear(LocalDate day) throws Exception;

    /**
     * The calories saved around a day: a finished day may move what it did not use of its budget to the day after it,
     * but not two days in a row.
     *
     * @param moved     what the day moved to the budget of the day after it, kcal (0: nothing)
     * @param received  what the day before moved to this day's budget, kcal (0: nothing)
     * @param available what the day may move, kcal: all it left of its budget (what it moved already included);
     *                  {@code null} when it cannot move any (now)
     * @param blockedBy the day before or after that saved calories, when only that keeps this day from it, else
     *                  {@code null}
     */
    record Saving(double moved, double received, Double available, LocalDate blockedBy) {

        /** Nothing saved, and nothing to save. */
        public static final Saving NONE = new Saving(0, 0, null, null);
    }

    /** Refused: the day cannot move calories to the day after it. */
    class SavingRefusedException extends IllegalStateException {

        private final LocalDate blockedBy;

        public SavingRefusedException(LocalDate day, LocalDate blockedBy) {
            super(blockedBy != null ? "Calories are not saved two days in a row: " + blockedBy + " saved some"
                    : "No calories to save on " + day + ": only today or yesterday, finished, with a part of the budget "
                    + "left, and while the day after it is not finished");
            this.blockedBy = blockedBy;
        }

        /** The day before or after that saved calories, {@code null} for another reason. */
        public LocalDate getBlockedBy() {
            return blockedBy;
        }
    }

    /** The calories saved around the day. */
    Saving savingFor(LocalDate day) throws Exception;

    /**
     * Moves a part of what the finished day left of its budget to the budget of the day after it, kcal (at most all of
     * it; 0 takes it back). Only today and yesterday, and while the day after is not finished. A day reopened moves
     * nothing until it is finished again, then at most what it leaves then.
     *
     * @throws SavingRefusedException when the day cannot
     */
    DiaryDay setSavedEnergy(LocalDate day, double kcal) throws Exception;

    /**
     * The daily limit of a day.
     *
     * @param limit        kcal, {@code null} without a limit; on a holiday what the user burns in a day (their TDEE)
     *                     when that is more
     * @param exerciseAdds whether logged exercise adds to it
     * @param holiday      whether the day is a holiday
     * @param raise        what a holiday adds to the day's budget, kcal (0: the limit is not below what the user burns),
     *                     whether the day is one or not; {@code null} when the limit or the TDEE is not known
     */
    record DayLimit(Double limit, boolean exerciseAdds, boolean holiday, Double raise) {

        /** Whether marking the day as a holiday raises its budget. */
        public boolean holidayRaises() {
            return raise != null && raise >= 0.5;
        }

        /** The limit, plus the exercise when it adds; {@code null} without a limit. */
        public Double withExercise(double burned) {
            return limit == null ? null : limit + (exerciseAdds ? burned : 0);
        }
    }

    /**
     * The day's limit with the exercise burned on it: the profile's, or on a holiday the TDEE, so the user maintains.
     * A holiday never lowers a budget.
     */
    DayLimit limitOn(LocalDate day, double burned, EnergyProfileService.Profile profile) throws Exception;

    /**
     * Marks the day as a holiday, or not, creating its row when needed.
     *
     * @throws DiaryEntryService.DayCompletedException when the day is completed
     */
    DiaryDay setHoliday(LocalDate day, boolean holiday) throws Exception;

    /**
     * The day's calorie budget: the day's limit ({@link #limitOn}), plus the exercise burned when it adds, less what a cheat meal before
     * takes off, plus what the day before saved; {@code null} without a limit.
     */
    Double budget(LocalDate day, double burned, EnergyProfileService.Profile profile) throws Exception;

    /** The user's rows of the days from and to (both included), oldest first: their notes and evaluations. */
    List<DiaryDay> findRows(LocalDate from, LocalDate to) throws Exception;

    /** The user's completed days from and to (both included). */
    List<LocalDate> findCompletedDays(LocalDate from, LocalDate to) throws Exception;

}
