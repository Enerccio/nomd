package com.github.enerccio.nomd.domain.energy;

import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.Sex;

import java.util.EnumMap;
import java.util.Map;

/**
 * The energy a body needs: the basal metabolic rate by the usual equations, and how long a daily energy balance takes
 * to move the weight to a target. Weights in kilograms, heights in centimetres, ages in years, energy in kcal a day.
 * <ul>
 *     <li>Mifflin-St Jeor (1990): 10 W + 6.25 H − 5 A, +5 for men, −161 for women.</li>
 *     <li>Harris-Benedict, original (1919): men 66.473 + 13.7516 W + 5.0033 H − 6.755 A, women 655.0955 + 9.5634 W +
 *     1.8496 H − 4.6756 A.</li>
 *     <li>Harris-Benedict, revised by Roza and Shizgal (1984): men 88.362 + 13.397 W + 4.799 H − 5.677 A, women
 *     447.593 + 9.247 W + 3.098 H − 4.330 A.</li>
 *     <li>Katch-McArdle: 370 + 21.6 LBM; its hybrid: 370 (1 − BF) + 21.6 LBM + 6.17 FM; Cunningham (1980): 500 + 22
 *     LBM; LBM the lean body mass and FM the fat mass in kilograms, BF the share of fat.</li>
 * </ul>
 */
public final class EnergyCalculator {

    /** The energy of a kilogram of body weight, the usual rule of thumb (about 3,500 kcal a pound). */
    public static final double KCAL_PER_KG = 7700;

    private EnergyCalculator() {
    }

    /** What the equations need; any part may be missing. {@code bodyFatPercent} is in percent (0 to 100). */
    public record Body(Sex sex, Integer age, Double heightCm, Double weightKg, Double bodyFatPercent) {

        /** Whether the equations of weight, height, age and sex can be computed. */
        public boolean complete() {
            return sex != null && age != null && heightCm != null && weightKg != null;
        }

        /** The lean body mass in kilograms, {@code null} without weight or body fat. */
        public Double leanMass() {
            return weightKg == null || bodyFatPercent == null ? null : weightKg * (1 - bodyFatPercent / 100);
        }

        /**
         * The lean body mass in kilograms: from the body fat, without it estimated by Janmahasatian (2005) from sex,
         * weight and the body mass index (men 9270 W / (6680 + 216 BMI), women 9270 W / (8780 + 244 BMI)), fitted on
         * bodies up to a BMI near 70, where older equations such as Boer's give far too much; {@code null} when neither
         * can be computed.
         */
        public Double leanMassOrEstimate() {
            Double lean = leanMass();
            Double bmi = bmi();
            if (lean != null || sex == null || bmi == null) {
                return lean;
            }
            return sex == Sex.MALE ? 9270 * weightKg / (6680 + 216 * bmi) : 9270 * weightKg / (8780 + 244 * bmi);
        }

        /** The body mass index, {@code null} without height or weight. */
        public Double bmi() {
            return heightCm == null || weightKg == null || heightCm <= 0 ? null
                    : weightKg / (heightCm / 100 * heightCm / 100);
        }

        /** Obesity: a body mass index of 30 or more, or body fat over 25 % (men) or 32 % (women, and sex unknown). */
        public boolean obese() {
            Double bmi = bmi();
            return bmi != null && bmi >= 30
                    || bodyFatPercent != null && bodyFatPercent > (sex == Sex.MALE ? 25 : 32);
        }

        /**
         * The weight that recommendations per kilogram of body weight (protein) apply to: the weight itself; with
         * obesity the weight the lean body mass would have at a healthy share of fat (20 % men, 30 % women, 25 % sex
         * unknown), never more than the weight. {@code null} without weight.
         */
        public Double referenceWeight() {
            return referenceWeight(leanMassOrEstimate());
        }

