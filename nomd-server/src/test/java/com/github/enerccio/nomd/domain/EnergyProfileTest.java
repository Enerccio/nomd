package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The user's energy profile: computed from the settings and the latest weight, never stored. */
class EnergyProfileTest extends NomdTestBase {

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private NutrientTargetService nutrientTargetService;

    private UserSetting man() throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setAge(30, LocalDate.now());
        setting.setSex(Sex.MALE);
        setting.setHeight(180.0);
        setting.setBmrFormula(BmrFormula.MIFFLIN_ST_JEOR);
        return setting;
    }

    @Test
    void anAutomaticLimitFollowsTheLatestWeight() throws Exception {
        login();
        UserSetting setting = man();
        setting.setAutomaticCalories(true);
        setting.setCalorieChange(500.0);
        setting.setTargetWeight(75.0);
        energyProfileService.save(setting, null);

        // no weight: nothing to compute, no limit
        EnergyProfileService.Profile profile = energyProfileService.profile();
        assertThat(profile.automaticPossible()).isFalse();
        assertThat(profile.limit()).isNull();

        energyProfileService.enterWeight(80, null);
        profile = energyProfileService.profile();
        assertThat(profile.bmr()).isCloseTo(1780, within(1e-9));
        // without the TDEE the daily energy is the BMR (logged exercise adds to the day)
        assertThat(profile.dailyEnergy()).isCloseTo(1780, within(1e-9));
        assertThat(profile.limit()).isCloseTo(1280, within(1e-9));
        assertThat(profile.daysToTarget()).isEqualTo(77);
        assertThat(profile.targetDay()).isEqualTo(LocalDate.now().plusDays(77));
        // the automatic limit is not stored as the energy target
        assertThat(nutrientTargetService.findTarget(Nutrient.ENERGY)).isNull();

        // a newer weight changes it at once
        energyProfileService.enterWeight(78, null);
        assertThat(energyProfileService.profile().limit()).isCloseTo(1260, within(1e-9));
    }

    @Test
    void theTdeeAndASurplusTowardsAHigherWeight() throws Exception {
        login();
        UserSetting setting = man();
        setting.setComputeTdee(true);
        setting.setActivityLevel(ActivityLevel.SEDENTARY);
        setting.setAutomaticCalories(true);
        setting.setCalorieChange(300.0);
        setting.setTargetWeight(82.0);
        energyProfileService.save(setting, null);
        energyProfileService.enterWeight(80, 20.0);

        EnergyProfileService.Profile profile = energyProfileService.profile();
        assertThat(profile.tdee()).isCloseTo(1780 * 1.2, within(1e-9));
        assertThat(profile.gaining()).isTrue();
        assertThat(profile.limit()).isCloseTo(1780 * 1.2 + 300, within(1e-9));
        assertThat(profile.daysToTarget()).isEqualTo(52);
        assertThat(profile.equations()).containsKey(BmrFormula.KATCH_MCARDLE);

        // a deficit or surplus stays between 100 kcal and the daily energy
        setting.setCalorieChange(10.0);
        assertThat(energyProfileService.preview(setting, null).change()).isEqualTo(EnergyProfileService.MIN_CHANGE);
        setting.setCalorieChange(99999.0);
        assertThat(energyProfileService.preview(setting, null).change()).isCloseTo(1780 * 1.2, within(1e-9));
    }

    @Test
    void aManualLimitIsTheEnergyTarget() throws Exception {
        login();
        UserSetting setting = man();
        setting.setTargetWeight(75.0);
        energyProfileService.save(setting, 2000.0);
        energyProfileService.enterWeight(80, null);
        assertThat(nutrientTargetService.findTarget(Nutrient.ENERGY).getMaximum()).isEqualTo(2000.0);

        EnergyProfileService.Profile profile = energyProfileService.profile();
        assertThat(profile.limit()).isEqualTo(2000.0);
        // eating more than the BMR of 1,780 does not lead down to the target
        assertThat(profile.targetUnreachable()).isTrue();
        // the page previews what it would save
        assertThat(energyProfileService.preview(setting, 1500.0).daysToTarget()).isEqualTo(138);

        energyProfileService.save(setting, null);
        assertThat(nutrientTargetService.findTarget(Nutrient.ENERGY)).isNull();
    }

    @Test
    void exerciseAddsToTheBudgetOnlyOnTopOfTheBmr() throws Exception {
        login();
        UserSetting setting = man();
        energyProfileService.save(setting, null);
        assertThat(energyProfileService.profile().exerciseAddsToBudget()).isTrue();
        // extra burn: it adds to the deficit, not to what may be eaten
        setting.setExerciseNotBudgeted(true);
        assertThat(energyProfileService.preview(setting, null).exerciseAddsToBudget()).isFalse();
        // a sedentary TDEE has next to no exercise: the logged one is extra, as on top of the BMR
        setting.setExerciseNotBudgeted(false);
        setting.setComputeTdee(true);
        setting.setActivityLevel(ActivityLevel.SEDENTARY);
        assertThat(energyProfileService.preview(setting, null).exerciseAddsToBudget()).isTrue();
        // a TDEE above sedentary already counts exercise, whatever the box says
        setting.setActivityLevel(ActivityLevel.LIGHTLY_ACTIVE);
        assertThat(energyProfileService.preview(setting, null).exerciseAddsToBudget()).isFalse();
    }

    @Test
    void theAgeGrowsWithTheYears() {
        UserSetting setting = new UserSetting();
        setting.setAge(30, LocalDate.of(2020, 6, 1));
        assertThat(setting.getAge(LocalDate.of(2021, 5, 31))).isEqualTo(30);
        assertThat(setting.getAge(LocalDate.of(2023, 6, 1))).isEqualTo(33);
    }
}
