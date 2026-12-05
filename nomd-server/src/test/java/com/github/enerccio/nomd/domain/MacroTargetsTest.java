package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.model.NutrientWarning;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MacroTargetsTest {

    @Test
    void byDefaultTheTargetsAreSharesOfTheBudget() {
        UserSetting setting = new UserSetting();
        assertThat(setting.isMacrosAutomatic()).isTrue();

        Map<Nutrient, MacroTargets.Target> targets = MacroTargets.of(setting, 2000.0);

        assertThat(targets.keySet()).containsExactlyElementsOf(NutrientWarning.MACROS);
        MacroTargets.Target protein = targets.get(Nutrient.PROTEIN);
        assertThat(protein.target()).isCloseTo(100, within(0.01)); // 20 % of 2000 kcal at 4 kcal/g
        assertThat(protein.below()).isCloseTo(75, within(0.01)); // 15 %
        assertThat(protein.above()).isCloseTo(125, within(0.01)); // 25 %
        assertThat(targets.get(Nutrient.CARBS).target()).isCloseTo(250, within(0.01));
        assertThat(targets.get(Nutrient.FAT).target()).isCloseTo(2000 * 0.3 / 9, within(0.01));
        MacroTargets.Target fiber = targets.get(Nutrient.FIBER);
        assertThat(fiber.target()).isCloseTo(28, within(0.01));
        assertThat(fiber.above()).isNull();
        assertThat(protein.warns(130)).isTrue();
        assertThat(protein.warns(100)).isFalse();
    }

    @Test
    void sharesAndToleranceComeFromTheSettings() {
        UserSetting setting = new UserSetting();
        setting.setProteinPercent(30.0);
        setting.setCarbsPercent(40.0);
        setting.setFatPercent(30.0);
        setting.setMacroTolerance(0.0);

        MacroTargets.Target protein = MacroTargets.of(setting, 1600.0).get(Nutrient.PROTEIN);

        assertThat(protein.target()).isCloseTo(120, within(0.01));
        assertThat(protein.below()).isCloseTo(120, within(0.01));
        assertThat(MacroTargets.sharesComplete(30, 40, 30)).isTrue();
        assertThat(MacroTargets.sharesComplete(30, 40, 20)).isFalse();
    }

    @Test
    void withoutABudgetThereIsNoTarget() {
        assertThat(MacroTargets.of(new UserSetting(), null).values())
                .allSatisfy(target -> assertThat(target.target()).isNull());
    }

    @Test
    void warningsInGramsKeepTheManualMode() {
        UserSetting setting = new UserSetting();
        setting.setNutrientWarnings(List.of(new NutrientWarning(Nutrient.PROTEIN.getCode(), 90.0, null)));
        assertThat(setting.isMacrosAutomatic()).isFalse();

        MacroTargets.Target protein = MacroTargets.of(setting, 2000.0).get(Nutrient.PROTEIN);

        assertThat(protein.target()).isNull();
        assertThat(protein.below()).isEqualTo(90.0);

        setting.setMacrosAutomatic(true);
        assertThat(MacroTargets.of(setting, 2000.0).get(Nutrient.PROTEIN).target()).isNotNull();
    }
}