        /**
         * As {@link #referenceWeight()} with a lean body mass given (the user's own); the fat it leaves counts for
         * obesity too.
         */
        public Double referenceWeight(Double lean) {
            if (weightKg == null || lean == null) {
                return weightKg;
            }
            boolean obese = obese() || 100 * (1 - lean / weightKg) > (sex == Sex.MALE ? 25 : 32);
            if (!obese) {
                return weightKg;
            }
            double fat = sex == Sex.MALE ? 0.20 : sex == Sex.FEMALE ? 0.30 : 0.25;
            return Math.min(weightKg, lean / (1 - fat));
        }
    }

    /**
     * The basal metabolic rate by the equation, {@code null} when the body lacks what it needs. {@code customBmr} is
     * the rate of {@link BmrFormula#CUSTOM}.
     */
    public static Double bmr(BmrFormula formula, Body body, Double customBmr) {
        return switch (formula) {
            case CUSTOM -> customBmr != null && customBmr > 0 ? customBmr : null;
            case AVERAGE -> {
                Map<BmrFormula, Double> all = equations(body);
                yield all.isEmpty() ? null : all.values().stream().mapToDouble(Double::doubleValue).average().orElseThrow();
            }
            default -> equation(formula, body);
        };
    }

    /** Every single equation that can be computed for the body, in the order of {@link BmrFormula}. */
    public static Map<BmrFormula, Double> equations(Body body) {
        Map<BmrFormula, Double> all = new EnumMap<>(BmrFormula.class);
        for (BmrFormula formula : BmrFormula.values()) {
            if (formula.isEquation()) {
                Double value = equation(formula, body);
                if (value != null) {
                    all.put(formula, value);
                }
            }
        }
        return all;
    }

    private static Double equation(BmrFormula formula, Body body) {
        if (body == null) {
            return null;
        }
        if (formula.needsBodyFat()) {
            Double lean = body.leanMass();
            if (lean == null) {
                return null;
            }
            double fat = body.weightKg() - lean;
            return switch (formula) {
                case KATCH_MCARDLE -> 370 + 21.6 * lean;
                case KATCH_MCARDLE_HYBRID -> 370 * (1 - body.bodyFatPercent() / 100) + 21.6 * lean + 6.17 * fat;
                case CUNNINGHAM -> 500 + 22 * lean;
                default -> throw new IllegalArgumentException(formula.name());
            };
        }
        if (!body.complete()) {
            return null;
        }
        double w = body.weightKg();
        double h = body.heightCm();
        double a = body.age();
        boolean male = body.sex() == Sex.MALE;
        return switch (formula) {
            case MIFFLIN_ST_JEOR -> 10 * w + 6.25 * h - 5 * a + (male ? 5 : -161);
            case HARRIS_BENEDICT_ORIGINAL -> male
                    ? 66.473 + 13.7516 * w + 5.0033 * h - 6.755 * a
                    : 655.0955 + 9.5634 * w + 1.8496 * h - 4.6756 * a;
            case HARRIS_BENEDICT_REVISED -> male
                    ? 88.362 + 13.397 * w + 4.799 * h - 5.677 * a
                    : 447.593 + 9.247 * w + 3.098 * h - 4.330 * a;
            default -> throw new IllegalArgumentException(formula.name());
        };
    }

    /**
     * The days a daily energy balance takes to move the weight to the target: {@code balance} is what is burned minus
     * what is eaten (positive loses weight). 0 when the weight is already within 0.1 kg of the target, {@code null}
     * when the balance does not lead there (no balance, or one that moves the other way).
     */
    public static Long daysToTarget(double weightKg, double targetKg, double balance) {
        double change = weightKg - targetKg;
        if (Math.abs(change) < 0.1) {
            return 0L;
        }
        if (balance == 0 || Math.signum(change) != Math.signum(balance)) {
            return null;
        }
        return (long) Math.ceil(change * KCAL_PER_KG / balance);
    }
}
