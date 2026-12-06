package com.github.enerccio.nomd.domain.energy;

import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.Sex;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The equations on a made-up body, worked out by hand. */
class EnergyCalculatorTest {

    // 30 years, 180 cm, 80 kg, 20 % body fat: 64 kg lean, 16 kg fat
    private static final EnergyCalculator.Body MAN = new EnergyCalculator.Body(Sex.MALE, 30, 180.0, 80.0, 20.0);
    private static final EnergyCalculator.Body WOMAN = new EnergyCalculator.Body(Sex.FEMALE, 30, 165.0, 60.0, null);

    @Test
    void theEquationsOfWeightHeightAndAge() {
        // 800 + 1125 - 150 + 5
        assertThat(EnergyCalculator.bmr(BmrFormula.MIFFLIN_ST_JEOR, MAN, null)).isCloseTo(1780, within(1e-9));
        // 600 + 1031.25 - 150 - 161
        assertThat(EnergyCalculator.bmr(BmrFormula.MIFFLIN_ST_JEOR, WOMAN, null)).isCloseTo(1320.25, within(1e-9));
        // 66.473 + 1100.128 + 900.594 - 202.65
        assertThat(EnergyCalculator.bmr(BmrFormula.HARRIS_BENEDICT_ORIGINAL, MAN, null)).isCloseTo(1864.545, within(1e-6));
        // 655.0955 + 573.804 + 305.184 - 140.268
        assertThat(EnergyCalculator.bmr(BmrFormula.HARRIS_BENEDICT_ORIGINAL, WOMAN, null)).isCloseTo(1393.8155, within(1e-6));
        // 88.362 + 1071.76 + 863.82 - 170.31
        assertThat(EnergyCalculator.bmr(BmrFormula.HARRIS_BENEDICT_REVISED, MAN, null)).isCloseTo(1853.632, within(1e-6));
        // 447.593 + 554.82 + 511.17 - 129.9
        assertThat(EnergyCalculator.bmr(BmrFormula.HARRIS_BENEDICT_REVISED, WOMAN, null)).isCloseTo(1383.683, within(1e-6));
    }

    @Test
    void theEquationsOfLeanMassNeedBodyFat() {
        // 370 + 21.6 * 64
        assertThat(EnergyCalculator.bmr(BmrFormula.KATCH_MCARDLE, MAN, null)).isCloseTo(1752.4, within(1e-9));
        // 370 * 0.8 + 21.6 * 64 + 6.17 * 16
        assertThat(EnergyCalculator.bmr(BmrFormula.KATCH_MCARDLE_HYBRID, MAN, null)).isCloseTo(1777.12, within(1e-9));
        // 500 + 22 * 64
        assertThat(EnergyCalculator.bmr(BmrFormula.CUNNINGHAM, MAN, null)).isCloseTo(1908, within(1e-9));
        assertThat(EnergyCalculator.bmr(BmrFormula.CUNNINGHAM, WOMAN, null)).isNull();
        assertThat(EnergyCalculator.equations(WOMAN)).containsOnlyKeys(BmrFormula.MIFFLIN_ST_JEOR,
                BmrFormula.HARRIS_BENEDICT_ORIGINAL, BmrFormula.HARRIS_BENEDICT_REVISED);
    }

    @Test
    void theAverageAndAnOwnRate() {
        double average = (1780 + 1864.545 + 1853.632 + 1752.4 + 1777.12 + 1908) / 6;
        assertThat(EnergyCalculator.bmr(BmrFormula.AVERAGE, MAN, null)).isCloseTo(average, within(1e-6));
        assertThat(EnergyCalculator.bmr(BmrFormula.CUSTOM, MAN, 1650.0)).isEqualTo(1650.0);
        assertThat(EnergyCalculator.bmr(BmrFormula.CUSTOM, MAN, null)).isNull();
        // missing age: no equation of weight and height
        EnergyCalculator.Body noAge = new EnergyCalculator.Body(Sex.MALE, null, 180.0, 80.0, null);
        assertThat(EnergyCalculator.bmr(BmrFormula.MIFFLIN_ST_JEOR, noAge, null)).isNull();
        assertThat(EnergyCalculator.bmr(BmrFormula.AVERAGE, noAge, null)).isNull();
    }

