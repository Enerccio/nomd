package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The day's target of each macronutrient the diary draws a bar of ({@link NutrientWarning#MACROS}).
 * <p>
 * <b>Automatic</b> (the default): protein, carbohydrates and fat are shares of the day's energy budget, in grams at 4, 4 and
 * 9 kcal per gram; a share warns when it is more than the tolerance (percentage points) off. Fiber is
 * {@value #FIBER_PER_1000_KCAL} g per 1000 kcal of the budget and warns only below. Without a budget there is no target.
 * <b>Manual</b>: the warnings below and above an amount in grams of the settings, without a target.
 */
public final class MacroTargets {

    /** The default shares, percent of the energy budget: within the usual ranges (protein 10–35, carbohydrates 45–65, fat 20–35). */
    public static final double DEFAULT_PROTEIN = 20;
    public static final double DEFAULT_CARBS = 50;
    public static final double DEFAULT_FAT = 30;
    /** Percentage points a share may be off before it warns. */
    public static final double DEFAULT_TOLERANCE = 5;
    /** Grams of fiber per 1000 kcal (the adequate intake of the US and Canada). */
    public static final double FIBER_PER_1000_KCAL = 14;

    /**
     * A macronutrient's day.
     *
     * @param target the grams aimed at, {@code null} when none
     * @param below  warns below this many grams, {@code null}: never
     * @param above  warns above this many grams, {@code null}: never
     */
    public record Target(Nutrient nutrient, Double target, Double below, Double above) {

        /** Whether the amount is outside the limits. */
        public boolean warns(double amount) {
            return below != null && amount < below || above != null && amount > above;
        }
    }

    private MacroTargets() {
    }

    /** Whether the shares of protein, carbohydrates and fat add up to 100 % (to a tenth). */
    public static boolean sharesComplete(double protein, double carbs, double fat) {
        return Math.abs(protein + carbs + fat - 100) < 0.05;
    }

    /** The kcal a gram of the nutrient gives, 0 for fiber (not counted as a share). */
    public static double kcalPerGram(Nutrient nutrient) {
        return switch (nutrient) {
            case PROTEIN, CARBS -> 4;
            case FAT -> 9;
            default -> 0;
        };
    }

    /**
     * The targets of the day, in the order of {@link NutrientWarning#MACROS}.
     *
     * @param budget the day's energy budget in kcal (with exercise when it adds), {@code null} when none
     */
    public static Map<Nutrient, Target> of(UserSetting setting, Double budget) {
        Map<Nutrient, Target> targets = new LinkedHashMap<>();
        boolean automatic = setting.isMacrosAutomatic();
        for (Nutrient nutrient : NutrientWarning.MACROS) {
            if (!automatic) {
                NutrientWarning warning = NutrientWarning.of(setting.getNutrientWarnings(), nutrient);
                targets.put(nutrient, new Target(nutrient, null, warning.below(), warning.above()));
            } else if (budget == null || budget <= 0) {
                targets.put(nutrient, new Target(nutrient, null, null, null));
            } else if (nutrient == Nutrient.FIBER) {
                double fiber = budget / 1000 * FIBER_PER_1000_KCAL;
                targets.put(nutrient, new Target(nutrient, fiber, fiber, null));
            } else {
                double share = share(setting, nutrient);
                double tolerance = setting.getMacroTolerance();
                double perGram = kcalPerGram(nutrient);
                targets.put(nutrient, new Target(nutrient, budget * share / 100 / perGram,
                        budget * Math.max(0, share - tolerance) / 100 / perGram, budget * (share + tolerance) / 100 / perGram));
            }
        }
        return targets;
    }

    private static double share(UserSetting setting, Nutrient nutrient) {
        return switch (nutrient) {
            case PROTEIN -> setting.getProteinPercent();
            case CARBS -> setting.getCarbsPercent();
            case FAT -> setting.getFatPercent();
            default -> 0;
        };
    }
}
