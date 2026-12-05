package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;

/**
 * The water a day aims at, in millilitres.
 * <p>
 * The user's own amount (Settings → Diary) when one is set. Otherwise it is recommended from the body size:
 * {@value #ML_PER_KG} ml for each kilogram of body weight (the usual 30–35 ml/kg), rounded to {@value #ROUND_TO} ml and
 * kept between {@value #MIN} and {@value #MAX} ml. Without a weight the weight is taken from the height at a BMI of 22;
 * without a height too, from the adequate intakes of drinking water of the EFSA's total water (2.5 l for men, 2.0 l for
 * women), else 2 l. The goal is for all the water of the day: the diary's water bar counts what the user logs as water
 * and the water in the food and drinks against it.
 */
public final class WaterTargets {

    /** Millilitres of water a day for each kilogram of body weight. */
    public static final double ML_PER_KG = 33;
    /** The recommendation is kept within these bounds, ml. */
    public static final double MIN = 1500;
    public static final double MAX = 4500;
    /** The recommendation is rounded to this many ml. */
    public static final double ROUND_TO = 50;
    /** The body mass index a weight taken from the height has. */
    public static final double REFERENCE_BMI = 22;
    /** A glass, ml: what the quick button adds when the user has not set another size. */
    public static final double DEFAULT_GLASS = 250;
    /** The most a day's water or the goal may be set to, ml (a guard against a typo). */
    public static final double LIMIT = 20000;

    private WaterTargets() {
    }

    /** Where the goal came from. */
    public enum Source {
        /** The user's own amount. */
        MANUAL,
        /** From the weight measured. */
        WEIGHT,
        /** From the height. */
        HEIGHT,
        /** From the sex only, or the general default. */
        DEFAULT
    }

    /**
     * The day's goal.
     *
     * @param amount the millilitres aimed at
     * @param source where it came from
     */
    public record Goal(double amount, Source source) {

        /** Whether it was computed, not set by the user. */
        public boolean automatic() {
            return source != Source.MANUAL;
        }
    }

    /**
     * The goal: the user's own amount, else the recommendation for the body.
     *
     * @param weightKg the latest weight, {@code null} when never measured
     */
    public static Goal of(UserSetting setting, Double weightKg) {
        Double own = setting.getWaterGoal();
        if (own != null && own > 0) {
            return new Goal(own, Source.MANUAL);
        }
        return recommended(weightKg, setting.getHeight(), setting.getSex());
    }

    /** The recommendation for a body; any of the three may be unknown. */
    public static Goal recommended(Double weightKg, Double heightCm, Sex sex) {
        if (weightKg != null && weightKg > 0) {
            return new Goal(bounded(weightKg * ML_PER_KG), Source.WEIGHT);
        }
        if (heightCm != null && heightCm > 0) {
            double meters = heightCm / 100;
            return new Goal(bounded(REFERENCE_BMI * meters * meters * ML_PER_KG), Source.HEIGHT);
        }
        return new Goal(sex == Sex.MALE ? 2500 : sex == Sex.FEMALE ? 2000 : 2000, Source.DEFAULT);
    }

    private static double bounded(double ml) {
        double rounded = Math.round(ml / ROUND_TO) * ROUND_TO;
        return Math.max(MIN, Math.min(MAX, rounded));
    }
}