    @Test
    void theDaysToTheTargetWeightBothWays() {
        // 5 kg at 500 kcal a day: 38,500 / 500
        assertThat(EnergyCalculator.daysToTarget(80, 75, 500)).isEqualTo(77);
        // gaining 2 kg at a surplus of 300: 15,400 / 300, rounded up
        assertThat(EnergyCalculator.daysToTarget(60, 62, -300)).isEqualTo(52);
        // the balance leads away from the target, or there is none
        assertThat(EnergyCalculator.daysToTarget(80, 75, -200)).isNull();
        assertThat(EnergyCalculator.daysToTarget(80, 75, 0)).isNull();
        assertThat(EnergyCalculator.daysToTarget(75.05, 75, -200)).isZero();
    }

    @Test
    void perKilogramRecommendationsUseALeanWeightWithObesity() {
        // lean from the body fat; 24.7 BMI and 20 %: no obesity, the weight itself
        assertThat(MAN.leanMassOrEstimate()).isCloseTo(64, within(1e-9));
        assertThat(MAN.obese()).isFalse();
        assertThat(MAN.referenceWeight()).isEqualTo(80.0);
        // Janmahasatian without body fat: BMI 60 / 1.65² = 22.04, 9270 * 60 / (8780 + 244 * 22.04)
        assertThat(WOMAN.leanMassOrEstimate()).isCloseTo(39.29, within(0.01));

        // 185 cm, 150 kg (BMI 43.8), no body fat: lean 9270 * 150 / (6680 + 216 * 43.83) = 86.1, at 20 % fat 107.6 kg
        EnergyCalculator.Body heavy = new EnergyCalculator.Body(Sex.MALE, 40, 185.0, 150.0, null);
        assertThat(heavy.obese()).isTrue();
        assertThat(heavy.leanMassOrEstimate()).isCloseTo(86.12, within(0.01));
        assertThat(heavy.referenceWeight()).isCloseTo(107.65, within(0.01));
        // the same equation on a man of normal weight: 180 cm, 80 kg (BMI 24.7), lean 61.7 kg (23 % fat)
        assertThat(new EnergyCalculator.Body(Sex.MALE, 30, 180.0, 80.0, null).leanMassOrEstimate())
                .isCloseTo(61.73, within(0.01));
        // a measured body fat wins: 40 % of 130 kg leaves 78 kg lean, 97.5 kg at 20 %
        EnergyCalculator.Body measured = new EnergyCalculator.Body(Sex.MALE, 40, 175.0, 130.0, 40.0);
        assertThat(measured.referenceWeight()).isCloseTo(97.5, within(1e-9));
        // obese by body fat alone (34 % for a woman of BMI 22)
        EnergyCalculator.Body fat = new EnergyCalculator.Body(Sex.FEMALE, 40, 165.0, 60.0, 34.0);
        assertThat(fat.obese()).isTrue();
        assertThat(fat.referenceWeight()).isCloseTo(56.571, within(1e-3));
        assertThat(new EnergyCalculator.Body(null, null, null, null, null).referenceWeight()).isNull();
        // the user's own lean mass instead of the estimate: 90 kg at 20 % fat is 112.5 kg
        assertThat(heavy.referenceWeight(90.0)).isCloseTo(112.5, within(1e-9));
        // an own lean mass that leaves 30 % fat makes a man of BMI 24.7 count as obese: 56 kg at 20 % is 70 kg
        assertThat(new EnergyCalculator.Body(Sex.MALE, 30, 180.0, 80.0, null).referenceWeight(56.0))
                .isCloseTo(70, within(1e-9));
    }
}
