package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.energy.EnergyCalculator;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The user's body and energy: the age, sex, height and units of the settings, the latest weight and body fat of the
 * biometrics, the basal rate by the chosen equation, the daily energy, the daily energy limit and when the target
 * weight is reached. Nothing of it is stored: it is computed whenever it is read, so an automatic limit always follows
 * the latest weight. A manual limit is the maximum of the user's energy target; an automatic one is
 * {@link Profile#limit()} and leaves the target as it is. Automatic stays chosen while the daily energy is unknown (no
 * weight, age, ...); the manual limit holds meanwhile.
 */
public interface EnergyProfileService {

    /** The smallest daily deficit or surplus of an automatic limit, kcal. */
    double MIN_CHANGE = 100;

    /** The deficit or surplus of an automatic limit when none was set, kcal. */
    double DEFAULT_CHANGE = 500;

    /** Everything computed for the user; any value may be missing when its inputs are. */
    record Profile(UserSetting setting, EnergyCalculator.Body body, Biometric weight, Biometric bodyFat,
                   Map<BmrFormula, Double> equations, Double bmr, Double tdee, Double dailyEnergy, Double limit,
                   Double change, boolean gaining, Double balance, Long daysToTarget, LocalDate targetDay) {

        /**
         * Whether the diary adds the day's logged exercise to the limit: only when the daily energy does not count it
         * already ({@link EnergyProfileService#exerciseInDailyEnergy}) and the user eats it back (not when it is extra
         * burn). Otherwise the logged exercise is still shown in the diary, apart, outside the limit.
         */
        public boolean exerciseAddsToBudget() {
            return !exerciseInDailyEnergy(setting) && !setting.isExerciseNotBudgeted();
        }

        /**
         * Whether logged exercise adds to the {@link #tdee} on a holiday: only when its activity level does not count it
         * already (sedentary or below) and the user eats it back.
         */
        public boolean exerciseAddsToTdee() {
            return setting.getActivityLevel().getFactor() <= ActivityLevel.SEDENTARY.getFactor()
                    && !setting.isExerciseNotBudgeted();
        }

        /** Whether the limit can be computed: the daily energy is known. */
        public boolean automaticPossible() {
            return dailyEnergy != null;
        }

        /** Whether the target weight is set but this limit does not lead there (it moves the other way, or not at all). */
        public boolean targetUnreachable() {
            return setting.getTargetWeight() != null && weight != null && balance != null && daysToTarget == null;
        }
    }

    /**
     * Whether the daily energy already counts the logged exercise: a TDEE whose activity level is above sedentary. The
     * BMR, and a TDEE at sedentary or below (next to no exercise), don't: logged exercise is extra on top of them.
     */
    static boolean exerciseInDailyEnergy(UserSetting setting) {
        return setting.isComputeTdee() && setting.getActivityLevel().getFactor() > ActivityLevel.SEDENTARY.getFactor();
    }

    /** The user's profile as it is now. */
    Profile profile() throws Exception;

    /**
     * The profile of settings not saved yet, with the manual limit (kcal) they would have: what the settings page
     * shows while it is edited.
     */
    Profile preview(UserSetting setting, Double manualLimit) throws Exception;

    /**
     * Saves the settings of the profile and, when the limit is manual, the limit (kcal, {@code null}: none) as the
     * maximum of the energy target.
     */
    Profile save(UserSetting setting, Double manualLimit) throws Exception;

    /** Records a weight (kg) and, if given, the body fat (%) measured now, by hand. */
    void enterWeight(double weightKg, Double bodyFatPercent) throws Exception;

    /** The user's weights since the day, oldest first. */
    List<Biometric> weights(LocalDate from) throws Exception;
}
