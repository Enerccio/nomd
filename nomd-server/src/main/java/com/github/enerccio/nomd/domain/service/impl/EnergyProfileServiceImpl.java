package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.energy.EnergyCalculator;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

public class EnergyProfileServiceImpl implements EnergyProfileService {

    /** Where weights entered on the settings page come from. */
    static final String MANUAL_ORIGIN = "manual";

    private static final Date FIRST = new Date(0);

    @Autowired
    private SettingService settingService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private NutrientTargetService nutrientTargetService;

    @Autowired
    private User currentUser;

    @Override
    @CommonTxReadOnly
    public Profile profile() throws Exception {
        return compute(settingService.findOrBlank(UserSetting.class, currentUser), null, false);
    }

    @Override
    @CommonTxReadOnly
    public Profile preview(UserSetting setting, Double manualLimit) throws Exception {
        return compute(setting, manualLimit, true);
    }

    @Override
    @CommonTx
    public Profile save(UserSetting setting, Double manualLimit) throws Exception {
        settingService.save(setting);
        // automatic stays chosen while the daily energy is unknown (no weight, ...): the limit typed in holds meanwhile
        boolean computed = setting.isAutomaticCalories() && compute(setting, null, false).automaticPossible();
        if (!computed && (!setting.isAutomaticCalories() || manualLimit != null)) {
            setLimit(manualLimit);
        }
        return compute(setting, null, false);
    }

    @Override
    @CommonTx
    public void enterWeight(double weightKg, Double bodyFatPercent) throws Exception {
        Date now = new Date();
        save(Biometric.WEIGHT, weightKg, "kg", now);
        if (bodyFatPercent != null) {
            save(Biometric.BODY_FAT, bodyFatPercent, "%", now);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<Biometric> weights(LocalDate from) throws Exception {
        return biometricService.findRange(Biometric.WEIGHT, Date.from(from.atStartOfDay(ZoneId.systemDefault()).toInstant()),
                farFuture());
    }

    private void save(String metric, double value, String unit, Date at) throws Exception {
        Biometric biometric = new Biometric();
        biometric.setMetric(metric);
        biometric.setValue(value);
        biometric.setUnit(unit);
        biometric.setMeasuredAt(at);
        biometric.setOrigin(MANUAL_ORIGIN);
        biometricService.save(biometric);
    }

    /** Sets the maximum of the energy target, keeping its minimum and upper limit. */
    private void setLimit(Double limit) throws Exception {
        NutrientTarget target = nutrientTargetService.findTarget(Nutrient.ENERGY);
        Double minimum = target == null ? null : target.getMinimum();
        Double upper = target == null ? null : target.getUpperLimit();
        Double current = target == null ? null : target.getMaximum();
        if (limit == null ? current == null : limit.equals(current)) {
            return;
        }
        nutrientTargetService.setTarget(Nutrient.ENERGY, minimum, limit, upper);
    }

    private Biometric latest(String metric) throws Exception {
        List<Biometric> all = biometricService.findRange(metric, FIRST, farFuture());
        for (int i = all.size() - 1; i >= 0; i--) {
            if (!all.get(i).isDeleted()) {
                return all.get(i);
            }
        }
        return null;
    }

    private static Date farFuture() {
        return Date.from(LocalDate.now().plusYears(100).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private Profile compute(UserSetting setting, Double manualLimit, boolean preview) throws Exception {
        LocalDate today = LocalDate.now();
        Biometric weight = latest(Biometric.WEIGHT);
        Biometric bodyFat = latest(Biometric.BODY_FAT);
        EnergyCalculator.Body body = new EnergyCalculator.Body(setting.getSex(), setting.getAge(today), setting.getHeight(),
                weight == null ? null : weight.getValue(), bodyFat == null ? null : bodyFat.getValue());

        Double bmr = EnergyCalculator.bmr(setting.getBmrFormula(), body, setting.getCustomBmr());
        Double tdee = bmr == null ? null : bmr * setting.getActivityLevel().getFactor();
        Double dailyEnergy = setting.isComputeTdee() ? tdee : bmr;

        Double target = setting.getTargetWeight();
        boolean gaining = target != null && weight != null && target > weight.getValue();
        Double change = null;
        Double limit;
        if (setting.isAutomaticCalories() && dailyEnergy != null) {
            change = clampChange(setting.getCalorieChange(), dailyEnergy);
            limit = gaining ? dailyEnergy + change : dailyEnergy - change;
        } else if (preview) {
            limit = manualLimit;
        } else {
            NutrientTarget energy = nutrientTargetService.findTarget(Nutrient.ENERGY);
            limit = energy == null ? null : energy.getMaximum();
        }

        Double balance = dailyEnergy == null || limit == null ? null : dailyEnergy - limit;
        Long days = null;
        LocalDate targetDay = null;
        if (target != null && weight != null && balance != null) {
            days = EnergyCalculator.daysToTarget(weight.getValue(), target, balance);
            targetDay = days == null ? null : today.plusDays(days);
        }
        return new Profile(setting, body, weight, bodyFat, EnergyCalculator.equations(body), bmr, tdee, dailyEnergy, limit,
                change, gaining, balance, days, targetDay);
    }

    /** The deficit or surplus within its bounds: at least {@link #MIN_CHANGE}, at most the daily energy. */
    static double clampChange(Double change, double dailyEnergy) {
        double value = change == null ? DEFAULT_CHANGE : change;
        return Math.max(MIN_CHANGE, Math.min(value, Math.max(MIN_CHANGE, dailyEnergy)));
    }
}
